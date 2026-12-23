package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Segment de convoyeur. Il est passif : un {@link ConveyorMotorBlock} fait avancer toute la ligne. Les
 * pièces vont vers {@link #FACING}, le sens dans lequel regardait le joueur à la pose.
 */
public class ConveyorBlock extends BaseEntityBlock implements IndustrialPart {

    public static final MapCodec<ConveyorBlock> CODEC = simpleCodec(ConveyorBlock::new);

    /** Sens de la marche. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Une autre ligne arrive par la gauche du sens de la marche. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    /** Une autre ligne arrive par la droite du sens de la marche. */
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    /** La bande défile. */
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");

    /** Hauteur de la surface de transport, en blocs, comme dans le modèle. */
    public static final double SURFACE = 12.0 / 16.0;

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

    public ConveyorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LEFT, false).setValue(RIGHT, false).setValue(RUNNING, false));
    }

    @Override
    protected MapCodec<? extends ConveyorBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEFT, RIGHT, RUNNING);
    }

    /** @return vrai si ce segment envoie des pièces de ce côté */
    protected boolean sendsTo(BlockState state, Direction side) {
        return side == state.getValue(FACING);
    }

    /** @return vrai si {@code neighbour}, placé du côté {@code side}, envoie ses pièces vers nous */
    static boolean isFedFrom(Direction side, BlockState neighbour) {
        return neighbour.getBlock() instanceof ConveyorBlock conveyor
                && conveyor.sendsTo(neighbour, side.getOpposite());
    }

    /**
     * @param side côté du segment par lequel une pièce se présente
     * @return son trajet ; {@code null} par l'avant, d'où rien n'entre
     */
    @Nullable
    static Belt.Entry entryFrom(BlockState state, Direction side) {
        Direction facing = state.getValue(FACING);
        if (side == facing) {
            return null;
        }
        return side == facing.getCounterClockWise() ? Belt.Entry.LEFT
                : side == facing.getClockWise() ? Belt.Entry.RIGHT : Belt.Entry.BACK;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            state = withNeighbour(state, side,
                    context.getLevel().getBlockState(context.getClickedPos().relative(side)));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return withNeighbour(state, side, neighbour);
    }

    private static BlockState withNeighbour(BlockState state, Direction side, BlockState neighbour) {
        Direction facing = state.getValue(FACING);
        if (side == facing.getCounterClockWise()) {
            return state.setValue(LEFT, isFedFrom(side, neighbour));
        }
        return side == facing.getClockWise() ? state.setValue(RIGHT, isFedFrom(side, neighbour)) : state;
    }

    // ---- Poser et reprendre une pièce à la main ------------------------------------------

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // Avec un convoyeur, un moteur… en main, ou sur un côté : on construit la ligne.
        if (hitResult.getDirection() != Direction.UP || isPart(stack)
                || !(level.getBlockEntity(pos) instanceof ConveyorBlockEntity conveyor)) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (!conveyor.belt().hasRoom(Belt.MIDDLE)) {
            return ItemInteractionResult.CONSUME;
        }
        if (!level.isClientSide) {
            conveyor.drop(stack.copy());
            stack.setCount(0);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static boolean isPart(ItemStack stack) {
        return Block.byItem(stack.getItem()) instanceof IndustrialPart;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof ConveyorBlockEntity conveyor) || conveyor.belt().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.getInventory().placeItemBackInInventory(conveyor.take(0, Integer.MAX_VALUE));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---- Le bloc -------------------------------------------------------------------------

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ConveyorBlockEntity conveyor) {
            conveyor.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConveyorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CONVEYOR.get(), level.isClientSide
                ? (tickLevel, pos, tickState, conveyor) -> conveyor.clientTick()
                : (tickLevel, pos, tickState, conveyor) -> conveyor.serverTick());
    }
}
