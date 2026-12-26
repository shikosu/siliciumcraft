package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Menu de la station du chariot : deux boutons, aucun emplacement. La station se synchronise elle-même. */
public class HoistDockMenu extends AbstractContainerMenu {

    public static final int BUTTON_MODE = 0;
    public static final int BUTTON_CYCLE = 1;

    private final Level level;
    private final BlockPos pos;

    public HoistDockMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public HoistDockMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.HOIST_DOCK.get(), containerId);
        this.level = inventory.player.level();
        this.pos = pos;
    }

    /** @return la station ; {@code null} si elle vient de disparaître, ou n'est pas encore arrivée chez le client */
    @Nullable
    public HoistDockBlockEntity dock() {
        return level.getBlockEntity(pos) instanceof HoistDockBlockEntity dock ? dock : null;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        HoistDockBlockEntity dock = dock();
        if (dock != null && !level.isClientSide) {
            switch (id) {
                case BUTTON_MODE -> dock.toggleRemote();
                case BUTTON_CYCLE -> dock.requestCycle();
                default -> {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(level, pos), player, ModBlocks.HOIST_DOCK.get());
    }
}
