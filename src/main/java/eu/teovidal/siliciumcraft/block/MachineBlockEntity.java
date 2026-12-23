package eu.teovidal.siliciumcraft.block;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

/**
 * Machine de fabrication posée. Elle ne tire du courant que pendant qu'elle travaille, et avance
 * d'autant plus lentement qu'elle reçoit moins que sa puissance nominale ({@code docs/03-ENERGIE.md}).
 *
 * <p>Sans rien à faire, elle s'endort : son ticker sort immédiatement jusqu'à ce que son contenu
 * change.
 */
public class MachineBlockEntity extends GridDeviceBlockEntity implements MenuProvider {

    /** Accélération maximale en surtension (sans unité). */
    private static final double MAX_SPEED = 1.5;

    /** Durée de soudure d'un composant à puissance nominale, en ticks (0,1 s). */
    private static final int TICKS_PER_COMPONENT = 2;

    /** Tolérance d'arrondi sur l'avancement, en ticks. */
    private static final double EPSILON_TICKS = 1.0e-6;

    private static final String PROGRESS_KEY = "progress_ticks";
    private static final String JOB_KEY = "job";
    private static final String SOLDERED_KEY = "soldered";

    /** Ce qu'on tire du plan posé ; recalculé seulement quand ses données changent. */
    private record Plan(Object drawing, @Nullable Pinout pinout, Optional<BoardDesign> design,
                        String fingerprint, @Nullable Bom bom, @Nullable ErcIssue.Code bomRefusal) {
    }

    private final MachineKind kind;
    private final NonNullList<ItemStack> stacks;
    private final ItemStackHandler items;
    private final IItemHandler automation;
    private final GridTerminal load;

    /** Composants déjà soudés sur la carte en cours, par identifiant de type. */
    private final Map<String, Integer> soldered = new TreeMap<>();

    /** Avancement de l'opération en cours, en ticks à puissance nominale. */
    private double progress;
    /** Durée de l'opération en cours, pour la barre de progression. */
    private double duration = 1;
    /** Empreinte du plan de l'opération en cours ; vide sans plan. */
    private String job = "";

    private MachineStatus status = MachineStatus.IDLE;
    private ErcIssue.Code refusal = ErcIssue.Code.BAD_CIRCUIT;
    private boolean drawing;
    /** Faux : rien à faire tant que le contenu ne change pas. */
    private boolean awake = true;
    @Nullable
    private Plan plan;

    public MachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE.get(), pos, state);
        this.kind = ((MachineBlock) state.getBlock()).kind();
        this.load = GridTerminal.Load.fromRating(kind.nominalV(), kind.nominalW());
        this.stacks = NonNullList.withSize(kind.slotCount(), ItemStack.EMPTY);
        this.items = new ItemStackHandler(stacks) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind.accepts(slot, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                contentsChanged();
            }
        };
        this.automation = new Automation(items, kind.outputSlot());
    }

    /** Vue offerte aux entonnoirs et autres mods : on insère les entrées, on ne retire que la sortie. */
    private record Automation(ItemStackHandler items, int outputSlot) implements IItemHandler {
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
            return items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == outputSlot ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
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

    public MachineKind kind() {
        return kind;
    }

    /** @return les emplacements tels que la machine les gère (écran, tests) */
    public ItemStackHandler items() {
        return items;
    }

    /** @return les emplacements vus par les entonnoirs et les autres mods */
    public IItemHandler automation() {
        return automation;
    }

    public MachineStatus status() {
        return status;
    }

    public double progressTicks() {
        return progress;
    }

    /** @return nombre de composants de ce type déjà soudés sur la carte en cours */
    public int soldered(String kindId) {
        return soldered.getOrDefault(kindId, 0);
    }

    /** À appeler après tout changement du contenu, même fait directement sur une pile. */
    public void contentsChanged() {
        awake = true;
        setChanged();
    }

    @Override
    public GridTerminal terminal() {
        return drawing ? load : GridTerminal.OPEN;
    }

    void serverTick() {
        if (!awake) {
            return;
        }
        awake = false; // contentsChanged() pendant le travail le remet à vrai
        status = switch (kind) {
            case LAMINATING_PRESS -> press();
            case ETCHING_STATION -> etch();
            case CNC_DRILL -> drill();
            case SOLDERING_STATION -> solder();
        };
        setLit(status == MachineStatus.WORKING);
        boolean nowDrawing = status == MachineStatus.WORKING || status == MachineStatus.NO_POWER;
        if (nowDrawing != drawing) {
            drawing = nowDrawing;
            terminalChanged();
        }
        if (drawing || status == MachineStatus.CHECKING) {
            awake = true;
        }
    }

    private void setLit(boolean lit) {
        if (getBlockState().getValue(MachineBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(MachineBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private MachineStatus press() {
        if (stack(MachineKind.BOARD_SLOT).isEmpty() || stack(MachineKind.SECOND_SLOT).isEmpty()) {
            resetJob();
            return MachineStatus.IDLE;
        }
        return advance(ModItems.COPPER_CLAD.toStack(), MachineKind.BOARD_SLOT, MachineKind.SECOND_SLOT);
    }

    private MachineStatus etch() {
        if (stack(MachineKind.BOARD_SLOT).isEmpty() || stack(MachineKind.SECOND_SLOT).isEmpty()) {
            resetJob();
            return MachineStatus.IDLE;
        }
        Plan current = plan();
        if (current == null || current.design().isEmpty()) {
            resetJob();
            return current == null ? MachineStatus.BLANK_PLAN : MachineStatus.BAD_PLAN;
        }
        BoardDesign design = current.design().get();
        keepJob(current.fingerprint());
        Optional<BoardCompiler.Outcome> outcome = BoardCompiler.request(design, current.fingerprint());
        if (outcome.isEmpty()) {
            return MachineStatus.CHECKING;
        }
        if (outcome.get() instanceof BoardCompiler.Refused refused) {
            refusal = refused.issue().code();
            return MachineStatus.REFUSED;
        }
        ItemStack result = ModItems.ETCHED_BOARD.toStack();
        result.set(ModDataComponents.DESIGN_REF, new DesignRef(design.name(), current.fingerprint()));
        return advance(result, MachineKind.BOARD_SLOT); // le plan n'est pas consommé
    }

    private MachineStatus drill() {
        DesignRef ref = stack(MachineKind.BOARD_SLOT).get(ModDataComponents.DESIGN_REF);
        if (ref == null) {
            resetJob();
            return MachineStatus.IDLE;
        }
        keepJob(ref.fingerprint());
        ItemStack result = ModItems.DRILLED_BOARD.toStack();
        result.set(ModDataComponents.DESIGN_REF, ref);
        return advance(result, MachineKind.BOARD_SLOT);
    }

    /**
     * Opération simple : avance, puis consomme une unité de chaque emplacement cité et dépose le
     * résultat.
     */
    private MachineStatus advance(ItemStack result, int... consumed) {
        if (!fitsOutput(result)) {
            return MachineStatus.OUTPUT_FULL;
        }
        duration = kind.durationTicks();
        double speed = speed();
        progress += speed;
        setChanged();
        if (progress + EPSILON_TICKS >= duration) {
            for (int slot : consumed) {
                items.extractItem(slot, 1, false);
            }
            output(result);
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /**
     * Soude un composant à la fois : il quitte son emplacement quand il est soudé, on peut donc
     * recharger en cours de route.
     */
    private MachineStatus solder() {
        DesignRef ref = stack(MachineKind.BOARD_SLOT).get(ModDataComponents.DESIGN_REF);
        Plan current = plan();
        // Plaque ou plan retiré ou remplacé : les composants déjà soudés sont rendus.
        if (!soldered.isEmpty() && (ref == null || current == null || !ref.fingerprint().equals(job)
                || !current.fingerprint().equals(job))) {
            refundSoldered();
        }
        if (ref == null || stack(MachineKind.SECOND_SLOT).isEmpty()) {
            resetJob();
            return MachineStatus.IDLE;
        }
        if (current == null || current.design().isEmpty()) {
            resetJob();
            return current == null ? MachineStatus.BLANK_PLAN : MachineStatus.BAD_PLAN;
        }
        if (!current.fingerprint().equals(ref.fingerprint())) {
            resetJob();
            return MachineStatus.MISMATCH;
        }
        Bom bom = current.bom();
        if (bom == null) {
            refusal = current.bomRefusal();
            return MachineStatus.REFUSED;
        }
        keepJob(current.fingerprint());

        BoardDesign design = current.design().get();
        ItemStack result = ModItems.PCB.toStack();
        BoardStacks.write(result, design);
        if (!design.name().isBlank()) {
            result.set(DataComponents.ITEM_NAME, Component.literal(design.name()));
        }
        if (!fitsOutput(result)) {
            return MachineStatus.OUTPUT_FULL;
        }

        int needed = bom.counts().values().stream().mapToInt(Integer::intValue).sum();
        int done = soldered.values().stream().mapToInt(Integer::intValue).sum();
        duration = Math.max(kind.durationTicks(), (double) needed * TICKS_PER_COMPONENT);
        double perComponent = needed == 0 ? duration : duration / needed;
        if (done < needed && componentSlot(bom) < 0) {
            progress = Math.min(progress, perComponent * done);
            return MachineStatus.MISSING;
        }
        double speed = speed();
        progress += speed;
        setChanged();
        while (done < needed && progress + EPSILON_TICKS >= perComponent * (done + 1)) {
            int slot = componentSlot(bom);
            if (slot < 0) {
                progress = perComponent * done;
                break;
            }
            String id = componentId(stack(slot));
            items.extractItem(slot, 1, false);
            soldered.merge(id, 1, Integer::sum);
            done++;
        }
        if (done >= needed && progress + EPSILON_TICKS >= duration) {
            items.extractItem(MachineKind.BOARD_SLOT, 1, false);
            output(result);
            soldered.clear();
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /** @return un emplacement contenant un composant qu'il reste à souder, ou -1 */
    private int componentSlot(Bom bom) {
        for (int slot = kind.inputSlots(); slot < kind.outputSlot(); slot++) {
            String id = componentId(stack(slot));
            if (!stack(slot).isEmpty() && soldered(id) < bom.counts().getOrDefault(id, 0)) {
                return slot;
            }
        }
        return -1;
    }

    /** Les identifiants des items de composants sont ceux des types de la nomenclature. */
    private static String componentId(ItemStack stack) {
        return stack.getItemHolder().unwrapKey().map(key -> key.location().getPath()).orElse("");
    }

    /** @return les composants à souder d'après le plan posé ; vide hors de la soudure ou sans plan */
    public Map<String, Integer> requiredComponents() {
        Plan current = kind == MachineKind.SOLDERING_STATION ? plan() : null;
        return current == null || current.bom() == null ? Map.of() : current.bom().counts();
    }

    /** @return composants de ce type déjà soudés ou en attente dans les emplacements */
    public int ownedComponents(String kindId) {
        int owned = soldered(kindId);
        for (int slot = kind.inputSlots(); slot < kind.outputSlot(); slot++) {
            if (componentId(stack(slot)).equals(kindId)) {
                owned += stack(slot).getCount();
            }
        }
        return owned;
    }

    /** @return le plan posé, ou {@code null} si l'emplacement ne contient pas de plan dessiné */
    @Nullable
    private Plan plan() {
        if (kind != MachineKind.ETCHING_STATION && kind != MachineKind.SOLDERING_STATION) {
            return null;
        }
        ItemStack stack = stack(MachineKind.SECOND_SLOT);
        Object logic = stack.get(ModDataComponents.LOGIC);
        Object drawing = logic != null ? logic : stack.get(ModDataComponents.SCHEMATIC);
        if (drawing == null) {
            return null;
        }
        Pinout pinout = stack.get(ModDataComponents.PINOUT);
        // Comparaison de références : les data components sont immuables.
        if (plan == null || plan.drawing() != drawing || plan.pinout() != pinout) {
            Optional<BoardDesign> design = BoardStacks.read(stack);
            Bom bom = null;
            ErcIssue.Code bomRefusal = null;
            if (design.isPresent()) {
                try {
                    bom = design.get().bom();
                } catch (ErcException refused) {
                    bomRefusal = refused.issue().code();
                }
            }
            plan = new Plan(drawing, pinout, design, design.map(BoardDesign::fingerprint).orElse(""),
                    bom, bomRefusal);
        }
        return plan;
    }

    /** @return part de la puissance nominale reçue, plafonnée à {@link #MAX_SPEED} */
    private double speed() {
        return Math.clamp(voltageV() * currentA() / kind.nominalW(), 0.0, MAX_SPEED);
    }

    private ItemStack stack(int slot) {
        return items.getStackInSlot(slot);
    }

    private boolean fitsOutput(ItemStack result) {
        ItemStack present = stack(kind.outputSlot());
        return present.isEmpty() || ItemStack.isSameItemSameComponents(present, result)
                && present.getCount() + result.getCount() <= present.getMaxStackSize();
    }

    private void output(ItemStack result) {
        ItemStack present = stack(kind.outputSlot());
        items.setStackInSlot(kind.outputSlot(),
                present.isEmpty() ? result : present.copyWithCount(present.getCount() + result.getCount()));
    }

    /** L'avancement ne vaut que pour un même plan. */
    private void keepJob(String fingerprint) {
        if (!job.equals(fingerprint)) {
            job = fingerprint;
            progress = 0;
            setChanged();
        }
    }

    private void resetJob() {
        if (progress != 0 || !job.isEmpty()) {
            progress = 0;
            job = "";
            setChanged();
        }
    }

    /** Remet les composants soudés dans les emplacements ; le surplus tombe au sol. */
    private void refundSoldered() {
        IItemHandler slots = new RangedWrapper(items, kind.inputSlots(), kind.outputSlot());
        Map<String, Integer> refunded = Map.copyOf(soldered);
        soldered.clear();
        resetJob();
        refunded.forEach((id, count) -> ModItems.forComponent(id).ifPresent(item ->
                drop(ItemHandlerHelper.insertItemStacked(slots, new ItemStack(item, count), false))));
    }

    private void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    /** Lâche le contenu et les composants déjà soudés : rien ne se perd quand on casse la machine. */
    void dropContents() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            drop(stack(slot).copy());
            items.setStackInSlot(slot, ItemStack.EMPTY);
        }
        soldered.forEach((id, count) -> ModItems.forComponent(id)
                .ifPresent((Item item) -> drop(new ItemStack(item, count))));
        soldered.clear();
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(containerId, inventory, kind, items, menuData(),
                ContainerLevelAccess.create(level, worldPosition), this::contentsChanged);
    }

    /** Valeurs que le Menu recopie vers le client à chaque changement. */
    private ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case MachineMenu.DATA_STATUS -> status.ordinal();
                    case MachineMenu.DATA_PROGRESS -> (int) Math.min(MachineMenu.PROGRESS_SCALE,
                            MachineMenu.PROGRESS_SCALE * progress / duration);
                    case MachineMenu.DATA_REFUSAL -> refusal.ordinal();
                    default -> componentData(index - MachineMenu.DATA_COMPONENTS);
                };
            }

            /** Quatre valeurs de 16 bits par type : besoin puis quantité détenue, poids faible d'abord. */
            private int componentData(int offset) {
                String id = ModItems.components().get(offset / MachineMenu.VALUES_PER_COMPONENT).getId().getPath();
                int part = offset % MachineMenu.VALUES_PER_COMPONENT;
                int value = part < 2 ? requiredComponents().getOrDefault(id, 0) : ownedComponents(id);
                return part % 2 == 0 ? value & 0xFFFF : value >>> 16;
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return MachineMenu.dataCount();
            }
        };
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
        tag.putDouble(PROGRESS_KEY, progress);
        tag.putString(JOB_KEY, job);
        CompoundTag counts = new CompoundTag();
        soldered.forEach(counts::putInt);
        tag.put(SOLDERED_KEY, counts);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        progress = Math.max(0.0, tag.getDouble(PROGRESS_KEY));
        job = tag.getString(JOB_KEY);
        soldered.clear();
        CompoundTag counts = tag.getCompound(SOLDERED_KEY);
        for (String id : counts.getAllKeys()) {
            if (counts.getInt(id) > 0) {
                soldered.put(id, Math.min(Bom.MAX_COUNT, counts.getInt(id)));
            }
        }
        awake = true;
    }
}
