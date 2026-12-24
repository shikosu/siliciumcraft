package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Disjoncteur : deux bornes (devant et derrière), comme le contacteur. Un clic bascule la manette, un clic en
 * étant accroupi (mains vides) change le calibre. Il s'ouvre seul en cas de surintensité
 * ({@link eu.teovidal.siliciumcraft.sim.grid.BreakerCurve}) et ne se réarme qu'à la main.
 */
public class CircuitBreakerBlock extends BaseEntityBlock implements GridConnectable {

    public static final MapCodec<CircuitBreakerBlock> CODEC = simpleCodec(CircuitBreakerBlock::new);

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Manette levée : le courant passe. */
    public static final BooleanProperty CLOSED = ContactorBlock.CLOSED;

    /** Messages de la barre d'action ; un argument, le calibre en ampères. */
    public static final String RATING_KEY = "message.siliciumcraft.breaker.rating";
    public static final String CLOSED_KEY = "message.siliciumcraft.breaker.closed";
    public static final String OPENED_KEY = "message.siliciumcraft.breaker.opened";
    public static final String HOT_KEY = "message.siliciumcraft.breaker.hot";

    private static final float CLICK_VOLUME = 0.6F;
    private static final float LEVER_UP_PITCH = 1.2F;
    private static final float LEVER_DOWN_PITCH = 0.9F;
    private static final float TRIP_PITCH = 1.6F;
    private static final int TRIPPED_SIGNAL = 15;

    /** Module sur son rail, en pixels, avant tourné vers le nord. */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(
            Block.box(3, 0, 0, 13, 13, 16), Block.box(5.5, 13, 8, 10.5, 16, 14)));

    public CircuitBreakerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CLOSED, true));
    }

    @Override
    protected MapCodec<CircuitBreakerBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CLOSED);
    }

    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        Direction front = state.getValue(FACING);
        return side == front || state.getValue(CLOSED) && side == front.getOpposite();
    }

    @Override
    public boolean showsCableArm(BlockState state, Direction side) {
        return side.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Un câble en main se pose contre le disjoncteur au lieu d'actionner la manette. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return stack.getItem() instanceof BlockItem
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CircuitBreakerBlockEntity breaker) {
            String message;
            if (player.isShiftKeyDown()) {
                breaker.selectNextRating();
                message = RATING_KEY;
            } else if (state.getValue(CLOSED)) {
                breaker.open();
                message = OPENED_KEY;
                click(level, pos, SoundEvents.LEVER_CLICK, LEVER_DOWN_PITCH);
            } else if (breaker.close()) {
                message = CLOSED_KEY;
                click(level, pos, SoundEvents.LEVER_CLICK, LEVER_UP_PITCH);
            } else {
                message = HOT_KEY;
            }
            player.displayClientMessage(Component.translatable(message, breaker.ratingA()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Bruit du déclenchement. */
    static void tripSound(Level level, BlockPos pos) {
        click(level, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, TRIP_PITCH);
    }

    private static void click(Level level, BlockPos pos, SoundEvent sound, float pitch) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, CLICK_VOLUME, pitch);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** 15 s'il a déclenché ; une manette baissée à la main ne signale rien. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CircuitBreakerBlockEntity breaker && breaker.isTripped()
                ? TRIPPED_SIGNAL : 0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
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
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CircuitBreakerBlockEntity(pos, state);
    }
}
