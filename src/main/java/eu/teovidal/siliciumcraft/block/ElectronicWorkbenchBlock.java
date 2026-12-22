package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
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

    /** Table, et rebord à l'arrière. Dimensions en pixels, 16 par bloc. */
    private static VoxelShape shape(Direction front) {
        VoxelShape rim = switch (front) {
            case SOUTH -> Block.box(0, 11, 0, 16, 14, 1);
            case EAST -> Block.box(0, 11, 0, 1, 14, 16);
            case WEST -> Block.box(15, 11, 0, 16, 14, 16);
            default -> Block.box(0, 11, 15, 16, 14, 16);
        };
        return Shapes.or(Block.box(0, 0, 0, 16, 11, 16), rim);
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
