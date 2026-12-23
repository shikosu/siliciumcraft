package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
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

    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_REFUSAL = 2;
    public static final int DATA_REMOTE = 3;
    public static final int DATA_TEMPERATURE = 4;
    public static final int DATA_SWITCHED_ON = 5;
    public static final int DATA_OWN_PLAN = 6;
    /** Première valeur des composants. */
    public static final int DATA_PARTS = 7;
    /** Valeur de {@link #DATA_PROGRESS} pour un panneau terminé. */
    public static final int PROGRESS_SCALE = 1000;

    public static final int WIDTH = 176;
    public static final int TOP_SLOTS_Y = 36;
    /** Panneau, puis pâte ou plan, puis panneau fini, puis bobines vides. */
    private static final int PANEL_X = 8;
    private static final int SUPPLY_X = 30;
    private static final int OUTPUT_X = 124;
    private static final int WASTE_X = 152;
    /** Pochoirs ou chargeurs, sous les deux lignes d'état. */
    private static final int FEEDERS_Y = 80;
    /** Place laissée au titre de l'inventaire. */
    private static final int LABEL_HEIGHT = 14;

    /** Marge ajoutée à la portée du joueur, en blocs, comme pour les coffres. */
    private static final double REACH_MARGIN = 4.0;

    private final AssemblyKind kind;
    private final ContainerData data;
    /** {@code null} côté client. */
    @Nullable
    private final AssemblyMachineBlockEntity machine;

    /** Côté client : inventaire vide, rempli par la synchronisation. */
    public AssemblyMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(AssemblyKind.class), null, new SimpleContainerData(dataCount()));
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
                    return kind.stackLimit(stack);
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
                return kind.accepts(slot, stack);
            }
        };
    }

    public static int dataCount() {
        return DATA_PARTS + PartsData.size();
    }

    private int slotX(int slot) {
        if (slot >= kind.outputSlot()) {
            return slot == kind.outputSlot() ? OUTPUT_X : WASTE_X;
        }
        return slot < AssemblyKind.SECOND_SUPPLY_SLOT ? slot == AssemblyKind.PANEL_SLOT ? PANEL_X : SUPPLY_X
                : PlayerSlots.GRID_X + (slot - AssemblyKind.SECOND_SUPPLY_SLOT) % PlayerSlots.COLUMNS
                        * PlayerSlots.SPACING;
    }

    private int slotY(int slot) {
        return slot < AssemblyKind.SECOND_SUPPLY_SLOT || slot >= kind.outputSlot() ? TOP_SLOTS_Y
                : FEEDERS_Y + (slot - AssemblyKind.SECOND_SUPPLY_SLOT) / PlayerSlots.COLUMNS * PlayerSlots.SPACING;
    }

    public AssemblyKind kind() {
        return kind;
    }

    public int playerInventoryY() {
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

    /** @return vrai si le four est allumé à la main */
    public boolean isSwitchedOn() {
        return data.get(DATA_SWITCHED_ON) != 0;
    }

    /** @return température du four, en degrés Celsius */
    public int temperatureC() {
        return data.get(DATA_TEMPERATURE);
    }

    /** @return vrai si les pièces demandées sont celles du plan posé dans la machine */
    public boolean isFollowingOwnPlan() {
        return data.get(DATA_OWN_PLAN) != 0;
    }

    /** @param line rang de la pièce, voir {@link PartsData} */
    public int required(int line) {
        return PartsData.required(data, DATA_PARTS, line);
    }

    public int owned(int line) {
        return PartsData.owned(data, DATA_PARTS, line);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (machine != null) {
            switch (id) {
                case BUTTON_MODE -> machine.toggleRemote();
                case BUTTON_CYCLE -> machine.requestCycle();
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
