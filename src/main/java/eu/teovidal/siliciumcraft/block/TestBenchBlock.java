package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.progression.BenchService;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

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

    /** Boîtier, en retrait d'un pixel à l'avant. Dimensions en pixels, 16 par bloc. */
    private static VoxelShape shape(Direction front) {
        return switch (front) {
            case SOUTH -> Block.box(0, 0, 0, 16, 15, 15);
            case EAST -> Block.box(0, 0, 0, 15, 15, 16);
            case WEST -> Block.box(1, 0, 0, 16, 15, 16);
            default -> Block.box(0, 0, 1, 16, 15, 16);
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                                  CollisionContext context) {
        return shape(state.getValue(FACING));
    }

    @Override
    protected String helpKey() {
        return HELP_KEY;
    }
}
