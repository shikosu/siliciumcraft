package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.fabrication.SeriesRecipe;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Menu commun aux machines de la ligne de montage. */
public class AssemblyMenu extends AbstractContainerMenu {

    public static final int BUTTON_MODE = 0;
    public static final int BUTTON_CYCLE = 1;
    public static final int BUTTON_SMALL_CHIPS = 2;

    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_REFUSAL = 2;
    public static final int DATA_REMOTE = 3;
    public static final int DATA_TEMPERATURE = 4;
    public static final int DATA_SWITCHED_ON = 5;
    public static final int DATA_PLAN_SLOT = 6;
    public static final int DATA_LEAVING_SMALL_CHIPS = 7;
    public static final int DATA_CURRENT_DIP = 8;
    public static final int DATA_PLAN_ID = 9;
    /** Première valeur des composants. */
    public static final int DATA_PARTS = 10;
    /** Valeur de {@link #DATA_PLAN_ID} sans plan. */
    public static final int NO_PLAN_ID = -1;
    /** Valeur de {@link #DATA_PROGRESS} pour un panneau terminé. */
    public static final int PROGRESS_SCALE = 1000;

    public static final int WIDTH = 176;
    public static final int TOP_SLOTS_Y = 36;
    /** Panneau, puis pâte, soudure ou plan, puis panneau fini, puis bobines vides. */
    private static final int PANEL_X = 8;
    private static final int SUPPLY_X = 30;
    private static final int OUTPUT_X = 124;
    private static final int WASTE_X = 152;
    /** Pochoirs ou chargeurs, sous les deux lignes d'état. */
    private static final int FEEDERS_Y = 80;
    /**
     * Ligne de composants : les modèles, leurs bobines finies dessous, puis les matières. Sans titres : avec eux, la
     * fenêtre dépasserait les 240 pixels que le jeu garantit ; survoler un emplacement vide dit ce qu'il attend.
     */
    private static final int REELS_Y = FEEDERS_Y + PlayerSlots.SPACING;
    private static final int MATERIALS_Y = REELS_Y + PlayerSlots.SPACING + 4;
    /** Testeur de lots : les puces et les rebuts, sous les plans et les boîtiers. */
    private static final int CHIPS_Y = FEEDERS_Y + PlayerSlots.SPACING + 4;
    /** Lot en cours, à gauche de la barre de progression. */
    public static final int LOT_X = SUPPLY_X;
    /** Place laissée au titre de l'inventaire. */
    private static final int LABEL_HEIGHT = 14;

    /** Marge ajoutée à la portée du joueur, en blocs, comme pour les coffres. */
    private static final double REACH_MARGIN = 4.0;

    private final AssemblyKind kind;
    private final ContainerData data;
    /** Côté client : dernier plan vu dans la machine, et son numéro. */
    private ItemStack seenPlan = ItemStack.EMPTY;
    private int seenPlanId = NO_PLAN_ID;
    /** Côté client : la copie de la machine que dessine le jeu ; {@code null} si elle n'est pas encore arrivée. */
    @Nullable
    private AssemblyMachineBlockEntity seenMachine;
    /** {@code null} côté client. */
    @Nullable
    private final AssemblyMachineBlockEntity machine;

    /** Côté client : inventaire vide, rempli par la synchronisation. */
    public AssemblyMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(AssemblyKind.class), null, new SimpleContainerData(dataCount()));
        this.seenMachine = inventory.player.level().getBlockEntity(buffer.readBlockPos())
                instanceof AssemblyMachineBlockEntity found ? found : null;
    }

    public AssemblyMenu(int containerId, Inventory inventory, AssemblyMachineBlockEntity machine,
                        ContainerData data) {
        this(containerId, inventory, machine.kind(), machine, data);
    }

    private AssemblyMenu(int containerId, Inventory inventory, AssemblyKind kind,
                         @Nullable AssemblyMachineBlockEntity machine, ContainerData data) {
        super(ModMenus.ASSEMBLY.get(), containerId);
        this.kind = kind;
        this.data = data;
        this.machine = machine;
        IItemHandlerModifiable items = machine == null ? clientItems(kind) : machine.items();
        for (int slot = 0; slot < kind.slotCount(); slot++) {
            addSlot(new SlotItemHandler(items, slot, slotX(slot), slotY(slot)) {
                /** Sans cela, la limite par objet de l'inventaire est ignorée : 16 bobines dans un chargeur. */
                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return kind.stackLimit(getSlotIndex(), stack);
                }

                @Override
                public void setChanged() {
                    if (machine != null) {
                        machine.contentsChanged(); // un maj-clic agrandit la pile sur place
                    }
                }
            });
        }
        PlayerSlots.add(inventory, playerInventoryY(), this::addSlot);
        addDataSlots(data);
    }

    private static IItemHandlerModifiable clientItems(AssemblyKind kind) {
        return new ItemStackHandler(kind.slotCount()) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind.accepts(slot, stack, this);
            }
        };
    }

    public static int dataCount() {
        return DATA_PARTS + PartsData.size();
    }

    private int slotX(int slot) {
        if (kind.isPodMachine() && slot != AssemblyKind.PANEL_SLOT && slot != kind.outputSlot()) {
            int first = slot < kind.outputSlot() ? AssemblyKind.FIRST_SUPPLY_SLOT : kind.outputSlot() + 1;
            return PlayerSlots.GRID_X + (slot - first) * PlayerSlots.SPACING;
        }
        if (!kind.isSeries() && slot >= kind.outputSlot()) {
            return slot == kind.outputSlot() ? OUTPUT_X : WASTE_X;
        }
        return slot < AssemblyKind.SECOND_SUPPLY_SLOT ? slot == AssemblyKind.PANEL_SLOT ? PANEL_X : SUPPLY_X
                : PlayerSlots.GRID_X + (slot - AssemblyKind.SECOND_SUPPLY_SLOT) % PlayerSlots.COLUMNS
                        * PlayerSlots.SPACING;
    }

    private int slotY(int slot) {
        if (kind.isPodMachine()) {
            return slot == AssemblyKind.PANEL_SLOT || slot == kind.outputSlot() ? TOP_SLOTS_Y
                    : slot < kind.outputSlot() ? FEEDERS_Y : CHIPS_Y;
        }
        if (kind.isSeries() && slot >= AssemblyKind.SECOND_SUPPLY_SLOT) {
            return kind.isModelSlot(slot) ? FEEDERS_Y : kind.isProductSlot(slot) ? REELS_Y : MATERIALS_Y;
        }
        return slot < AssemblyKind.SECOND_SUPPLY_SLOT || slot >= kind.outputSlot() ? TOP_SLOTS_Y
                : FEEDERS_Y + (slot - AssemblyKind.SECOND_SUPPLY_SLOT) / PlayerSlots.COLUMNS * PlayerSlots.SPACING;
    }

    public AssemblyKind kind() {
        return kind;
    }

    /** @return côté client, le lot en cours d'une machine à lots ; vide si elle est au repos */
    public ItemStack lot() {
        return kind.isPodMachine() && seenMachine != null ? seenMachine.inside() : ItemStack.EMPTY;
    }

    public int playerInventoryY() {
        if (kind.isSeries()) {
            return MATERIALS_Y + PlayerSlots.SPACING + LABEL_HEIGHT;
        }
        if (kind.isPodMachine()) {
            boolean hasChips = kind.slotCount() > kind.outputSlot() + 1;
            return (hasChips ? CHIPS_Y : FEEDERS_Y) + PlayerSlots.SPACING + LABEL_HEIGHT;
        }
        int feeders = Math.max(0, kind.outputSlot() - AssemblyKind.SECOND_SUPPLY_SLOT);
        return FEEDERS_Y + Math.ceilDiv(feeders, PlayerSlots.COLUMNS) * PlayerSlots.SPACING + LABEL_HEIGHT;
    }

    public int height() {
        return playerInventoryY() + PlayerSlots.HEIGHT;
    }

    public AssemblyStatus status() {
        return AssemblyStatus.values()[data.get(DATA_STATUS)];
    }

    /** @return le défaut du plan, quand l'état est {@link AssemblyStatus#REFUSED} */
    public ErcIssue.Code refusal() {
        return ErcIssue.Code.values()[data.get(DATA_REFUSAL)];
    }

    /** @return avancement entre 0 et 1 */
    public float progress() {
        return data.get(DATA_PROGRESS) / (float) PROGRESS_SCALE;
    }

    public boolean isRemote() {
        return data.get(DATA_REMOTE) != 0;
    }

    /** @return vrai si la machine est allumée à la main */
    public boolean isSwitchedOn() {
        return data.get(DATA_SWITCHED_ON) != 0;
    }

    /** @return température du four ou du bain, en degrés Celsius */
    public int temperatureC() {
        return data.get(DATA_TEMPERATURE);
    }

    /** @return un numéro de 15 bits propre à ce plan, à une collision près */
    public static int planId(String fingerprint) {
        return fingerprint.hashCode() & 0x7FFF;
    }

    /**
     * Le plan suivi par la machine. Une fois parti avec son panneau, il est encore connu : l'écran l'a déjà vu.
     *
     * @return l'item qui porte ce plan ; vide s'il n'a jamais été dans la machine, mais au poste par exemple
     */
    public ItemStack planStack() {
        int id = data.get(DATA_PLAN_ID);
        int slot = data.get(DATA_PLAN_SLOT);
        ItemStack present = slot >= 0 && slot < kind.slotCount() ? slots.get(slot).getItem() : ItemStack.EMPTY;
        if (!present.isEmpty() && (slot != AssemblyKind.PANEL_SLOT || isPanelOf(present, id))) {
            seenPlan = present.copy();
            seenPlanId = id;
        }
        return seenPlanId == id ? seenPlan : ItemStack.EMPTY;
    }

    /** Le panneau suivant peut arriver un instant avant le numéro de son plan. */
    private static boolean isPanelOf(ItemStack panel, int id) {
        DesignRef ref = panel.get(ModDataComponents.DESIGN_REF);
        return ref != null && planId(ref.fingerprint()) == id;
    }

    /** @return vrai si cette placeuse laisse les petites puces à l'inséreuse, en DIP */
    public boolean isLeavingSmallChips() {
        return data.get(DATA_LEAVING_SMALL_CHIPS) != 0;
    }

    /** @return les pièces de ce plan que pose cette machine, dans l'ordre des lignes de composants */
    public PartsList share(PartsList parts) {
        return kind.share(parts, data.get(DATA_CURRENT_DIP) != 0);
    }

    /** @param line rang de la pièce, voir {@link PartsData} */
    public int required(int line) {
        return PartsData.required(data, DATA_PARTS, line);
    }

    public int owned(int line) {
        return PartsData.owned(data, DATA_PARTS, line);
    }

    /** @return ce que la ligne de composants a de cette matière */
    public int owned(SeriesRecipe.Material material) {
        return IntStream.range(0, kind.outputSlot()).filter(kind::isMaterialSlot)
                .mapToObj(slot -> slots.get(slot).getItem()).filter(material.test())
                .mapToInt(ItemStack::getCount).sum();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (machine != null) {
            switch (id) {
                case BUTTON_MODE -> machine.toggleRemote();
                case BUTTON_CYCLE -> machine.requestCycle();
                case BUTTON_SMALL_CHIPS -> machine.toggleSmallChips();
                default -> {
                    return false;
                }
            }
        }
        return true;
    }

    /** Maj-clic : de la machine vers le joueur, ou du joueur vers les entrées. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < kind.slotCount()
                ? moveItemStackTo(stack, kind.slotCount(), slots.size(), true)
                : moveItemStackTo(stack, 0, kind.outputSlot(), false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** Le menu se ferme si la machine est cassée, ou si le joueur s'éloigne. */
    @Override
    public boolean stillValid(Player player) {
        return machine == null || !machine.isRemoved()
                && player.canInteractWithBlock(machine.getBlockPos(), REACH_MARGIN);
    }
}
