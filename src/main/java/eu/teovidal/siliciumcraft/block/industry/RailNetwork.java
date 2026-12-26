package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.LotLoop;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Un rail de plafond et ce qui se trouve dessous, relevés à un instant donné : les ports des machines à lots, et les
 * réserves, c'est-à-dire tout coffre ou inventaire posé sous le rail.
 */
final class RailNetwork {

    /** Rails parcourus, au plus : un rail trop long ne doit pas ralentir le serveur. */
    static final int MAX_RAILS = 256;
    /** Profondeur où le chariot cherche un port, en blocs sous le rail. */
    static final int MAX_DEPTH = 6;
    /** La boîte pend sous le rail : il faut au moins une case libre pour qu'elle passe. */
    private static final int MIN_DEPTH = 2;

    /** Priorités de transport, la plus urgente d'abord : vider la boucle avant de la remplir. */
    private static final int PRIORITY_FINISHED = 0;
    private static final int PRIORITY_TO_PROCESS = 1;
    private static final int PRIORITY_IN_PROGRESS = 2;
    private static final int PRIORITY_EMPTY = 3;
    private static final int PRIORITY_NEW = 4;

    /**
     * Un endroit où prendre ou poser une boîte.
     *
     * @param rail    rail juste au-dessus
     * @param target  bloc où se pose la boîte
     * @param machine machine à lots ; {@code null} pour une réserve
     * @param input   vrai si une boîte peut y arriver
     * @param output  vrai si une boîte peut en partir
     * @param stock   inventaire d'une réserve ; {@code null} pour une machine
     */
    record Stop(BlockPos rail, BlockPos target, @Nullable PodMachineBlockEntity machine, boolean input, boolean output,
                @Nullable IItemHandler stock) {

        boolean takes(ItemStack pod) {
            return input && (machine != null ? machine.takesPod(pod)
                    : ItemPorts.insert(stock, pod, true).isEmpty());
        }

        /** Dépose une boîte que {@link #takes} accepte. @return ce qui reste */
        ItemStack put(ItemStack pod) {
            return machine != null ? machine.items().insertItem(AssemblyKind.PANEL_SLOT, pod, false)
                    : ItemPorts.insert(stock, pod, false);
        }

        /** Prend une boîte identique à celle-ci. @return vide si elle est partie */
        ItemStack take(ItemStack pod) {
            if (machine != null) {
                return ItemStack.isSameItemSameComponents(machine.readyPod(), pod)
                        ? machine.items().extractItem(machine.kind().outputSlot(), 1, false) : ItemStack.EMPTY;
            }
            return ItemPorts.extract(stock, stack -> ItemStack.isSameItemSameComponents(stack, pod), 1, false);
        }

        /** @return vrai pour une réserve, ou une machine équipée pour ce lot */
        private boolean suits(ItemStack pod) {
            return machine == null || machine.suits(pod);
        }

        private boolean isInLoop() {
            return machine != null && machine.kind().isInLotLoop();
        }
    }

    /** Un transport à faire. */
    record Job(Stop from, Stop to, ItemStack pod) {
    }

    /** Une boîte qui pourrait partir. */
    private record Candidate(Stop stop, ItemStack pod, int priority) {
    }

    private final BlockPos dock;
    /** Rails et station, avec le voisin par lequel on les atteint depuis la station. */
    private final Map<BlockPos, BlockPos> track = new LinkedHashMap<>();
    private final List<Stop> stops = new ArrayList<>();
    private final Set<PodMachineBlockEntity> machines = new HashSet<>();
    private boolean shared;
    private boolean partial;
    /** Boîtes prêtes à partir, relevées à la première demande : le rail ne change pas pendant qu'on le lit. */
    @Nullable
    private List<Candidate> candidates;

    private RailNetwork(BlockPos dock) {
        this.dock = dock;
    }

    /** Relève le rail qui part de cette station. */
    static RailNetwork read(Level level, BlockPos dock, BlockState state) {
        RailNetwork network = new RailNetwork(dock);
        network.track.put(dock, dock);
        Deque<BlockPos> toVisit = new ArrayDeque<>();
        network.visit(level, dock, state.getValue(HoistDockBlock.FACING), toVisit);
        while (!toVisit.isEmpty()) {
            BlockPos rail = toVisit.remove();
            network.findStop(level, rail);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                network.visit(level, rail, side, toVisit);
            }
        }
        return network;
    }

    private void visit(Level level, BlockPos from, Direction side, Deque<BlockPos> toVisit) {
        BlockPos next = from.relative(side);
        if (track.containsKey(next) || track.size() > MAX_RAILS) {
            return;
        }
        if (!level.isLoaded(next)) {
            partial = true;
            return;
        }
        BlockState state = level.getBlockState(next);
        if (state.getBlock() instanceof HoistDockBlock) {
            shared |= CeilingRailBlock.isTrack(state, side.getOpposite());
        } else if (CeilingRailBlock.isTrack(state, side.getOpposite())) {
            track.put(next, from);
            toVisit.add(next);
        }
    }

    /** Le premier bloc sous le rail, s'il est assez bas pour laisser passer une boîte. */
    private void findStop(Level level, BlockPos rail) {
        int depth = 1;
        while (depth <= MAX_DEPTH && level.getBlockState(rail.below(depth)).isAir()) {
            depth++;
        }
        if (depth < MIN_DEPTH || depth > MAX_DEPTH) {
            return;
        }
        BlockPos target = rail.below(depth);
        BlockState state = level.getBlockState(target);
        if (state.getBlock() instanceof AssemblyMachineBlock block) {
            int part = state.getValue(AssemblyMachineBlock.PART);
            boolean input = part == block.kind().podInput();
            boolean output = part == block.kind().podOutput();
            BlockPos main = AssemblyMachineBlock.mainPos(target, state);
            if (block.kind().isPodMachine() && (input || output) && level.isLoaded(main)
                    && level.getBlockEntity(main) instanceof PodMachineBlockEntity machine) {
                stops.add(new Stop(rail, target, machine, input, output, null));
                machines.add(machine);
            }
        } else if (!(state.getBlock() instanceof IndustrialPart)) {
            IItemHandler stock = ItemPorts.at(level, target, Direction.UP);
            if (stock != null && stock.getSlots() > 0) {
                stops.add(new Stop(rail, target, null, true, true, stock));
            }
        }
    }

    boolean hasRail() {
        return track.size() > 1;
    }

    /** @return vrai si une autre station est sur le même rail */
    boolean isShared() {
        return shared;
    }

    /** @return vrai si le rail touche une zone non chargée : la suite existe peut-être */
    boolean isPartial() {
        return partial;
    }

    /** @return les commandes des lots posés dans les réserves */
    Set<UUID> stockedOrders() {
        return candidates().stream().filter(candidate -> candidate.stop().machine() == null)
                .flatMap(candidate -> Stream.ofNullable(candidate.pod().get(ModDataComponents.ORDER)))
                .collect(Collectors.toSet());
    }

    List<Stop> stops() {
        return stops;
    }

    /** @return ce qui se trouve sous cette case du rail */
    Optional<Stop> stopAt(BlockPos rail) {
        return stops.stream().filter(stop -> stop.rail().equals(rail)).findFirst();
    }

    boolean contains(BlockPos cell) {
        return track.containsKey(cell);
    }

    /** @return les lots entre la lithographie et les procédés, celui du chariot mis à part */
    int lotsInLoop() {
        return machines.stream().filter(machine -> machine.kind().isInLotLoop())
                .mapToInt(PodMachineBlockEntity::lots).sum();
    }

    /** @return le nombre de lots que cette boucle supporte sans se bloquer */
    int maxLots() {
        return LotLoop.maxLots(processCells());
    }

    private int processCells() {
        return (int) machines.stream().filter(machine -> machine.kind() == AssemblyKind.PROCESS_CELL).count();
    }

    // ---- Choix d'un transport -----------------------------------------------------------------------

    /**
     * @param from    place du chariot : à urgence égale, il prend au plus près
     * @param allowed les boîtes qu'on lui demande de porter
     */
    Optional<Job> findJob(BlockPos from, Predicate<ItemStack> allowed) {
        List<Candidate> sorted = candidates().stream().filter(candidate -> allowed.test(candidate.pod()))
                .sorted(Comparator.comparingInt(Candidate::priority)
                        .thenComparingInt(candidate -> candidate.stop().rail().distManhattan(from)))
                .toList();
        for (Candidate candidate : sorted) {
            Optional<Stop> to = destination(candidate.stop(), candidate.pod());
            if (to.isPresent()) {
                return Optional.of(new Job(candidate.stop(), to.get(), candidate.pod()));
            }
        }
        return Optional.empty();
    }

    private List<Candidate> candidates() {
        if (candidates == null) {
            candidates = stops.stream().filter(Stop::output).flatMap(stop -> candidatesOf(stop).stream()).toList();
        }
        return candidates;
    }

    /** Les boîtes d'un endroit, sans doublon : une réserve pleine de boîtes vides n'en propose qu'une. */
    private static List<Candidate> candidatesOf(Stop stop) {
        if (stop.machine() != null) {
            ItemStack ready = stop.machine().readyPod();
            return ready.is(ModItems.WAFER_POD.get()) ? List.of(candidate(stop, ready)) : List.of();
        }
        List<Candidate> found = new ArrayList<>();
        for (int slot = 0; slot < stop.stock().getSlots(); slot++) {
            ItemStack stack = stop.stock().getStackInSlot(slot);
            if (stack.is(ModItems.WAFER_POD.get()) && found.stream()
                    .noneMatch(known -> ItemStack.isSameItemSameComponents(known.pod(), stack))) {
                found.add(candidate(stop, stack));
            }
        }
        return found;
    }

    private static Candidate candidate(Stop stop, ItemStack pod) {
        return new Candidate(stop, pod.copyWithCount(1), priority(pod));
    }

    private static int priority(ItemStack pod) {
        return switch (WaferPodItem.stage(pod)) {
            case FINISHED -> PRIORITY_FINISHED;
            case TO_PROCESS -> PRIORITY_TO_PROCESS;
            case EMPTY -> PRIORITY_EMPTY;
            case TO_EXPOSE -> PodMachineBlockEntity.content(pod).wafer().stepsDone() > 0
                    ? PRIORITY_IN_PROGRESS : PRIORITY_NEW;
        };
    }

    /**
     * Où porter cette boîte : la machine équipée pour ce lot, la plus proche d'abord. Si aucune ne l'est, la première
     * qui accepte la boîte : son écran dira ce qui lui manque. Une boîte dont aucune machine du rail ne fait l'étape
     * suivante part en réserve, comme une boîte vide de trop.
     *
     * @param from d'où elle vient ; {@code null} si le chariot la tient déjà
     */
    Optional<Stop> destination(@Nullable Stop from, ItemStack pod) {
        boolean entering = from == null || !from.isInLoop();
        boolean full = entering && LotLoop.isFull(lotsInLoop(), processCells());
        PodContent.Stage stage = WaferPodItem.stage(pod);
        List<PodMachineBlockEntity> able = machines.stream().filter(other -> other.kind().podStage() == stage).toList();
        boolean equipped = able.stream().anyMatch(other -> other.suits(pod));
        boolean fromStock = from != null && from.machine() == null;
        Optional<Stop> machine = stops.stream()
                .filter(stop -> stop.machine() != null && !(full && stop.isInLoop()) && stop.takes(pod)
                        && (stop.suits(pod) || !equipped && !fromStock))
                .min(nearest(from));
        boolean served = stage != PodContent.Stage.EMPTY && !able.isEmpty();
        if (machine.isPresent() || served && from != null || fromStock) {
            return machine;
        }
        return stops.stream().filter(stop -> stop.machine() == null && stop.takes(pod)).min(nearest(from));
    }

    private Comparator<Stop> nearest(@Nullable Stop from) {
        BlockPos start = from == null ? dock : from.rail();
        return Comparator.comparingInt(stop -> stop.rail().distManhattan(start));
    }

    // ---- Trajets ------------------------------------------------------------------------------------

    /** @return le plus court chemin entre deux cases du rail, bouts compris ; vide s'il n'y en a pas */
    List<BlockPos> path(BlockPos from, BlockPos to) {
        if (!contains(from) || !contains(to)) {
            return List.of();
        }
        // On part de l'arrivée : remonter les liens donne le chemin dans le bon sens.
        Map<BlockPos, BlockPos> next = new LinkedHashMap<>(Map.of(to, to));
        Deque<BlockPos> toVisit = new ArrayDeque<>(List.of(to));
        while (!toVisit.isEmpty() && !next.containsKey(from)) {
            BlockPos cell = toVisit.remove();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos neighbour = cell.relative(side);
                if (contains(neighbour) && areJoined(cell, neighbour) && next.putIfAbsent(neighbour, cell) == null) {
                    toVisit.add(neighbour);
                }
            }
        }
        if (!next.containsKey(from)) {
            return List.of();
        }
        List<BlockPos> path = new ArrayList<>(List.of(from));
        for (BlockPos cell = from; !cell.equals(to); cell = next.get(cell)) {
            path.add(next.get(cell));
        }
        return path;
    }

    /** La station ne s'ouvre que vers l'avant : un rail qui passe à côté ne la touche pas. */
    private boolean areJoined(BlockPos first, BlockPos second) {
        return first.equals(dock) ? dock.equals(track.get(second))
                : !second.equals(dock) || dock.equals(track.get(first));
    }
}
