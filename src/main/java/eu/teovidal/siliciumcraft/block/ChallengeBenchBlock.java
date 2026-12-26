package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.network.OpenChallengesPayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Banc de défis ({@code docs/17-DEFIS.md}). Il ne garde rien : les records sont ceux du joueur et du serveur, et le plan
 * reste dans l'inventaire. Il n'a donc ni BlockEntity, ni emplacement, ni prise de courant, et tous les bancs du monde
 * montrent le même classement.
 */
public class ChallengeBenchBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<ChallengeBenchBlock> CODEC = simpleCodec(ChallengeBenchBlock::new);

    /** Socle, pupitre et tableau d'affichage, en pixels : voir le modèle dans {@code art/}. */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(Block.box(0, 0, 0, 16, 2, 16),
            Block.box(1, 2, 5, 15, 8, 15), Block.box(1, 8, 11, 15, 16, 14)));

    public ChallengeBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<ChallengeBenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer,
                    new OpenChallengesPayload(pos, serverPlayer.getData(ModAttachments.CHALLENGES)));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
