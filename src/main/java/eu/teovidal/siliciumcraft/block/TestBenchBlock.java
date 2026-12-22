package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.progression.BenchService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** Banc de test : essaie la porte dessinée sur le plan tenu en main. */
public class TestBenchBlock extends PlanBlock {

    public static final MapCodec<TestBenchBlock> CODEC = simpleCodec(TestBenchBlock::new);
    public static final String HELP_KEY = "message.siliciumcraft.test_bench.need_plan";

    public TestBenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<TestBenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected void usePlan(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        BenchService.start(player, hand);
    }

    @Override
    protected String helpKey() {
        return HELP_KEY;
    }
}
