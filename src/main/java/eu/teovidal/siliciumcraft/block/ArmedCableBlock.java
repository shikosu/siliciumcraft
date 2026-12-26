package eu.teovidal.siliciumcraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * Base de tous les câbles (énergie, signaux, réseau) : un cœur, et un bras vers chaque voisin raccordé.
 *
 * <p>{@link PipeBlock} (la base de la plante de chorus) fournit les six propriétés
 * {@code north … down} et la forme « cœur + bras ».
 */
public abstract class ArmedCableBlock extends PipeBlock implements EntityBlock {

    /** @param apothem demi-largeur du câble, en blocs */
    protected ArmedCableBlock(float apothem, Properties properties) {
        super(apothem, properties);
        BlockState state = stateDefinition.any();
        for (Direction side : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(side), false);
        }
        registerDefaultState(state);
    }

    /**
     * @param side      côté du câble où se trouve ce voisin
     * @param neighbour état du voisin
     * @return vrai si le câble s'y raccorde
     */
    protected abstract boolean reaches(Direction side, BlockState neighbour);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    /** À la pose : un bras vers chaque voisin qui se raccorde. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction side : Direction.values()) {
            BlockState neighbour = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            state = withArm(state, side, neighbour);
        }
        return state;
    }

    /** Appelée quand le voisin du côté {@code side} change : on met à jour le bras de ce côté. */
    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return withArm(state, side, neighbour);
    }

    private BlockState withArm(BlockState state, Direction side, BlockState neighbour) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(side),
                reaches(side, neighbour));
    }

    /** Un câble est trop fin pour arrêter la lumière du ciel ({@code PipeBlock} l'arrête par défaut). */
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }
}
