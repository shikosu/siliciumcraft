package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Banc de certification ({@code docs/09-CPU-RV32I.md}) : il essaie le processeur dessiné par le joueur, et
 * l'autorise dans le châssis. La prise 24 V est à l'arrière.
 */
public class CertificationBenchBlock extends GridMachineBlock {

    public static final MapCodec<CertificationBenchBlock> CODEC = simpleCodec(CertificationBenchBlock::new);
    /** Allumé : essai en cours, ou puce certifiée. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Plateau, pieds, coffret, oscilloscope, carte et voyant, en pixels : voir le modèle dans {@code art/}. */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(Block.box(0, 9, 0, 16, 11, 16),
            Block.box(1, 0, 1, 3, 9, 3), Block.box(13, 0, 1, 15, 9, 3), Block.box(1, 0, 13, 3, 9, 15),
            Block.box(13, 0, 13, 15, 9, 15), Block.box(3, 3, 13, 13, 13.5, 16),
            Block.box(6.5, 11, 8.5, 15.5, 16, 14), Block.box(1.5, 11, 2, 7.5, 13, 8),
            Block.box(1.5, 11, 11, 4.5, 16, 14)));

    public CertificationBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected MapCodec<CertificationBenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof CertificationBenchBlockEntity bench) {
            serverPlayer.openMenu(bench);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CertificationBenchBlockEntity bench
                ? bench.comparatorSignal() : 0;
    }

    /** La puce tombe quand on casse le banc. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                            boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof CertificationBenchBlockEntity bench) {
            bench.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CertificationBenchBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.CERTIFICATION_BENCH.get(),
                (tickLevel, pos, tickState, bench) -> bench.serverTick());
    }
}
