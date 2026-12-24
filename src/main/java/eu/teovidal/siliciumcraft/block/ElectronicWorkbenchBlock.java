package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

/** Établi électronique : ouvre l'éditeur sur le plan tenu en main. */
public class ElectronicWorkbenchBlock extends PlanBlock {

    public static final MapCodec<ElectronicWorkbenchBlock> CODEC = simpleCodec(ElectronicWorkbenchBlock::new);
    public static final String HELP_KEY = "message.siliciumcraft.workbench.need_plan";

    public ElectronicWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<ElectronicWorkbenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected void usePlan(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        PacketDistributor.sendToPlayer(player, new OpenEditorPayload(pos, hand));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                                  CollisionContext context) {
        return table(state.getValue(FACING), 11, 14, 1);
    }

    @Override
    protected String helpKey() {
        return HELP_KEY;
    }
}
