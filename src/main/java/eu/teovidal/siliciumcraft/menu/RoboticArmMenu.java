package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Menu d'un bras robotisé. Il n'a pas d'emplacement à lui : ses boutons passent par
 * {@link #clickMenuButton}, le mécanisme du jeu pour les clics d'un menu (celui de la table d'enchantement).
 */
public class RoboticArmMenu extends AbstractContainerMenu {

    public static final int BUTTON_MODE = 0;
    public static final int BUTTON_CYCLE = 1;
    /** Premier des boutons « oublier ce mouvement ». */
    public static final int BUTTON_FORGET = 10;
    /** Premier des boutons « filtre » : l'objet tenu par le curseur devient le filtre. */
    public static final int BUTTON_FILTER = 20;

    public static final int WIDTH = 176;
    public static final int PLAYER_INVENTORY_Y = 114;
    public static final int HEIGHT = PLAYER_INVENTORY_Y + 82;

    private static final int GRID_X = 8;
    private static final int SLOT_SPACING = 18;
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final int HOTBAR_OFFSET_Y = 58;

    private final Level level;
    private final BlockPos pos;

    /** Côté client : le bras se synchronise lui-même, sa position suffit. */
    public RoboticArmMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public RoboticArmMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.ROBOTIC_ARM.get(), containerId);
        this.level = inventory.player.level();
        this.pos = pos;
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Slot(inventory, column + (row + 1) * COLUMNS, GRID_X + column * SLOT_SPACING,
                        PLAYER_INVENTORY_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot(new Slot(inventory, column, GRID_X + column * SLOT_SPACING,
                    PLAYER_INVENTORY_Y + HOTBAR_OFFSET_Y));
        }
    }

    /** @return le bras ; {@code null} s'il vient de disparaître, ou n'est pas encore arrivé chez le client */
    @Nullable
    public RoboticArmBlockEntity arm() {
        return level.getBlockEntity(pos) instanceof RoboticArmBlockEntity arm ? arm : null;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        RoboticArmBlockEntity arm = arm();
        if (arm == null || level.isClientSide) {
            return true;
        }
        if (id == BUTTON_MODE) {
            arm.toggleRemote();
        } else if (id == BUTTON_CYCLE) {
            arm.requestCycle();
        } else if (id >= BUTTON_FILTER) {
            arm.setFilter(id - BUTTON_FILTER, getCarried());
        } else {
            arm.forget(id - BUTTON_FORGET);
        }
        return true;
    }

    /** Maj-clic : échange entre l'inventaire et la barre d'accès rapide, comme dans l'écran du joueur. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        int main = COLUMNS * ROWS;
        if (!(index < main ? moveItemStackTo(stack, main, slots.size(), false)
                : moveItemStackTo(stack, 0, main, false))) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(level, pos), player, ModBlocks.ROBOTIC_ARM.get());
    }
}
