package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import eu.teovidal.siliciumcraft.block.GridMachineBlock;
import eu.teovidal.siliciumcraft.block.SignalConnectable;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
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

/** Moteur de convoyeur : son arbre, à l'avant, entraîne la ligne qu'il touche. Prise à l'arrière. */
public class ConveyorMotorBlock extends GridMachineBlock implements SignalConnectable, IndustrialPart {

    public static final MapCodec<ConveyorMotorBlock> CODEC = simpleCodec(ConveyorMotorBlock::new);

    /** Allumé : il tourne. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public ConveyorMotorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected MapCodec<ConveyorMotorBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    /** Posé en visant le côté d'un convoyeur, il tourne son arbre vers lui. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        BlockPos against = context.getClickedPos().relative(clicked.getOpposite());
        boolean onBelt = clicked.getAxis().isHorizontal()
                && context.getLevel().getBlockState(against).getBlock() instanceof ConveyorBlock;
        return onBelt ? defaultBlockState().setValue(FACING, clicked.getOpposite())
                : defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean connectsToSignals(BlockState state, Direction side) {
        return side == Direction.UP;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ConveyorMotorBlockEntity motor) {
            player.displayClientMessage(motor.describe(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConveyorMotorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.CONVEYOR_MOTOR.get(),
                (tickLevel, pos, tickState, motor) -> motor.serverTick());
    }
}
