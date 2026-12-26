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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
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
 * Terminal série : on l'accole à un ordinateur par n'importe quelle face sauf l'avant, où est l'écran.
 * Il s'éclaire quand l'ordinateur fonctionne.
 */
public class TerminalBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<TerminalBlock> CODEC = simpleCodec(TerminalBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final int LIGHT = 5;
    /** Clavier, pied, écran et son dos, comme dans le modèle (façade au nord). */
    private static final FacingShapes SHAPES = new FacingShapes(Shapes.or(Block.box(1, 0, 0.5, 15, 2, 5.5),
            Block.box(3, 0, 7.5, 13, 3, 14), Block.box(1, 3, 6, 15, 15, 14), Block.box(3, 5, 14, 13, 13, 16)));

    public TerminalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    public static int lightLevel(BlockState state) {
        return state.getValue(LIT) ? LIGHT : 0;
    }

    @Override
    protected MapCodec<TerminalBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Aussi avec un item en main (une bande, par exemple) : seul l'accroupissement le laisse agir. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator()
                && level.getBlockEntity(pos) instanceof TerminalBlockEntity terminal) {
            terminal.subscribe(serverPlayer, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TerminalBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked") // le type est vérifié juste avant
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlockEntities.TERMINAL.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<TerminalBlockEntity>) TerminalBlockEntity::serverTick
                : null;
    }
}
