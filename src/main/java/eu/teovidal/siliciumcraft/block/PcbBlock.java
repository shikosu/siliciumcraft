package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.network.OpenBoardPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

/** Carte électronique posée, fabriquée d'après un plan. */
public class PcbBlock extends BoardHostBlock {

    public static final MapCodec<PcbBlock> CODEC = simpleCodec(PcbBlock::new);

    /** Circuit imprimé à plat et connecteur central, en pixels. */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(Block.box(0, 0, 0, 16, 3, 16),
            Block.box(5.5, 3, 6, 10.5, 6, 10)));

    public PcbBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<PcbBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PcbBlockEntity(pos, state);
    }

    /** Clic droit : l'écran de la carte. Le serveur le demande au client, comme pour les établis. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new OpenBoardPayload(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
