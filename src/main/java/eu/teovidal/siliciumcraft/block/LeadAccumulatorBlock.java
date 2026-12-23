package eu.teovidal.siliciumcraft.block;

import java.util.List;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.design.AccumulatorCharge;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.grid.LeadAccumulator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Accumulateur au plomb : la prise réseau est à l'arrière. Un clic droit change le couplage (12, 24 ou 48 V).
 * Le modèle électrique est dans {@link LeadAccumulator}.
 */
public class LeadAccumulatorBlock extends GridMachineBlock {

    public static final MapCodec<LeadAccumulatorBlock> CODEC = simpleCodec(LeadAccumulatorBlock::new);

    /** Niveau de la jauge : 0 (vide) à 4 (plein). */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);

    /** Infobulle de l'item ; deux arguments : charge en %, tension du couplage en volts. */
    public static final String TOOLTIP_KEY = "tooltip.siliciumcraft.lead_battery";

    /** Coffret de quatre batteries, en pixels : le même dans les quatre orientations. */
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    public LeadAccumulatorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CHARGE, 0));
    }

    @Override
    protected MapCodec<LeadAccumulatorBlock> codec() {
        return CODEC;
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CHARGE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof LeadAccumulatorBlockEntity battery) {
            player.displayClientMessage(Component.translatable(FeToGridConverterBlock.SETPOINT_KEY,
                    battery.selectNextVoltage()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines,
                                TooltipFlag flag) {
        AccumulatorCharge charge = stack.getOrDefault(ModDataComponents.ACCUMULATOR.get(), AccumulatorCharge.EMPTY);
        lines.add(Component.translatable(TOOLTIP_KEY,
                        (int) Math.floor(100.0 * charge.chargeC() / LeadAccumulator.CAPACITY_C), charge.nominalV())
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LeadAccumulatorBlockEntity battery
                ? battery.comparatorSignal() : 0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LeadAccumulatorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.LEAD_ACCUMULATOR.get(),
                (tickLevel, pos, tickState, battery) -> battery.serverTick());
    }
}
