package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import eu.teovidal.siliciumcraft.block.GridMachineBlock;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import javax.annotation.Nullable;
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

/** Poste de supervision : prise de courant au dos, câble réseau par le dessous ou les côtés. */
public class SupervisionStationBlock extends GridMachineBlock implements NetworkConnectable {

    public static final MapCodec<SupervisionStationBlock> CODEC = simpleCodec(SupervisionStationBlock::new);

    /** Allumé : le poste est sous tension. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Socle et plan de travail, puis écrans au fond ; façade au nord. */
    private static final VoxelShape NORTH =
            Shapes.or(Block.box(0, 0, 1, 16, 11, 16), Block.box(0, 8, 9, 16, 16, 13));
    private static final VoxelShape SOUTH =
            Shapes.or(Block.box(0, 0, 0, 16, 11, 15), Block.box(0, 8, 3, 16, 16, 7));
    private static final VoxelShape WEST =
            Shapes.or(Block.box(1, 0, 0, 16, 11, 16), Block.box(9, 8, 0, 13, 16, 16));
    private static final VoxelShape EAST =
            Shapes.or(Block.box(0, 0, 0, 15, 11, 16), Block.box(3, 8, 0, 7, 16, 16));

    public SupervisionStationBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected MapCodec<SupervisionStationBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean connectsToNetwork(BlockState state, Direction side) {
        return side == Direction.DOWN
                || side.getAxis().isHorizontal() && side.getAxis() != state.getValue(FACING).getAxis();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof SupervisionStationBlockEntity station) {
            serverPlayer.openMenu(station, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof SupervisionStationBlockEntity station) {
            station.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SupervisionStationBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.SUPERVISION_STATION.get(),
                (tickLevel, pos, tickState, station) -> station.serverTick());
    }
}
