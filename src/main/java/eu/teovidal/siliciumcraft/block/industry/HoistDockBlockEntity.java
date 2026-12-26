package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.menu.HoistDockMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import eu.teovidal.siliciumcraft.sim.industry.HoistTrip;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Station d'un chariot de plafond. Elle relève son rail, choisit la boîte la plus urgente, et l'y porte : le joueur ne
 * programme aucun trajet. Un seul chariot par rail : deux se rentreraient dedans.
 */
public class HoistDockBlockEntity extends ControlledGridBlockEntity implements MenuProvider, Supervised {

    /** Tension nominale, en volts. */
    public static final double NOMINAL_V = 24.0;
    /** Puissance en marche, en watts. */
    public static final double NOMINAL_W = 120.0;

    /** Du dessous du bloc du rail au bas d'une boîte remontée, en blocs, comme dans les modèles. */
    public static final double HANGING_DEPTH = 4.75 / 16.0;

    private static final double TICK_S = 0.05;
    /** Attente entre deux relevés du rail, en ticks. */
    private static final int SEARCH_TICKS = 10;
    /** La même quand le relevé précédent n'a rien trouvé à porter : un chariot oisif coûte deux fois moins. */
    private static final int IDLE_SEARCH_TICKS = 20;
    /** Sans rien à porter, le chariot rentre au garage après ce délai, en ticks. */
    private static final int PARK_TICKS = 60;
    /** Changement de vitesse trop faible pour prévenir le client (sans unité). */
    private static final double SPEED_STEP = 0.05;

    private static final String MOTION_KEY = "motion";
    private static final String CARRIED_KEY = "carried";
    private static final String WANTED_KEY = "wanted";
    private static final String ORIGIN_KEY = "origin";
    private static final String REMOTE_KEY = "remote";
    private static final String STATUS_KEY = "status";
    private static final String STOPS_KEY = "stops";
    private static final String LOTS_KEY = "lots";
    private static final String MAX_LOTS_KEY = "max_lots";

    /** Ce que fait le chariot. */
    private enum Phase { REST, FETCH, BRING, PARK }

    /**
     * Trajet en cours, ou dernier trajet au repos.
     *
     * @param path  cases traversées, depuis la station (en décalages), bouts compris
     * @param dropM descente de la pince au bout, en mètres
     * @param timeS temps écoulé à pleine puissance, en secondes
     * @param speed part de la puissance nominale reçue
     */
    private record Motion(Phase phase, List<BlockPos> path, double dropM, double timeS, double speed) {

        static final Codec<Motion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, Phase.values().length - 1).fieldOf("phase").forGetter(m -> m.phase.ordinal()),
                BlockPos.CODEC.sizeLimitedListOf(RailNetwork.MAX_RAILS + 1).fieldOf("path").forGetter(Motion::path),
                Codec.doubleRange(0, RailNetwork.MAX_DEPTH).fieldOf("drop_m").forGetter(Motion::dropM),
                Codec.DOUBLE.fieldOf("time_s").forGetter(Motion::timeS),
                Codec.DOUBLE.fieldOf("speed").forGetter(Motion::speed)
        ).apply(instance, (phase, path, drop, time, speed) ->
                new Motion(Phase.values()[phase], path.isEmpty() ? List.of(BlockPos.ZERO) : path, drop, time, speed)));

        static Motion restAt(BlockPos cell) {
            return new Motion(Phase.REST, List.of(cell), 0, 0, 0);
        }

        HoistTrip trip() {
            return new HoistTrip(path.size() - 1, dropM);
        }

        Motion advanced(double newSpeed) {
            return new Motion(phase, path, dropM, timeS + newSpeed * TICK_S, newSpeed);
        }

        boolean isOver() {
            return timeS >= trip().durationS();
        }

        BlockPos end() {
            return path.getLast();
        }

        /** @return la case où se trouve le chariot */
        BlockPos cell() {
            return path.get((int) Math.round(trip().travelledM(timeS)));
        }
    }

    /**
     * Le chariot, pour le rendu.
     *
     * @param offset   coin de sa case du rail, depuis la station, en blocs
     * @param loweredM sangle déroulée, en mètres
     * @param heading  sens de la marche
     */
    public record View(Vec3 offset, double loweredM, Direction heading, ItemStack carried) {
    }

    private final SupervisorLink supervisor = new SupervisorLink();
    private Motion motion = Motion.restAt(BlockPos.ZERO);
    private Direction heading;
    private ItemStack carried = ItemStack.EMPTY;
    /** Boîte que le chariot part chercher. */
    private ItemStack wanted = ItemStack.EMPTY;
    /** Rail où la boîte tenue a été prise, en décalage. */
    private BlockPos origin = BlockPos.ZERO;
    private boolean remote;
    /** Un transport a été demandé par le bouton. */
    private boolean cycleRequested;
    private HoistStatus status = HoistStatus.NO_RAIL;

    private long searchAt;
    private long restingSince;
    private int stops;
    private int lots;
    private int maxLots;
    /** Commandes des lots en réserve sous le rail : personne d'autre ne peut dire au poste qu'ils existent. */
    private Set<UUID> stockedOrders = Set.of();
    private double sentSpeed;
    private boolean viewChanged;
    private boolean drawing;
    /** Tutoriel : ce que tient le chariot après avoir ouvert ou fermé sa pince ; {@code null} en jeu. */
    @Nullable
    private ItemStack demonstrated;

    public HoistDockBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HOIST_DOCK.get(), pos, state);
        heading = state.getValue(HoistDockBlock.FACING);
    }

    // ---- Accès -----------------------------------------------------------------------------------

    public boolean isRemote() {
        return remote;
    }

    public HoistStatus status() {
        return status;
    }

    public ItemStack carried() {
        return carried;
    }

    /** @return ports et réserves trouvés sous le rail */
    public int stops() {
        return stops;
    }

    /** @return lots entre la lithographie et les procédés */
    public int lots() {
        return lots;
    }

    /** @return lots que cette boucle supporte sans se bloquer */
    public int maxLots() {
        return maxLots;
    }

    public View view(double partialTick) {
        HoistTrip trip = motion.trip();
        double time = motion.timeS() + motion.speed() * partialTick * TICK_S;
        double travelled = trip.travelledM(time);
        int index = Math.min((int) travelled, motion.path().size() - 1);
        BlockPos from = motion.path().get(index);
        BlockPos to = motion.path().get(Math.min(index + 1, motion.path().size() - 1));
        Direction side = Direction.fromDelta(to.getX() - from.getX(), 0, to.getZ() - from.getZ());
        if (side != null && side.getAxis().isHorizontal()) {
            heading = side;
        }
        return new View(Vec3.atLowerCornerOf(from).lerp(Vec3.atLowerCornerOf(to), travelled - index),
                trip.loweredM(time), heading, carried);
    }

    @Override
    public SupervisorLink supervisor() {
        return supervisor;
    }

    @Override
    public Component report() {
        return status.text();
    }

    @Override
    public boolean isHoldingWork() {
        SupervisionStationBlockEntity station = supervisor.get(level);
        return !carried.isEmpty() || station != null && stockedOrders.stream().anyMatch(station::owns);
    }

    // ---- Écran -----------------------------------------------------------------------------------

    public void toggleRemote() {
        remote = !remote;
        cycleRequested = false;
        searchAt = 0;
        sync();
    }

    public void requestCycle() {
        cycleRequested = !remote && motion.phase() == Phase.REST;
        searchAt = 0;
    }

    // ---- Fonctionnement ------------------------------------------------------------------------------

    @Override
    public boolean hasPins(Direction side) {
        return side == Direction.UP;
    }

    @Override
    public GridTerminal terminal() {
        return drawing ? GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W) : GridTerminal.OPEN;
    }

    /**
     * Pour les tutoriels : un trajet en temps réel, sans rien simuler.
     *
     * @param path  cases du rail, en décalages depuis la station
     * @param dropM descente au bout du trajet, en mètres
     * @param after ce que tient le chariot une fois sa pince ouverte ou fermée
     */
    public void demonstrate(List<BlockPos> path, double dropM, ItemStack after) {
        motion = new Motion(Phase.FETCH, List.copyOf(path), dropM, 0, 1);
        demonstrated = after;
    }

    void clientTick() {
        if (motion.phase() == Phase.REST) {
            return;
        }
        double before = motion.timeS();
        motion = motion.advanced(motion.speed());
        if (demonstrated != null && isGripBetween(before)) {
            carried = demonstrated;
        }
    }

    /** @return vrai si la pince s'est ouverte ou fermée depuis cet instant du trajet */
    private boolean isGripBetween(double beforeS) {
        double grip = motion.trip().gripS();
        return beforeS < grip && motion.timeS() >= grip;
    }

    void serverTick() {
        HoistStatus before = status;
        status = work();
        boolean nowDrawing = status == HoistStatus.WORKING || status == HoistStatus.NO_POWER;
        if (nowDrawing != drawing) {
            drawing = nowDrawing;
            terminalChanged();
        }
        show(HoistDockBlock.LIT, status == HoistStatus.WORKING);
        publish(status == HoistStatus.READY, motion.phase() != Phase.REST, status == HoistStatus.BLOCKED,
                status.isFault());
        if (status != before || viewChanged || Math.abs(motion.speed() - sentSpeed) > SPEED_STEP) {
            sync();
        } else if (motion.phase() != Phase.REST) {
            markChunkUnsaved();
        }
    }

    private HoistStatus work() {
        if (motion.phase() != Phase.REST) {
            return travel();
        }
        long now = level.getGameTime();
        if (now < searchAt || !level.isLoaded(here())) {
            return status;
        }
        RailNetwork rail = RailNetwork.read(level, worldPosition, getBlockState());
        count(rail);
        Predicate<ItemStack> ordered = ordered();
        searchAt = now + (status == HoistStatus.WAITING ? IDLE_SEARCH_TICKS : SEARCH_TICKS);
        cycleRequested = false; // un appui sur le bouton ne reste pas en attente
        if (!rail.contains(here())) {
            if (rail.isPartial()) {
                return HoistStatus.WAITING; // le rail n'est pas coupé : il manque une zone non chargée
            }
            recall();
        }
        HoistStatus fault = !rail.hasRail() ? HoistStatus.NO_RAIL : rail.isShared() ? HoistStatus.SHARED_RAIL
                : rail.stops().isEmpty() ? HoistStatus.NO_STOP : null;
        if (fault != null) {
            return fault;
        }
        return carried.isEmpty() ? look(rail, ordered) : bring(rail);
    }

    /** @return la place du chariot dans le monde */
    private BlockPos here() {
        return worldPosition.offset(motion.end());
    }

    private void count(RailNetwork rail) {
        stockedOrders = rail.stockedOrders();
        int newLots = rail.lotsInLoop();
        if (stops != rail.stops().size() || lots != newLots || maxLots != rail.maxLots()) {
            stops = rail.stops().size();
            lots = newLots;
            maxLots = rail.maxLots();
            viewChanged = true;
        }
    }

    /**
     * Aux ordres d'un poste, il ne porte que les lots de ses commandes en cours, et les boîtes vides : un lot sans
     * commande attendrait pour toujours dans une machine, et la boucherait.
     *
     * @return les boîtes qu'on lui demande de porter
     */
    private Predicate<ItemStack> ordered() {
        boolean all = remote ? command(Direction.UP).filter(ControlPins.Command::run).isPresent() : cycleRequested;
        SupervisionStationBlockEntity station = remote ? supervisor.get(level) : null;
        return pod -> all || station != null
                && (!pod.has(ModDataComponents.POD) || station.letsThrough(pod.get(ModDataComponents.ORDER)));
    }

    /** Les mains vides : cherche une boîte à transporter, et part la prendre si on le demande. */
    private HoistStatus look(RailNetwork rail, Predicate<ItemStack> ordered) {
        Optional<RailNetwork.Job> order = rail.findJob(here(), ordered);
        if (order.isPresent()) {
            wanted = order.get().pod();
            return go(Phase.FETCH, rail, order.get().from());
        }
        if (!motion.end().equals(BlockPos.ZERO) && level.getGameTime() - restingSince >= PARK_TICKS) {
            start(Phase.PARK, rail.path(here(), worldPosition), 0);
            return HoistStatus.WORKING;
        }
        return rail.findJob(here(), pod -> true).isPresent() ? HoistStatus.READY : HoistStatus.WAITING;
    }

    /** Une boîte dans la pince : la porte à la machine qui l'attend. */
    private HoistStatus bring(RailNetwork rail) {
        BlockPos taken = worldPosition.offset(origin);
        RailNetwork.Stop from = rail.stopAt(taken).orElse(null);
        Optional<RailNetwork.Stop> to = rail.destination(from, carried);
        if (to.isEmpty() && from != null) {
            to = rail.destination(null, carried); // la place prévue est prise : une réserve fera l'affaire
        }
        return to.map(stop -> go(Phase.BRING, rail, stop)).orElse(HoistStatus.BLOCKED);
    }

    private HoistStatus go(Phase phase, RailNetwork rail, RailNetwork.Stop stop) {
        List<BlockPos> path = rail.path(here(), stop.rail());
        if (path.isEmpty()) {
            return HoistStatus.WAITING;
        }
        double surface = new ItemEndpoint(level, stop.target()).surface();
        start(phase, path, Math.max(0, stop.rail().getY() - stop.target().getY() - surface - HANGING_DEPTH));
        return HoistStatus.WORKING;
    }

    private void start(Phase phase, List<BlockPos> path, double dropM) {
        if (!path.isEmpty()) {
            motion = new Motion(phase, path.stream().map(cell -> cell.subtract(worldPosition)).toList(), dropM, 0, 0);
            viewChanged = true;
        }
    }

    private HoistStatus travel() {
        BlockPos cell = motion.cell();
        double before = motion.timeS();
        // Jugé à pleine vitesse : arrêté, il ne tire plus de courant, et il croirait pouvoir repartir.
        if (!level.isLoaded(worldPosition.offset(motion.advanced(1).cell()))) {
            motion = motion.advanced(0);
            return HoistStatus.WAITING; // il attend au bord de la zone chargée
        }
        double speed = speedFor(NOMINAL_W);
        motion = motion.advanced(speed);
        if (!motion.cell().equals(cell) && !isTrackAt(motion.cell())) {
            motion = Motion.restAt(cell); // le rail a été coupé devant lui
            recall();
            return HoistStatus.WAITING;
        }
        if (isGripBetween(before)) {
            grip();
        }
        if (motion.isOver()) {
            motion = Motion.restAt(motion.end());
            restingSince = level.getGameTime();
            searchAt = 0;
            viewChanged = true;
        }
        return speed > 0 || !drawing ? HoistStatus.WORKING : HoistStatus.NO_POWER;
    }

    private boolean isTrackAt(BlockPos offset) {
        BlockPos pos = worldPosition.offset(offset);
        return pos.equals(worldPosition) || level.getBlockState(pos).getBlock() instanceof CeilingRailBlock;
    }

    /** En bas : prend la boîte voulue, ou pose celle qu'il tient. Si la place a changé, il remonte sans rien faire. */
    private void grip() {
        BlockPos end = here();
        RailNetwork rail = RailNetwork.read(level, worldPosition, getBlockState());
        Optional<RailNetwork.Stop> stop = rail.stopAt(end);
        if (motion.phase() == Phase.FETCH) {
            carried = stop.filter(RailNetwork.Stop::output).map(found -> found.take(wanted)).orElse(ItemStack.EMPTY);
            wanted = ItemStack.EMPTY;
            origin = motion.end();
        } else if (motion.phase() == Phase.BRING && stop.filter(found -> found.takes(carried)).isPresent()) {
            carried = stop.get().put(carried);
        }
        viewChanged = true;
    }

    /** Le chariot n'est plus sur son rail : sa boîte tombe là où il était, et il revient au garage. */
    private void recall() {
        dropCarried();
        motion = Motion.restAt(BlockPos.ZERO);
        wanted = ItemStack.EMPTY;
        viewChanged = true;
    }

    private void dropCarried() {
        if (!carried.isEmpty()) {
            BlockPos pos = worldPosition.offset(motion.cell());
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), carried);
            carried = ItemStack.EMPTY;
        }
    }

    void dropContents() {
        dropCarried();
    }

    // ---- Menu ----------------------------------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new HoistDockMenu(containerId, inventory, worldPosition);
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------

    private void sync() {
        viewChanged = false;
        sentSpeed = motion.speed();
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Motion.CODEC.encodeStart(NbtOps.INSTANCE, motion).ifSuccess(saved -> tag.put(MOTION_KEY, saved));
        tag.put(CARRIED_KEY, carried.saveOptional(registries));
        tag.put(WANTED_KEY, wanted.saveOptional(registries));
        tag.putLong(ORIGIN_KEY, origin.asLong());
        tag.putBoolean(REMOTE_KEY, remote);
        tag.putInt(STATUS_KEY, status.ordinal());
        tag.putInt(STOPS_KEY, stops);
        tag.putInt(LOTS_KEY, lots);
        tag.putInt(MAX_LOTS_KEY, maxLots);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        motion = Motion.CODEC.parse(NbtOps.INSTANCE, tag.get(MOTION_KEY)).result()
                .orElse(Motion.restAt(BlockPos.ZERO));
        carried = ItemStack.parseOptional(registries, tag.getCompound(CARRIED_KEY));
        wanted = ItemStack.parseOptional(registries, tag.getCompound(WANTED_KEY));
        origin = BlockPos.of(tag.getLong(ORIGIN_KEY));
        remote = tag.getBoolean(REMOTE_KEY);
        status = HoistStatus.values()[Math.clamp(tag.getInt(STATUS_KEY), 0, HoistStatus.values().length - 1)];
        stops = tag.getInt(STOPS_KEY);
        lots = tag.getInt(LOTS_KEY);
        maxLots = tag.getInt(MAX_LOTS_KEY);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
