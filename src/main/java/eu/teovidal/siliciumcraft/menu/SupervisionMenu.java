package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Menu du poste de supervision. Les commandes et l'état des machines sont lus dans la copie du poste que le
 * client reçoit déjà ; seuls les plans passent par les emplacements.
 */
public class SupervisionMenu extends AbstractContainerMenu {

    /** Un bouton par ligne et par action : {@code ligne × BUTTONS_PER_PLAN + action}. */
    private static final int BUTTONS_PER_PLAN = 8;
    private static final int ACTION_TOGGLE = 0;
    /** Pas proposés pour la quantité, en cartes. */
    private static final int[] STEPS = {1, 10, 100, -1, -10, -100};

    public static final int WIDTH = 256;
    public static final int PLANS_X = 8;
    public static final int PLANS_Y = 20;
    public static final int PLAN_SPACING = 24;
    /** L'inventaire du joueur est centré : cette fenêtre est plus large que les autres. */
    private static final int INVENTORY_SHIFT_X = 40;
    public static final int PLAYER_INVENTORY_X = PlayerSlots.GRID_X + INVENTORY_SHIFT_X;
    public static final int PLAYER_INVENTORY_Y = 132;
    public static final int HEIGHT = PLAYER_INVENTORY_Y + PlayerSlots.HEIGHT;

    private final Level level;
    private final BlockPos pos;

    public SupervisionMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos(), new ItemStackHandler(SupervisionStationBlockEntity.PLANS) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return SupervisionStationBlockEntity.isOrderable(stack);
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        });
    }

    public SupervisionMenu(int containerId, Inventory inventory, BlockPos pos, IItemHandler items) {
        super(ModMenus.SUPERVISION.get(), containerId);
        this.level = inventory.player.level();
        this.pos = pos;
        for (int slot = 0; slot < SupervisionStationBlockEntity.PLANS; slot++) {
            addSlot(new SlotItemHandler(items, slot, PLANS_X, PLANS_Y + slot * PLAN_SPACING));
        }
        PlayerSlots.add(inventory, PLAYER_INVENTORY_Y, INVENTORY_SHIFT_X, this::addSlot);
    }

    /** @return le poste ; {@code null} s'il vient de disparaître, ou n'est pas encore arrivé chez le client */
    @Nullable
    public SupervisionStationBlockEntity station() {
        return level.getBlockEntity(pos) instanceof SupervisionStationBlockEntity station ? station : null;
    }

    public static int toggleButton(int plan) {
        return plan * BUTTONS_PER_PLAN + ACTION_TOGGLE;
    }

    /** @param step un des pas de {@link #STEPS} */
    public static int stepButton(int plan, int step) {
        for (int i = 0; i < STEPS.length; i++) {
            if (STEPS[i] == step) {
                return plan * BUTTONS_PER_PLAN + 1 + i;
            }
        }
        throw new IllegalArgumentException("Pas inconnu : " + step);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int plan = Math.floorDiv(id, BUTTONS_PER_PLAN);
        int action = Math.floorMod(id, BUTTONS_PER_PLAN);
        SupervisionStationBlockEntity station = station();
        if (plan < 0 || plan >= SupervisionStationBlockEntity.PLANS || action > STEPS.length) {
            return false;
        }
        if (station != null && !level.isClientSide) {
            if (action == ACTION_TOGGLE) {
                station.toggle(plan);
            } else {
                station.addRequested(plan, STEPS[action - 1]);
            }
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int plans = SupervisionStationBlockEntity.PLANS;
        if (!(index < plans ? moveItemStackTo(stack, plans, slots.size(), true)
                : moveItemStackTo(stack, 0, plans, false))) {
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
        return stillValid(ContainerLevelAccess.create(level, pos), player, ModBlocks.SUPERVISION_STATION.get());
    }
}
