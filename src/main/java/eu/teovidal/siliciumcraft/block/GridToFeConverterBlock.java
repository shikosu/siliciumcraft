package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Convertisseur réseau → FE : le courant du réseau entre par l'arrière, l'énergie FE sort
 * par l'avant vers le bloc d'un autre mod.
 */
public class GridToFeConverterBlock extends GridMachineBlock {

    public static final MapCodec<GridToFeConverterBlock> CODEC = simpleCodec(GridToFeConverterBlock::new);

    public GridToFeConverterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<GridToFeConverterBlock> codec() {
        return CODEC;
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GridToFeConverterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.GRID_TO_FE_CONVERTER.get(),
                (tickLevel, pos, tickState, converter) -> converter.serverTick((ServerLevel) tickLevel));
    }
}
