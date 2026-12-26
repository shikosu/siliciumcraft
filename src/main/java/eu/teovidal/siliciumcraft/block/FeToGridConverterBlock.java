package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Convertisseur FE → réseau : l'énergie des autres mods entre par l'arrière, la tension
 * sort par l'avant. Un clic droit change la consigne de tension.
 */
public class FeToGridConverterBlock extends GridMachineBlock {

    public static final MapCodec<FeToGridConverterBlock> CODEC = simpleCodec(FeToGridConverterBlock::new);

    /** Clé de traduction du message affiché quand la consigne change. */
    public static final String SETPOINT_KEY = "message.siliciumcraft.setpoint";

    public FeToGridConverterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<FeToGridConverterBlock> codec() {
        return CODEC;
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FeToGridConverterBlockEntity converter) {
            int setpointV = converter.selectNextSetpoint();
            player.displayClientMessage(Component.translatable(SETPOINT_KEY, setpointV), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FeToGridConverterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.FE_TO_GRID_CONVERTER.get(),
                (tickLevel, pos, tickState, converter) -> converter.serverTick());
    }
}
