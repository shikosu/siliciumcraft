package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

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

/**
 * Châssis d'ordinateur ({@code docs/08-MONDE.md}) : un bloc à broches dont le circuit vient des cartes qu'on
 * y glisse. L'alimentation arrive par l'arrière, chaque autre face est un port de 32 broches.
 */
public class ChassisBlock extends BoardHostBlock {

    public static final MapCodec<ChassisBlock> CODEC = simpleCodec(ChassisBlock::new);

    /** Rack et ses trois plaques de connecteurs, en pixels. */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(Block.box(1, 0, 1, 15, 15, 16),
            Block.box(0, 3, 3, 1, 13, 13), Block.box(15, 3, 3, 16, 13, 13), Block.box(3, 15, 3, 13, 16, 13)));

    public ChassisBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<ChassisBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChassisBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ChassisBlockEntity chassis) {
            serverPlayer.openMenu(chassis);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Les cartes tombent quand on casse le châssis. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                            boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ChassisBlockEntity chassis) {
            chassis.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
