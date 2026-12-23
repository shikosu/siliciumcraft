package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Rail de plafond où roule le chariot d'une {@link HoistDockBlock}. Il se raccorde seul aux rails voisins, virages et
 * embranchements compris. Il n'a ni mémoire ni calcul : la station le parcourt elle-même ({@link RailNetwork}).
 */
public class CeilingRailBlock extends Block implements IndustrialPart {

    public static final MapCodec<CeilingRailBlock> CODEC = simpleCodec(CeilingRailBlock::new);

    /** Les quatre directions horizontales, parmi celles du jeu. */
    private static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;

    /** Dessous du rail, en pixels. */
    private static final double BOTTOM = 11;
    private static final VoxelShape CORE = Block.box(4, BOTTOM, 4, 12, 16, 12);
    private static final Map<Direction, VoxelShape> ARMS = Map.of(
            Direction.NORTH, Block.box(4, BOTTOM, 0, 12, 16, 4),
            Direction.SOUTH, Block.box(4, BOTTOM, 12, 12, 16, 16),
            Direction.WEST, Block.box(0, BOTTOM, 4, 4, 16, 12),
            Direction.EAST, Block.box(12, BOTTOM, 4, 16, 16, 12));

    public CeilingRailBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            state = state.setValue(SIDES.get(side), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<CeilingRailBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        Direction.Plane.HORIZONTAL.forEach(side -> builder.add(SIDES.get(side)));
    }

    /** @return vrai si le chariot peut passer par ce côté d'un bloc : un rail, ou l'avant d'une station */
    static boolean isTrack(BlockState state, Direction side) {
        return state.getBlock() instanceof CeilingRailBlock
                || state.getBlock() instanceof HoistDockBlock && state.getValue(HoistDockBlock.FACING) == side;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState neighbour = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            state = state.setValue(SIDES.get(side), isTrack(neighbour, side.getOpposite()));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        return side.getAxis().isHorizontal()
                ? state.setValue(SIDES.get(side), isTrack(neighbour, side.getOpposite())) : state;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState result = state;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            result = result.setValue(SIDES.get(rotation.rotate(side)), state.getValue(SIDES.get(side)));
        }
        return result;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            shape = state.getValue(SIDES.get(side)) ? Shapes.or(shape, ARMS.get(side)) : shape;
        }
        return shape;
    }
}
