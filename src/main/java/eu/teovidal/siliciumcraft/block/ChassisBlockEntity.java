package eu.teovidal.siliciumcraft.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Queue;
import java.util.Set;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.certification.CertificateRegistry;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.menu.ChassisMenu;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.board.ComputerBoard;
import eu.teovidal.siliciumcraft.sim.computer.CardContent;
import eu.teovidal.siliciumcraft.sim.computer.CardKind;
import eu.teovidal.siliciumcraft.sim.computer.CertificateLookup;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.ComputerSpec;
import eu.teovidal.siliciumcraft.sim.cpu.DebugView;
import eu.teovidal.siliciumcraft.sim.cpu.MemoryMap;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import eu.teovidal.siliciumcraft.sim.cpu.Peripherals;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Châssis : ses cartes décident de l'ordinateur, que le {@code BoardManager} fait avancer comme n'importe
 * quelle carte.
 *
 * <p>L'ordinateur est calculé sur un autre fil. Le {@link Computer} n'est donc touché qu'à trois endroits, où
 * il n'est pas en cours de calcul : à sa création, dans {@link #beforeStep} et dans {@link #afterStep}. Ce que
 * le terminal envoie attend dans une file ; ce qu'il lit est la dernière photo ({@link Monitor}).
 */
public class ChassisBlockEntity extends BoardHostBlockEntity implements SerialHost, HostDebugger, MenuProvider {

    public static final int SLOTS = 6;
    /** Commandes du terminal en attente du prochain calcul, au plus. */
    private static final int MAX_CONTROLS = 8;
    /** Points d'arrêt à poser ou retirer en attente, au plus. */
    private static final int MAX_TOGGLES = 8;
    /**
     * Le programme d'un châssis n'est lu qu'au démarrage : on le signale utilisé toutes les 10 minutes, sinon
     * le quota du joueur l'effacerait en premier.
     */
    private static final int PROGRAM_USE_TICKS = 12_000;

    private final NonNullList<ItemStack> stacks = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    /** Copie des cartes dont vient l'ordinateur : un « changement » qui n'en modifie aucune est ignoré. */
    private List<ItemStack> installed = copyOf(stacks);
    private final ItemStackHandler items = new ItemStackHandler(stacks) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return acceptsCard(this, slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            contentsChanged();
        }
    };

    /** Ce que permettent les cartes ; recalculé quand elles changent. */
    @Nullable
    private ComputerAssembler.Assembly assembly;
    /** Révision du registre des certificats vue par {@link #assembly}. */
    private int certificateRevision;
    private boolean broken;
    private ProgramState program = ProgramState.NONE;
    private int programBytes;
    @Nullable
    private Monitor monitor;
    private final byte[] keys = new byte[Peripherals.RX_BYTES];
    private int keyCount;
    private final Queue<Computer.Control> controls = new ArrayDeque<>();
    // Débogueur : la vue demandée et la dernière lecture. Rien n'est sauvegardé ici, les points d'arrêt
    // sont dans l'état de l'ordinateur.
    private final Queue<Integer> toggles = new ArrayDeque<>();
    private SymbolTable symbols = SymbolTable.EMPTY;
    private OptionalInt debugCode = OptionalInt.empty();
    private int debugMemory = MemoryMap.RAM;
    private boolean debugRequested;
    @Nullable
    private Snapshot debugSnapshot;
    /** Points d'arrêt au dernier calcul : pour refuser tout de suite le cinquième. */
    private List<Integer> breakpoints = List.of();

    public ChassisBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHASSIS.get(), pos, state);
    }

    /** @return vrai si cette carte peut aller ici : une seule de chaque sorte dans le châssis */
    public static boolean acceptsCard(ItemStackHandler items, int slot, ItemStack stack) {
        Optional<CardKind> kind = CardStacks.kind(stack);
        if (kind.isEmpty()) {
            return false;
        }
        for (int other = 0; other < items.getSlots(); other++) {
            if (other != slot && CardStacks.kind(items.getStackInSlot(other)).equals(kind)) {
                return false;
            }
        }
        return true;
    }

    /** @return le registre des processeurs certifiés ; il n'existe que côté serveur */
    private CertificateLookup certificates() {
        if (level instanceof ServerLevel serverLevel) {
            CertificateRegistry registry = CertificateRegistry.get(serverLevel.getServer());
            certificateRevision = registry.revision();
            return registry;
        }
        certificateRevision = -1; // sans monde, la réponse sera à redemander
        return CertificateLookup.NONE;
    }

    /** Un certificat obtenu depuis le dernier assemblage sert à une carte déjà en place. */
    @Override
    public void prepare() {
        if (assembly != null && assembly.issues().contains(ComputerAssembler.Issue.NOT_CERTIFIED)
                && CertificateRegistry.get(((ServerLevel) level).getServer()).revision() != certificateRevision) {
            assembly = null;
            if (assembly().ready()) {
                terminalChanged(); // le châssis devient une charge du réseau
            }
        }
        // La position décale les châssis entre eux : ils ne consultent pas tous le disque au même tick.
        if (Math.floorMod(level.getGameTime() + worldPosition.hashCode(), PROGRAM_USE_TICKS) == 0) {
            mountedProgram().ifPresent(BlobStore.get(((ServerLevel) level).getServer())::contains);
            Optional.ofNullable(romCard().get(ModDataComponents.SYMBOLS))
                    .ifPresent(BlobStore.get(((ServerLevel) level).getServer())::contains);
        }
        super.prepare();
    }

    private ItemStack romCard() {
        return stacks.stream().filter(stack -> CardStacks.kind(stack).equals(Optional.of(CardKind.ROM)))
                .findFirst().orElse(ItemStack.EMPTY);
    }

    private Optional<BlobRef> mountedProgram() {
        return Optional.ofNullable(romCard().get(ModDataComponents.PROGRAM));
    }

    public ItemStackHandler items() {
        return items;
    }

    // ---- Cartes -----------------------------------------------------------------------

    private static List<ItemStack> copyOf(List<ItemStack> stacks) {
        return stacks.stream().map(ItemStack::copy).toList();
    }

    private void contentsChanged() {
        setChanged();
        if (!ItemStack.listMatches(installed, stacks)) {
            cardsChanged();
        }
    }

    /** L'ordinateur s'arrête et sa mémoire vive est perdue, comme quand on tire une carte d'un vrai rack. */
    private void cardsChanged() {
        installed = copyOf(stacks);
        assembly = null;
        broken = false;
        monitor = null;
        program = ProgramState.NONE;
        programBytes = 0;
        keyCount = 0;
        controls.clear();
        toggles.clear();
        symbols = SymbolTable.EMPTY;
        debugCode = OptionalInt.empty();
        debugRequested = false;
        debugSnapshot = null;
        breakpoints = List.of();
        forgetBoard();
    }

    public ComputerAssembler.Assembly assembly() {
        if (assembly == null) {
            List<CardContent> cards = stacks.stream()
                    .flatMap(stack -> CardStacks.content(stack).stream()).toList();
            assembly = ComputerAssembler.assemble(cards, certificates());
        }
        return assembly;
    }

    // ---- Fonctionnement ---------------------------------------------------------------

    @Override
    public boolean isWorkable() {
        return !broken && assembly().ready();
    }

    @Override
    protected void requestBoard() {
        ComputerSpec spec = assembly().spec(readProgram());
        start(() -> new ComputerBoard(spec), state -> {
            if (state instanceof BoardState.Computer computer) {
                return new ComputerBoard(spec, computer);
            }
            throw new IllegalArgumentException("Ce n'est pas l'état d'un ordinateur");
        });
        // La carte vient d'être créée : aucun autre fil ne la calcule encore.
        board().ifPresent(created -> {
            Computer computer = ((ComputerBoard) created).computer();
            monitor = computer.monitor();
            breakpoints = computer.breakpoints();
        });
    }

    /** @return le programme de la carte ROM, ou une mémoire effacée avec la raison dans {@link #program} */
    private RomImage readProgram() {
        programBytes = 0;
        symbols = SymbolTable.EMPTY;
        ItemStack card = romCard();
        if (card.isEmpty()) {
            program = ProgramState.NONE;
            return RomImage.EMPTY;
        }
        BlobRef ref = card.get(ModDataComponents.PROGRAM);
        if (ref == null) {
            program = ProgramState.BLANK;
            return RomImage.EMPTY;
        }
        Optional<byte[]> data = BlobStore.get(((ServerLevel) level).getServer()).read(ref);
        if (data.isEmpty()) {
            program = ProgramState.MISSING;
            SiliciumCraft.LOGGER.warn("Programme {} du châssis en {} introuvable", ref.sha256(),
                    worldPosition.toShortString());
            return RomImage.EMPTY;
        }
        if (data.get().length > assembly().romBytes()) {
            program = ProgramState.TOO_LARGE;
            return RomImage.EMPTY;
        }
        program = ProgramState.LOADED;
        symbols = Optional.ofNullable(card.get(ModDataComponents.SYMBOLS))
                .flatMap(BlobStore.get(((ServerLevel) level).getServer())::read)
                .flatMap(SymbolTable::decode).orElse(SymbolTable.EMPTY);
        programBytes = data.get().length;
        return RomImage.of(data.get());
    }

    @Override
    protected void breakDown(RuntimeException failure) {
        SiliciumCraft.LOGGER.error("Panne de l'ordinateur en {}", worldPosition.toShortString(), failure);
        broken = true;
        monitor = null;
        terminalChanged();
    }

    @Override
    protected void beforeStep(Board ready) {
        Computer computer = ((ComputerBoard) ready).computer();
        if (keyCount > 0 || !controls.isEmpty() || !toggles.isEmpty()) {
            computer.devices().receive(Arrays.copyOf(keys, keyCount));
            keyCount = 0;
            // Les points d'arrêt d'abord : « poser puis Marche », dans le même tick, doit s'arrêter.
            for (Integer address = toggles.poll(); address != null; address = toggles.poll()) {
                computer.toggleBreakpoint(address);
            }
            for (Computer.Control control = controls.poll(); control != null; control = controls.poll()) {
                computer.control(control);
            }
            markChunkUnsaved(); // un ordinateur en pause ne signale aucun changement de lui-même
        }
    }

    @Override
    protected void onRunning() {
        if (program != ProgramState.LOADED) {
            return;
        }
        Milestone.COMPUTER_RUNNING.reachedAt(level, worldPosition);
        boolean drawn = stacks.stream().flatMap(card -> CardStacks.content(card).stream())
                .filter(card -> card.kind() == CardKind.CPU).flatMap(card -> card.chips().stream())
                .anyMatch(chip -> chip.macro().isEmpty());
        if (drawn) {
            Milestone.OWN_CPU_RUNNING.reachedAt(level, worldPosition);
        }
    }

    @Override
    protected void afterStep(Board computed) {
        Computer computer = ((ComputerBoard) computed).computer();
        monitor = computer.monitor();
        breakpoints = computer.breakpoints();
        if (debugRequested) {
            debugRequested = false;
            debugSnapshot = snapshot(computer);
        }
        byte[] sent = computer.devices().takeSent();
        if (sent.length == 0) {
            return;
        }
        for (Direction side : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(side);
            // isLoaded : la liaison série ne fait charger aucun chunk.
            if (level.isLoaded(neighbor) && level.getBlockEntity(neighbor) instanceof SerialDevice device) {
                device.receive(worldPosition, sent.clone());
            }
        }
    }

    // ---- Vu par le terminal ------------------------------------------------------------

    @Override
    public void type(byte[] typed) {
        if (isWorkable()) {
            int count = Math.min(typed.length, keys.length - keyCount);
            System.arraycopy(typed, 0, keys, keyCount, count);
            keyCount += count;
        }
    }

    @Override
    public void control(Computer.Control control) {
        if (isWorkable() && controls.size() < MAX_CONTROLS) {
            controls.add(control);
        }
    }

    @Override
    public Optional<HostDebugger> debugger() {
        return Optional.of(this);
    }

    @Override
    public boolean toggleBreakpoint(int address) {
        // Ce que seront les points d'arrêt une fois les demandes en attente appliquées.
        Set<Integer> points = new LinkedHashSet<>(breakpoints);
        for (int toggled : toggles) {
            if (!points.remove(toggled & ~3)) {
                points.add(toggled & ~3);
            }
        }
        if (!points.contains(address & ~3) && points.size() >= Computer.MAX_BREAKPOINTS) {
            return false;
        }
        if (isWorkable() && toggles.size() < MAX_TOGGLES) {
            toggles.add(address);
        }
        return true;
    }

    @Override
    public void showCode(OptionalInt address) {
        debugCode = address;
    }

    @Override
    public void showMemory(int address) {
        debugMemory = address;
    }

    @Override
    public OptionalInt resolve(String target) {
        return symbols.resolve(target);
    }

    @Override
    public Optional<Snapshot> read() {
        debugRequested = true;
        return isWorkable() ? Optional.ofNullable(debugSnapshot) : Optional.empty();
    }

    /** À n'appeler qu'entre deux calculs. */
    private Snapshot snapshot(Computer computer) {
        DebugView view = computer.debugView(debugCode, debugMemory);
        Set<Integer> named = new LinkedHashSet<>(view.breakpoints());
        for (int i = 0; i < view.code().size(); i++) {
            int address = view.codeStart() + 4 * i;
            named.add(address);
            Rv32Encoding.target(view.code().get(i), address).ifPresent(named::add);
        }
        List<SymbolTable.Entry> labels = named.stream()
                .flatMap(address -> symbols.nameAt(address).stream()
                        .map(name -> new SymbolTable.Entry(address, name)))
                .toList();
        return new Snapshot(view, labels, debugCode.isEmpty());
    }

    @Override
    public Optional<Monitor> monitor() {
        return isWorkable() ? Optional.ofNullable(monitor) : Optional.empty();
    }

    // ---- Vu par l'écran ----------------------------------------------------------------

    @Override
    public ChassisStatus status() {
        if (broken) {
            return ChassisStatus.BROKEN;
        }
        if (!assembly().ready()) {
            return ChassisStatus.INCOMPLETE;
        }
        if (supply().outputV(voltageV()) < supply().minVccV()) {
            return ChassisStatus.NO_POWER;
        }
        if (board().isEmpty() || monitor == null) {
            return ChassisStatus.STARTING;
        }
        if (isStalled()) {
            return ChassisStatus.WAITING;
        }
        return monitor.stop().isPresent() ? ChassisStatus.STOPPED
                : monitor.paused() ? ChassisStatus.PAUSED : ChassisStatus.RUNNING;
    }

    public ProgramState program() {
        return program;
    }

    private int screenValue(ChassisMenu.Value value) {
        ComputerAssembler.Assembly cards = assembly();
        return switch (value) {
            case STATUS -> status().ordinal();
            case ISSUES -> cards.issues().stream().mapToInt(issue -> 1 << issue.ordinal()).sum();
            case FREQUENCY_HZ -> (int) Math.min(Integer.MAX_VALUE, Math.round(cards.frequencyHz()));
            case ROM_BYTES -> cards.romBytes();
            case RAM_BYTES -> cards.ramBytes();
            case PROGRAM -> program.ordinal();
            case PROGRAM_BYTES -> programBytes;
            case STOP -> monitor == null ? 0 : monitor.stop().map(cause -> cause.ordinal() + 1).orElse(0);
            case PC -> monitor == null ? 0 : monitor.pc();
            case SPEED_PERCENT -> (int) Math.round(100.0 * speed());
            case POWER_MW -> (int) Math.min(Integer.MAX_VALUE, Math.round(1000.0 * powerW()));
        };
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                int value = screenValue(ChassisMenu.Value.values()[index / 2]);
                return index % 2 == 0 ? value & 0xFFFF : value >>> 16;
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return ChassisMenu.DATA_COUNT;
            }
        };
        return new ChassisMenu(containerId, inventory, items, data, ContainerLevelAccess.create(level, worldPosition));
    }

    // ---- Contenu et sauvegarde ----------------------------------------------------------

    void dropContents() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot).copy();
            items.setStackInSlot(slot, ItemStack.EMPTY);
            if (level != null && !stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        stack);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        // AVANT la classe mère : elle lit l'état sauvegardé, que cardsChanged effacerait.
        cardsChanged();
        super.loadAdditional(tag, registries);
    }
}
