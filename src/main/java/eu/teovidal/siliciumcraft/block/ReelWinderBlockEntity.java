package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Embobineuse : des composants en vrac + une bobine vide → une bobine. Celle qu'elle remplit est dans la
 * première sortie : on peut l'y reprendre entamée, et la finir plus tard. Pleine, elle passe dans la seconde.
 */
public class ReelWinderBlockEntity extends MachineBlockEntity {

    public ReelWinderBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    private int currentSlot() {
        return kind().outputSlot();
    }

    private int finishedSlot() {
        return kind().outputSlot() + 1;
    }

    /** Un entonnoir ne reprend que les bobines pleines. */
    @Override
    boolean isFinished(int slot) {
        return slot == finishedSlot();
    }

    @Override
    MachineStatus work() {
        ItemStack mounted = stack(currentSlot());
        ReelContent content = mounted.get(ModDataComponents.REEL);
        if (content != null && content.isFull() && !store(mounted)) {
            return MachineStatus.OUTPUT_FULL;
        }
        boolean mounting = stack(currentSlot()).isEmpty();
        if (mounting) {
            ItemStack next = stack(MachineKind.BOARD_SLOT);
            if (next.isEmpty()) {
                resetJob();
                return MachineStatus.IDLE;
            }
            content = next.get(ModDataComponents.REEL); // null : bobine vide
        }
        int slot = partSlot(content == null ? null : content.item());
        if (slot < 0) {
            return MachineStatus.MISSING;
        }
        int before = content == null ? 0 : content.count();
        duration = ReelContent.CAPACITY;
        progress = Math.clamp(progress, before, before + 1);
        double speed = speed();
        progress += speed * ReelContent.CAPACITY / kind().durationTicks();
        setChanged();
        int added = Math.min((int) (progress + EPSILON_TICKS) - before,
                Math.min(stack(slot).getCount(), ReelContent.CAPACITY - before));
        if (added > 0) {
            ItemStack reel = ModItems.COMPONENT_REEL.toStack();
            reel.set(ModDataComponents.REEL, new ReelContent(stack(slot).getItem(), before + added));
            items().extractItem(slot, added, false);
            if (mounting) {
                items().extractItem(MachineKind.BOARD_SLOT, 1, false);
            }
            items().setStackInSlot(currentSlot(), reel);
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /** Range la bobine pleine. @return faux s'il n'y a plus de place */
    private boolean store(ItemStack reel) {
        ItemStack stored = stack(finishedSlot());
        if (!stored.isEmpty() && !(ItemStack.isSameItemSameComponents(stored, reel)
                && stored.getCount() < stored.getMaxStackSize())) {
            return false;
        }
        items().setStackInSlot(finishedSlot(), reel.copyWithCount(stored.getCount() + 1));
        items().setStackInSlot(currentSlot(), ItemStack.EMPTY);
        progress = 0;
        return true;
    }

    /** @return le premier emplacement qui contient ce composant, ou n'importe lequel sans précision ; −1 sinon */
    private int partSlot(@Nullable Item wanted) {
        for (int slot = kind().inputSlots(); slot < kind().outputSlot(); slot++) {
            ItemStack stack = stack(slot);
            if (!stack.isEmpty() && (wanted == null || stack.is(wanted))) {
                return slot;
            }
        }
        return -1;
    }
}
