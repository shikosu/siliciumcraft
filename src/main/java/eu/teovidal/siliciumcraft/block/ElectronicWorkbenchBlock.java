package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
    protected String helpKey() {
        return HELP_KEY;
    }
}
