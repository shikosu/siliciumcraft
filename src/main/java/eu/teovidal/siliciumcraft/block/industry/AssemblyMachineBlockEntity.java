package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.fabrication.PartsCounter;
import eu.teovidal.siliciumcraft.menu.AssemblyMenu;
import eu.teovidal.siliciumcraft.menu.PartsData;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Machine de la ligne de montage. Elle prend un panneau, le travaille, et le range en sortie.
 *
 * <p>Elle ne commence que sur un ordre : le bouton Cycle en Manuel ; {@code RUN} ou le poste de supervision en
 * Distance. Un panneau commencé se termine toujours.
 */
public abstract class AssemblyMachineBlockEntity extends ControlledGridBlockEntity
        implements MenuProvider, PartsCounter, Supervised {

    /** « Manque : … », pour l'écran du poste de supervision. */
    static final String MISSING_KEY = "screen.siliciumcraft.assembly.missing";

    /** Aucun emplacement. */
    static final int NO_SLOT = -1;

    /** Tolérance d'arrondi sur l'avancement, en ticks. */
    static final double EPSILON_TICKS = 1.0e-6;
    /** Durée du passage d'un panneau sur lequel la machine n'a rien à faire, en ticks (1 s). */
    private static final double PASS_TICKS = 20;
    /** Attente entre deux vérifications, sans panneau en cours ou devant une sortie bouchée, en ticks. */
    private static final int IDLE_PERIOD_TICKS = 4;
    /** Part de la durée pendant laquelle le panneau entre, puis celle où il sort (sans unité). */
    private static final double SLIDE_SHARE = 0.15;
    /** Changement de vitesse trop faible pour prévenir le client (sans unité). */
    private static final double SPEED_STEP = 0.05;

    private static final String REMOTE_KEY = "remote";
    private static final String STATUS_KEY = "status";
    private static final String INSIDE_KEY = "inside";
    private static final String PROGRESS_KEY = "progress_ticks";
    private static final String DURATION_KEY = "duration_ticks";
    private static final String SPEED_KEY = "speed";

    private final AssemblyKind kind;
    private final NonNullList<ItemStack> stacks;
    private final ItemStackHandler items;
    private final IItemHandler automation = new Automation(false);
    private final IItemHandler lineExit = new Automation(true);
    private final SupervisorLink supervisor = new SupervisorLink();

    private boolean remote;
    boolean cycleRequested;
    private AssemblyStatus status = AssemblyStatus.IDLE;
    /** Défaut du plan, avec l'état {@link AssemblyStatus#REFUSED}. */
    ErcIssue.Code refusal = ErcIssue.Code.BAD_CIRCUIT;

    /** Panneau en cours de travail ; vide au repos. */
    private ItemStack inside = ItemStack.EMPTY;
    /** Avancement et durée du travail, en ticks à puissance nominale. */
    double progress;
    double duration = 1;
    /** Part de la puissance nominale reçue ; 0 à l'arrêt. */
    private double speed;
    private double sentSpeed;
    private boolean drawing;
    /** Vrai une fois que le réseau a mesuré cette charge : au moins un tick après {@link #drawing}. */
    private boolean measured;
    private boolean contentsChanged = true;
    /** Instant avant lequel il est inutile de réessayer une sortie bouchée, en ticks de jeu. */
    private long deliverAt;
    /** Vrai si le client doit recevoir le nouvel état. */
    private boolean viewChanged;

    protected AssemblyMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ASSEMBLY_MACHINE.get(), pos, state);
        this.kind = ((AssemblyMachineBlock) state.getBlock()).kind();
        this.stacks = NonNullList.withSize(kind.slotCount(), ItemStack.EMPTY);
        this.items = new ItemStackHandler(stacks) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind.accepts(slot, stack, this);
            }

            @Override
            protected int getStackLimit(int slot, ItemStack stack) {
                return kind.stackLimit(slot, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                if (isVisible(slot)) {
                    viewChanged();
                }
                contentsChanged();
            }
        };
    }

    /** Crée la BlockEntity d'une machine : appelée par le jeu à la pose et au chargement. */
    public static AssemblyMachineBlockEntity create(BlockPos pos, BlockState state) {
        return switch (((AssemblyMachineBlock) state.getBlock()).kind()) {
            case PASSIVES_LINE, DISCRETES_LINE -> new SeriesLineBlockEntity(pos, state);
            case ETCHING_LINE -> new EtchingLineBlockEntity(pos, state);
            case SPINDLE_DRILL -> new SpindleDrillBlockEntity(pos, state);
            case SCREEN_PRINTER -> new ScreenPrinterBlockEntity(pos, state);
            case PICK_AND_PLACE -> new PickAndPlaceBlockEntity(pos, state);
            case REFLOW_OVEN -> new ReflowOvenBlockEntity(pos, state);
            case INSERTER -> new InserterBlockEntity(pos, state);
            case WAVE_SOLDERER -> new WaveSoldererBlockEntity(pos, state);
            case DEPANELER -> new DepanelerBlockEntity(pos, state);
            case POD_LOADER -> new PodLoaderBlockEntity(pos, state);
            case PHOTO_CELL -> new PhotoCellBlockEntity(pos, state);
            case PROCESS_CELL -> new ProcessCellBlockEntity(pos, state);
            case WAFER_PROBER -> new WaferProberBlockEntity(pos, state);
        };
    }

    // ---- Accès -----------------------------------------------------------------------------------

    public AssemblyKind kind() {
        return kind;
    }

    public ItemStackHandler items() {
        return items;
    }

    /** @return les emplacements vus par les bras, les entonnoirs et les autres mods */
    public IItemHandler automation() {
        return automation;
    }

    /** @return les emplacements vus du bout de la ligne : seul le panneau fini en sort */
    public IItemHandler lineExit() {
        return lineExit;
    }

    public AssemblyStatus status() {
        return status;
    }

    public boolean isRemote() {
        return remote;
    }

    /** @return le panneau en cours de travail ; vide au repos */
    public ItemStack inside() {
        return inside;
    }

    /** @return avancement du panneau en cours, de 0 à 1 */
    public double progress(double partialTick) {
        return Math.clamp((progress + speed * partialTick) / duration, 0.0, 1.0);
    }

    /** @return température du four ou du bain, en degrés Celsius ; 0 pour une machine qui ne chauffe pas */
    public double temperatureC() {
        return 0;
    }

    /** @return vrai si la chauffe a été allumée à la main ; toujours faux pour une machine qui ne chauffe pas */
    public boolean isSwitchedOn() {
        return false;
    }

    /**
     * Un panneau dans la machine, pour le rendu.
     *
     * @param position part de la longueur de la machine déjà parcourue, de 0 à 1
     */
    public record PanelView(ItemStack stack, double position) {
    }

    /** @return les panneaux à dessiner : il entre, s'arrête au milieu pendant le travail, puis repart */
    public List<PanelView> panels(double partialTick) {
        if (inside.isEmpty()) {
            return List.of();
        }
        double done = progress(partialTick);
        double position = done < SLIDE_SHARE ? 0.5 * done / SLIDE_SHARE
                : done > 1 - SLIDE_SHARE ? 1 - 0.5 * (1 - done) / SLIDE_SHARE : 0.5;
        return List.of(new PanelView(inside, position));
    }

    /** @return durée du travail lui-même, en ticks, pour cadencer une pièce mobile */
    public double workTicks() {
        return duration * (1 - 2 * SLIDE_SHARE);
    }

    /** @return avancement du travail lui-même, de 0 à 1, sans l'entrée ni la sortie du panneau */
    public double work(double partialTick) {
        return Math.clamp((progress(partialTick) - SLIDE_SHARE) / (1 - 2 * SLIDE_SHARE), 0.0, 1.0);
    }

    final ItemStack stack(int slot) {
        return items.getStackInSlot(slot);
    }

    @Override
    public SupervisorLink supervisor() {
        return supervisor;
    }

    @Override
    public Component report() {
        return status.shortText();
    }

    /** Un panneau en réserve, qu'aucune commande n'a encore pris, ne compte pas. */
    @Override
    public boolean isHoldingWork() {
        SupervisionStationBlockEntity station = supervisor.get(level);
        return isBusy() || station != null && (station.owns(order(stack(AssemblyKind.PANEL_SLOT)))
                || station.owns(order(stack(kind.outputSlot()))));
    }

    // ---- Écran -----------------------------------------------------------------------------------

    public void toggleRemote() {
        remote = !remote;
        cycleRequested = false;
        contentsChanged();
    }

    public void requestCycle() {
        cycleRequested = !remote;
        contentsChanged();
    }

    /** À appeler après tout changement du contenu, même fait directement sur une pile. */
    public void contentsChanged() {
        contentsChanged = true;
        setChanged();
    }

    // ---- Fonctionnement ------------------------------------------------------------------------------

    @Override
    public boolean hasPins(Direction side) {
        return side == Direction.UP;
    }

    @Override
    public GridTerminal terminal() {
        return drawing ? GridTerminal.Load.fromRating(kind.nominalV(), kind.nominalW()) : GridTerminal.OPEN;
    }

    /**
     * Pour les tutoriels : travaille un panneau en un temps donné, sans rien simuler.
     *
     * @param panel vide pour s'arrêter
     */
    public void demonstrate(ItemStack panel, int ticks) {
        inside = panel;
        progress = 0;
        duration = ticks;
        speed = panel.isEmpty() ? 0 : 1;
    }

    void clientTick() {
        progress = Math.min(duration, progress + speed);
    }

    void serverTick() {
        if (!needsTick() && !contentsChanged
                && Math.floorMod(level.getGameTime() + worldPosition.hashCode(), IDLE_PERIOD_TICKS) != 0) {
            return;
        }
        contentsChanged = false;
        deliver();
        AssemblyStatus before = status;
        status = work();
        measured = drawing;
        boolean nowDrawing = isDrawing();
        if (nowDrawing != drawing) {
            drawing = nowDrawing;
            terminalChanged();
        }
        show(AssemblyMachineBlock.LIT, isShining());
        publish(status.isReady(), isBusy(), hasProduct() || !stack(kind.outputSlot()).isEmpty(), status.isFault());
        if (status != before || viewChanged || Math.abs(speed - sentSpeed) > SPEED_STEP) {
            sync();
        } else if (isBusy()) {
            markChunkUnsaved();
        }
    }

    /**
     * Pousse ce qui est fini au bout de la ligne : dans la machine voisine, sur un convoyeur ou dans un coffre.
     * Deux machines côte à côte n'ont donc besoin de rien entre elles.
     */
    private void deliver() {
        if (level.getGameTime() < deliverAt || !hasProduct()) {
            return;
        }
        deliverAt = level.getGameTime() + IDLE_PERIOD_TICKS;
        Direction flow = AssemblyMachineBlock.flow(getBlockState());
        IItemHandler next = ItemPorts.at(level, worldPosition.relative(flow, kind.cells()), flow.getOpposite());
        if (next == null) {
            return;
        }
        for (int slot = kind.outputSlot(); slot < items.getSlots(); slot++) {
            ItemStack finished = kind.isProductSlot(slot) ? stack(slot) : ItemStack.EMPTY;
            ItemStack rest = finished.isEmpty() ? finished : ItemPorts.insert(next, finished.copy(), false);
            if (rest.getCount() != finished.getCount()) {
                items.setStackInSlot(slot, rest);
            }
        }
    }

    /** @return vrai si une pièce finie attend de sortir */
    private boolean hasProduct() {
        for (int slot = kind.outputSlot(); slot < items.getSlots(); slot++) {
            if (kind.isProductSlot(slot) && !stack(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Commence un travail. @param ticks sa durée à puissance nominale */
    final void begin(ItemStack work, double ticks) {
        inside = work;
        progress = 0;
        duration = ticks;
        viewChanged();
    }

    /** Vide la machine : son travail est fini, et déjà rangé. */
    final void end() {
        inside = ItemStack.EMPTY;
        speed = 0;
        viewChanged();
    }

    /**
     * @param result ce que la machine vient de faire
     * @return vrai si le travail en cours est fini
     */
    final boolean isDone(AssemblyStatus result) {
        return progress + EPSILON_TICKS >= duration && result == AssemblyStatus.WORKING;
    }

    /** À appeler quand un panneau entre, sort, ou s'arrête. */
    final void viewChanged() {
        viewChanged = true;
    }

    /** @return vrai s'il faut calculer cette machine à chaque tick */
    boolean needsTick() {
        return isBusy() || drawing;
    }

    /** @return vrai si la tension et le courant mesurés sont ceux de cette machine en marche */
    final boolean isMeasured() {
        return measured;
    }

    /** Fait avancer la machine d'un tick. @return ce qu'elle a fait */
    AssemblyStatus work() {
        if (inside.isEmpty()) {
            speed = 0;
            ItemStack next = stack(AssemblyKind.PANEL_SLOT);
            // Marqué dès maintenant : la place en sortie se juge sur le panneau tel qu'il sortira.
            next = withOrder(next.copyWithCount(Math.min(next.getCount(), batch(next))));
            AssemblyStatus ready = next.isEmpty() ? emptyStatus()
                    : !kind.isPodMachine() && !next.has(ModDataComponents.DESIGN_REF) ? AssemblyStatus.BLANK_PANEL
                    : !passes(next) ? prepare(next)
                    : fits(kind.outputSlot(), next) ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
            boolean ordered = ready == AssemblyStatus.READY && isOrdered(next);
            cycleRequested = false; // un appui sur le bouton ne reste pas en attente
            if (!ordered) {
                boolean awaiting = ready == AssemblyStatus.READY && remote && supervisor.get(level) != null;
                return awaiting ? AssemblyStatus.AWAITING_ORDER : ready;
            }
            ItemStack panel = launch(items.extractItem(AssemblyKind.PANEL_SLOT, next.getCount(), false));
            begin(panel, passes(panel) ? PASS_TICKS : start(panel));
        }
        AssemblyStatus result = passes(inside) ? advance(duration) : process(inside);
        if (isDone(result)) {
            store(kind.outputSlot(), passes(inside) ? inside : finish(inside));
            end();
        }
        return result;
    }

    /** @return l'état d'une machine sans rien à travailler */
    AssemblyStatus emptyStatus() {
        return AssemblyStatus.IDLE;
    }

    /** @return vrai si le client dessine ce que contient cet emplacement */
    boolean isVisible(int slot) {
        return false;
    }

    /** @return vrai si la machine n'a rien à faire sur ce panneau : il la traverse sans être touché */
    boolean passes(ItemStack panel) {
        return false;
    }

    /** @return le nombre de panneaux identiques travaillés à la fois, au plus */
    int batchLimit() {
        return 1;
    }

    /** Aux ordres d'un poste, pas plus de panneaux que n'en demande la commande. */
    private int batch(ItemStack panel) {
        SupervisionStationBlockEntity station = supervisor.get(level);
        if (batchLimit() == 1 || !remote || isRunning() || station == null || station.owns(order(panel))
                || design(panel) == null) {
            return batchLimit();
        }
        return Math.clamp(station.panelsToStart(design(panel).fingerprint(), boards(panel)), 1, batchLimit());
    }

    /** @return {@link AssemblyStatus#READY} si ce panneau peut être travaillé, ou ce qui manque */
    abstract AssemblyStatus prepare(ItemStack panel);

    /** Commence un panneau : prend les matières. @return la durée du travail, en ticks */
    abstract double start(ItemStack panel);

    /** Avance d'un tick. */
    AssemblyStatus process(ItemStack panel) {
        return advance(duration);
    }

    /** @return part de la puissance nominale reçue au dernier calcul */
    final double speed() {
        return speed;
    }

    /** Mesure la vitesse de la machine. @param working faux si elle est au repos */
    final void measureSpeed(boolean working) {
        speed = working ? speedFor(kind.nominalW()) : 0;
    }

    /** Avance jusqu'à cette limite au plus. */
    final AssemblyStatus advance(double limit) {
        measureSpeed(true);
        progress = Math.max(progress, Math.min(limit, progress + speed));
        return speed > 0 || !measured ? AssemblyStatus.WORKING : AssemblyStatus.NO_POWER;
    }

    final void pause() {
        speed = 0;
    }

    /** @return ce que devient le panneau */
    abstract ItemStack finish(ItemStack panel);

    boolean isBusy() {
        return !inside.isEmpty();
    }

    boolean isDrawing() {
        return status == AssemblyStatus.WORKING || status == AssemblyStatus.NO_POWER;
    }

    boolean isShining() {
        return status == AssemblyStatus.WORKING;
    }

    /** @return vrai si on demande de travailler ce panneau, qui est prêt */
    boolean isOrdered(ItemStack panel) {
        if (!remote) {
            return cycleRequested;
        }
        SupervisionStationBlockEntity station = supervisor.get(level);
        return isRunning() || station != null && station.letsThrough(order(panel));
    }

    /** @return la commande qui a compté ce panneau ; {@code null} si aucune */
    @Nullable
    static UUID order(ItemStack panel) {
        return panel.get(ModDataComponents.ORDER);
    }

    /**
     * La première machine à prendre un panneau le compte dans une commande, et il en garde la marque : la ligne peut
     * donc commencer n'importe où, au panneau cuivré comme au panneau percé. La marque d'une commande disparue ne
     * vaut plus rien.
     *
     * @return ce panneau, marqué de la commande qui le comptera ; le même s'il n'y a rien à compter
     */
    private ItemStack withOrder(ItemStack panel) {
        SupervisionStationBlockEntity station = supervisor.get(level);
        if (station == null || design(panel) == null || station.owns(order(panel))) {
            return panel;
        }
        UUID order = station.openOrder(design(panel).fingerprint());
        if (order == null) {
            return panel;
        }
        ItemStack marked = panel.copy();
        marked.set(ModDataComponents.ORDER, order);
        return marked;
    }

    /** À appeler quand un panneau entre : le compte dans sa commande. @return ce panneau, marqué */
    final ItemStack launch(ItemStack panel) {
        ItemStack marked = withOrder(panel);
        if (marked != panel) {
            supervisor.get(level).panelsStarted(order(marked), boards(marked) * marked.getCount());
        }
        return marked;
    }

    /** @return vrai si {@code RUN} vaut 1 */
    final boolean isRunning() {
        return command(Direction.UP).map(command -> command.run()).orElse(false);
    }

    /** @return vrai pour un panneau percé dont tous les composants sont traversants : ni pâte, ni placeuse, ni four */
    static boolean isThroughHoleOnly(ItemStack panel) {
        return panel.is(ModItems.DRILLED_PANEL.get())
                && panel.getOrDefault(ModDataComponents.THROUGH_HOLE_ONLY, false);
    }

    @Nullable
    static DesignRef design(ItemStack panel) {
        return panel.get(ModDataComponents.DESIGN_REF);
    }

    /** @return vrai si les petites puces de ce panneau, laissées par la placeuse, attendent l'inséreuse */
    static boolean isMarkedDip(ItemStack panel) {
        return panel.getOrDefault(ModDataComponents.SMALL_CHIPS_IN_DIP, false);
    }

    /** @return le nombre de cartes de ce panneau */
    static int boards(ItemStack panel) {
        return panel.getOrDefault(ModDataComponents.BOARDS, 1);
    }

    final boolean fits(int slot, ItemStack result) {
        ItemStack present = stack(slot);
        return present.isEmpty() || ItemStack.isSameItemSameComponents(present, result)
                && present.getCount() + result.getCount() <= present.getMaxStackSize();
    }

    final void store(int slot, ItemStack result) {
        if (!result.isEmpty()) {
            items.setStackInSlot(slot, result.copyWithCount(stack(slot).getCount() + result.getCount()));
        }
    }

    /** Lâche le contenu : rien ne se perd quand on casse la machine. */
    void dropContents() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            drop(stack(slot).copy());
            items.setStackInSlot(slot, ItemStack.EMPTY);
        }
        if (!inside.isEmpty()) {
            refund(inside).forEach(this::drop);
        }
        inside = ItemStack.EMPTY;
    }

    /** @return ce que rend la machine cassée pour cette pièce, qui n'est pas finie */
    List<ItemStack> refund(ItemStack work) {
        return List.of(work);
    }

    final void drop(ItemStack stack) {
        if (!stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    // ---- Entonnoirs, bras et convoyeurs --------------------------------------------------------------

    /** @return vrai si l'automatisation peut déposer cet objet ; à la main, on range comme on veut */
    boolean isWanted(int slot, ItemStack stack) {
        return true;
    }

    /** Vue offerte aux autres blocs : on insère ce qui sert, on ne retire que ce qui est fini. */
    private final class Automation implements IItemHandler {

        private final boolean exit;

        /** @param exit vrai pour le bout de la ligne, qui ne rend que le panneau fini */
        private Automation(boolean exit) {
            this.exit = exit;
        }

        @Override
        public int getSlots() {
            return items.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return exit || !isWanted(slot, stack) ? stack : items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            boolean finished = kind.isProductSlot(slot) || !exit && slot >= kind.outputSlot();
            return finished ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return items.isItemValid(slot, stack);
        }
    }

    // ---- Composants ----------------------------------------------------------------------------------

    @Override
    public Map<String, Integer> requiredComponents() {
        return Map.of();
    }

    @Override
    public int ownedComponents(String kindId) {
        return 0;
    }

    @Override
    public List<PartsList.Chips> requiredChips() {
        return List.of();
    }

    @Override
    public int ownedChips(ChipKey key) {
        return 0;
    }

    /** @return l'emplacement dont le plan est suivi ; {@link #NO_SLOT} si ce plan est ailleurs, au poste par exemple */
    int currentPlanSlot() {
        return NO_SLOT;
    }

    /** @return ce qui distingue le plan suivi des autres, pour l'écran */
    int currentPlanId() {
        return AssemblyMenu.NO_PLAN_ID;
    }

    /** @return vrai si, dans le travail en cours ou à venir, les petites puces sont en DIP */
    boolean isCurrentDip() {
        return false;
    }

    /** @return vrai si cette placeuse laisse les petites puces à l'inséreuse, en DIP */
    public boolean isLeavingSmallChips() {
        return false;
    }

    /** Change le réglage précédent ; sans effet sur les autres machines. */
    public void toggleSmallChips() {
        // Seule la placeuse a ce réglage.
    }

    // ---- Menu ----------------------------------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeEnum(kind);
        buffer.writeBlockPos(worldPosition);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new AssemblyMenu(containerId, inventory, this, menuData());
    }

    /** Valeurs que le menu recopie vers le client à chaque changement. */
    private ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case AssemblyMenu.DATA_STATUS -> status.ordinal();
                    case AssemblyMenu.DATA_PROGRESS -> (int) (AssemblyMenu.PROGRESS_SCALE * progress(0));
                    case AssemblyMenu.DATA_REFUSAL -> refusal.ordinal();
                    case AssemblyMenu.DATA_REMOTE -> remote ? 1 : 0;
                    case AssemblyMenu.DATA_SWITCHED_ON -> isSwitchedOn() ? 1 : 0;
                    case AssemblyMenu.DATA_TEMPERATURE -> (int) Math.round(temperatureC());
                    case AssemblyMenu.DATA_PLAN_SLOT -> currentPlanSlot();
                    case AssemblyMenu.DATA_PLAN_ID -> currentPlanId();
                    case AssemblyMenu.DATA_LEAVING_SMALL_CHIPS -> isLeavingSmallChips() ? 1 : 0;
                    case AssemblyMenu.DATA_CURRENT_DIP -> isCurrentDip() ? 1 : 0;
                    default -> PartsData.encode(AssemblyMachineBlockEntity.this, index - AssemblyMenu.DATA_PARTS);
                };
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return AssemblyMenu.dataCount();
            }
        };
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------

    private void sync() {
        viewChanged = false;
        sentSpeed = speed;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
        tag.putBoolean(REMOTE_KEY, remote);
        tag.put(INSIDE_KEY, inside.saveOptional(registries));
        saveMotion(tag);
    }

    private void saveMotion(CompoundTag tag) {
        tag.putInt(STATUS_KEY, status.ordinal());
        tag.putDouble(PROGRESS_KEY, progress);
        tag.putDouble(DURATION_KEY, duration);
        tag.putDouble(SPEED_KEY, speed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        remote = tag.getBoolean(REMOTE_KEY);
        inside = ItemStack.parseOptional(registries, tag.getCompound(INSIDE_KEY));
        status = AssemblyStatus.values()[Math.clamp(tag.getInt(STATUS_KEY), 0, AssemblyStatus.values().length - 1)];
        duration = Math.max(1.0, tag.getDouble(DURATION_KEY));
        progress = Math.clamp(tag.getDouble(PROGRESS_KEY), 0.0, duration);
        speed = tag.getDouble(SPEED_KEY);
        contentsChanged = true;
    }

    /**
     * Le client ne reçoit que ce qu'il dessine : un panneau sans son plan, qui peut être gros. Le contenu, lui,
     * passe par le menu.
     */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put(INSIDE_KEY, sentInside().saveOptional(registries));
        saveMotion(tag);
        return tag;
    }

    /** @return ce que le client reçoit du travail en cours */
    ItemStack sentInside() {
        return new ItemStack(inside.getItem());
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
