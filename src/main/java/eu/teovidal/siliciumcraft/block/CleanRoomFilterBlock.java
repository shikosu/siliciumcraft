package eu.teovidal.siliciumcraft.block;

import java.util.Locale;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.cleanroom.RoomStatus;
import eu.teovidal.siliciumcraft.energy.GridConnectable;
import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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

/**
 * Unité de filtration : elle souffle dans la case devant elle, la prise réseau est à l'opposé. Posée au
 * plafond, elle souffle vers le bas et se câble par le dessus, sans percer la salle. Le bloc est plein :
 * il fait partie de la paroi.
 */
public class CleanRoomFilterBlock extends BaseEntityBlock implements GridConnectable {

    public static final MapCodec<CleanRoomFilterBlock> CODEC = simpleCodec(CleanRoomFilterBlock::new);

    /** Sens du souffle, dans les six directions. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    /** Vrai quand elle souffle. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Préfixe des messages sur l'état de la pièce. */
    private static final String KEY = "message.siliciumcraft.clean_room.";

    public CleanRoomFilterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(LIT, false));
    }

    @Override
    protected MapCodec<CleanRoomFilterBlock> codec() {
        return CODEC;
    }

    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        return side == state.getValue(FACING).getOpposite();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    /** Elle souffle à partir de la face cliquée : un clic sous le plafond la tourne vers le bas. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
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

    /** Avec un bloc en main (un câble), on le pose au lieu d'interroger le filtre. */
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
        if (level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof CleanRoomFilterBlockEntity filter) {
            player.displayClientMessage(message(CleanRoomManager.get(serverLevel).status(filter)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static Component message(RoomStatus status) {
        if (status.result() != RoomScanner.Result.ENCLOSED) {
            return Component.translatable(KEY + status.result().name().toLowerCase(Locale.ROOT));
        }
        return Component.translatable(KEY + "enclosed", CleanAir.isoClass(status.particlesPerM3()),
                String.valueOf(Math.round(status.particlesPerM3())), status.volumeM3(), status.leaks());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CleanRoomFilterBlockEntity(pos, state);
    }
}
