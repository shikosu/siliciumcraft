package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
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

/** Menu du générateur à combustion : un emplacement de combustible et l'inventaire du joueur. */
public class CombustionGeneratorMenu extends AbstractContainerMenu {

    public static final int DATA_FUEL = 0;
    public static final int DATA_VOLTAGE = 1;
    public static final int DATA_POWER = 2;
    public static final int DATA_COUNT = 3;
    /** Valeur de {@link #DATA_FUEL} pour un foyer plein. */
    public static final int FUEL_SCALE = 1000;

    public static final int WIDTH = 176;
    public static final int HEIGHT = 162;
    public static final int INVENTORY_Y = 80;
    private static final int FUEL_X = 26;
    private static final int FUEL_Y = 30;
    private static final int GRID_X = 8;
    private static final int SLOT_SPACING = 18;
    private static final int COLUMNS = 9;
    private static final int HOTBAR_OFFSET_Y = 58;

    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Côté client : inventaire vide, rempli par la synchronisation. */
    public CombustionGeneratorMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return CombustionGeneratorBlockEntity.isFuel(stack);
            }
        }, new SimpleContainerData(DATA_COUNT), ContainerLevelAccess.NULL);
    }

    public CombustionGeneratorMenu(int containerId, Inventory inventory, IItemHandlerModifiable fuel,
                                   ContainerData data, ContainerLevelAccess access) {
        super(ModMenus.COMBUSTION_GENERATOR.get(), containerId);
        this.data = data;
        this.access = access;
        addSlot(new SlotItemHandler(fuel, 0, FUEL_X, FUEL_Y));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Slot(inventory, column + (row + 1) * COLUMNS, GRID_X + column * SLOT_SPACING,
                        INVENTORY_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot(new Slot(inventory, column, GRID_X + column * SLOT_SPACING, INVENTORY_Y + HOTBAR_OFFSET_Y));
        }
        addDataSlots(data);
    }

    /** @return part restante du combustible allumé, entre 0 et 1 */
    public float fuelLeft() {
        return data.get(DATA_FUEL) / (float) FUEL_SCALE;
    }

    public int voltageV() {
        return data.get(DATA_VOLTAGE);
    }

    public int powerW() {
        return data.get(DATA_POWER);
    }

    /** Maj-clic : du foyer vers le joueur, ou un combustible vers le foyer. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index == 0 ? moveItemStackTo(stack, 1, slots.size(), true)
                : moveItemStackTo(stack, 0, 1, false);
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

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.COMBUSTION_GENERATOR.get());
    }
}
