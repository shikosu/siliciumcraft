package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Contacteur de puissance : un interrupteur du réseau d'énergie commandé par la redstone. Sous signal,
 * il relie le câble de devant au câble de derrière ; sans signal, la borne arrière est isolée.
 *
 * <p>Le réseau voit une prise arrière qui apparaît et disparaît : il est reconstruit par la même voie
 * que lorsqu'un bloc tourne. Pour borner ce coût, le contacteur est anti-rebond : il attend que le signal
 * n'ait pas bougé pendant {@link #DELAY_TICKS}, et deux manœuvres sont séparées d'au moins
 * {@link #MIN_HOLD_TICKS}. Un signal qui change à chaque tick ne le fait donc pas bouger.
 */
public class ContactorBlock extends BaseEntityBlock implements GridConnectable {

    public static final MapCodec<ContactorBlock> CODEC = simpleCodec(ContactorBlock::new);

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Contacts fermés : le courant passe. */
    public static final BooleanProperty CLOSED = BooleanProperty.create("closed");

    /** Temps de réponse de l'électroaimant, en ticks. */
    public static final int DELAY_TICKS = 2;
    /** Durée minimale entre deux manœuvres, en ticks : la cadence limite d'un appareil mécanique. */
    public static final int MIN_HOLD_TICKS = 4;

    private static final float CLICK_VOLUME = 0.6F;
    private static final float CLICK_PITCH = 0.8F;

    /** Boîtier sur son rail, en pixels, avant tourné vers le nord. */
    private static final FacingShapes SHAPES = new FacingShapes(Block.box(3, 0, 0, 13, 13, 16));

    public ContactorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CLOSED, false));
    }

    @Override
    protected MapCodec<ContactorBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CLOSED);
    }

    /** La borne avant est toujours reliée à son câble ; l'arrière seulement contacts fermés. */
    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        Direction front = state.getValue(FACING);
        return side == front || state.getValue(CLOSED) && side == front.getOpposite();
    }

    /** Les deux câbles restent dessinés jusqu'aux bornes, ouvert comme fermé. */
    @Override
    public boolean showsCableArm(BlockState state, Direction side) {
        return side.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Posé à côté d'un signal déjà présent : il se ferme après le même délai. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!oldState.is(this)) {
            checkSignal(state, level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbourBlock,
                                   BlockPos neighbourPos, boolean movedByPiston) {
        checkSignal(state, level, pos);
    }

    private void checkSignal(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ContactorBlockEntity contactor)) {
            return;
        }
        boolean signal = level.hasNeighborSignal(pos);
        contactor.observe(signal, level.getGameTime());
        // Une seule échéance en attente : scheduleTick ignore la demande s'il y en a déjà une.
        if (signal != state.getValue(CLOSED)) {
            level.scheduleTick(pos, this, DELAY_TICKS);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof ContactorBlockEntity contactor)) {
            return;
        }
        boolean signal = level.hasNeighborSignal(pos);
        long now = level.getGameTime();
        contactor.observe(signal, now);
        if (signal == state.getValue(CLOSED)) {
            return;
        }
        long wait = contactor.ticksBeforeSwitching(now);
        if (wait > 0) {
            level.scheduleTick(pos, this, (int) wait);
            return;
        }
        contactor.switched(now);
        // UPDATE_KNOWN_SHAPE : les bras des câbles ne changent pas, inutile de consulter les voisins.
        level.setBlock(pos, state.setValue(CLOSED, signal), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.playSound(null, pos, signal ? SoundEvents.COPPER_BULB_TURN_ON : SoundEvents.COPPER_BULB_TURN_OFF,
                SoundSource.BLOCKS, CLICK_VOLUME, CLICK_PITCH);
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
        return new ContactorBlockEntity(pos, state);
    }
}
