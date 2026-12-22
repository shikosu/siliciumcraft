package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.network.OpenLogicEditorPayload;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredItem;

/** Établi logique : ouvre l'éditeur logique sur le plan tenu en main. */
public class LogicWorkbenchBlock extends PlanBlock {

    public static final MapCodec<LogicWorkbenchBlock> CODEC = simpleCodec(LogicWorkbenchBlock::new);
    public static final String HELP_KEY = "message.siliciumcraft.logic_workbench.need_plan";

    public LogicWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<LogicWorkbenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected DeferredItem<?> plan() {
        return ModItems.LOGIC_PLAN;
    }

    @Override
    protected void usePlan(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        PacketDistributor.sendToPlayer(player, new OpenLogicEditorPayload(pos, hand));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                                  CollisionContext context) {
        return table(state.getValue(FACING), 12, 16, 2.5);
    }

    @Override
    protected String helpKey() {
        return HELP_KEY;
    }
}
