package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Menu du châssis : six emplacements de cartes et l'état de l'ordinateur. */
public class ChassisMenu extends AbstractContainerMenu {

    /** Valeurs envoyées à l'écran, sur deux fois 16 bits chacune. */
    public enum Value {
        STATUS, ISSUES, FREQUENCY_HZ, ROM_BYTES, RAM_BYTES, PROGRAM, PROGRAM_BYTES, STOP, PC, SPEED_PERCENT, POWER_MW
    }

    public static final int DATA_COUNT = 2 * Value.values().length;
    public static final int WIDTH = 176;
    public static final int SLOTS_Y = 18;
    public static final int PLAYER_INVENTORY_Y = 138;
    public static final int HEIGHT = PLAYER_INVENTORY_Y + 82;

    private static final int SLOT_SPACING = 18;
    private static final int CARDS_X = 35;
    private static final int GRID_X = 8;
    private static final int COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int HOTBAR_OFFSET_Y = 58;
    /** Marge ajoutée à la portée du joueur, en blocs, comme pour les coffres. */
    private static final double REACH_MARGIN = 4.0;

    private final IItemHandlerModifiable items;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Côté client : inventaire vide, rempli par la synchronisation. */
    public ChassisMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, clientItems(), new SimpleContainerData(DATA_COUNT), ContainerLevelAccess.NULL);
    }

    public ChassisMenu(int containerId, Inventory inventory, IItemHandlerModifiable items, ContainerData data,
                       ContainerLevelAccess access) {
        super(ModMenus.CHASSIS.get(), containerId);
        this.items = items;
        this.data = data;
        this.access = access;
        for (int slot = 0; slot < ChassisBlockEntity.SLOTS; slot++) {
            addSlot(new SlotItemHandler(items, slot, CARDS_X + slot * SLOT_SPACING, SLOTS_Y));
        }
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Slot(inventory, column + (row + 1) * COLUMNS, GRID_X + column * SLOT_SPACING,
                        PLAYER_INVENTORY_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot(new Slot(inventory, column, GRID_X + column * SLOT_SPACING,
                    PLAYER_INVENTORY_Y + HOTBAR_OFFSET_Y));
        }
        addDataSlots(data);
    }

    private static IItemHandlerModifiable clientItems() {
        return new ItemStackHandler(ChassisBlockEntity.SLOTS) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return ChassisBlockEntity.acceptsCard(this, slot, stack);
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
    }

    public int value(Value value) {
        int low = 2 * value.ordinal();
        return data.get(low) & 0xFFFF | (data.get(low + 1) & 0xFFFF) << 16;
    }

    /** Maj-clic : du châssis vers le joueur, ou du joueur vers un emplacement de carte. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < ChassisBlockEntity.SLOTS
                ? moveItemStackTo(stack, ChassisBlockEntity.SLOTS, slots.size(), true)
                : moveItemStackTo(stack, 0, ChassisBlockEntity.SLOTS, false);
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

    /** Le menu se ferme si le châssis est cassé ou remplacé, ou si le joueur s'éloigne. */
    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof ChassisBlockEntity chassis
                && chassis.items() == items && player.canInteractWithBlock(pos, REACH_MARGIN), true);
    }
}
