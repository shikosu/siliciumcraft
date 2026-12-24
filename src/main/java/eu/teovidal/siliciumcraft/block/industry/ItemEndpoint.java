package eu.teovidal.siliciumcraft.block.industry;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.items.IItemHandler;

/** Un bloc où un bras prend ou dépose : un convoyeur, ou tout ce qui a un inventaire. */
record ItemEndpoint(Level level, BlockPos pos) {

    boolean exists() {
        return conveyor() != null || inventory(Direction.UP) != null || inventory(Direction.DOWN) != null;
    }

    private ConveyorBlockEntity conveyor() {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ConveyorBlockEntity conveyor
                ? conveyor : null;
    }

    private IItemHandler inventory(Direction side) {
        return ItemPorts.at(level, pos, side);
    }

    /** Prend des objets d'une seule sorte. */
    ItemStack take(Predicate<ItemStack> filter, int limit, boolean simulate) {
        ConveyorBlockEntity conveyor = conveyor();
        if (conveyor != null) {
            int index = conveyor.find(filter);
            if (index < 0) {
                return ItemStack.EMPTY;
            }
            ItemStack present = conveyor.belt().pieces().get(index).load();
            return simulate ? present.copyWithCount(Math.min(limit, present.getCount()))
                    : conveyor.take(index, limit);
        }
        IItemHandler inventory = ItemPorts.outputOf(level, pos, Direction.UP);
        return inventory == null ? ItemStack.EMPTY : ItemPorts.extract(inventory, filter, limit, simulate);
    }

    /** Dépose ce qui tient. @return ce qui reste */
    ItemStack put(ItemStack stack, boolean simulate) {
        ConveyorBlockEntity conveyor = conveyor();
        if (conveyor != null) {
            return conveyor.automation().insertItem(0, stack, simulate);
        }
        IItemHandler inventory = inventory(Direction.UP);
        return inventory == null ? stack : ItemPorts.insert(inventory, stack, simulate);
    }

    /** @return hauteur où se pose un objet, en blocs au-dessus du bas du bloc */
    double surface() {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ConveyorBlock) {
            return ConveyorBlock.SURFACE;
        }
        VoxelShape shape = state.getShape(level, pos);
        return shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y);
    }
}
