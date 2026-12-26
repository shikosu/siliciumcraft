package eu.teovidal.siliciumcraft.block.display;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Matrice de 8×8 LED avec un verrou par ligne ({@code docs/08-MONDE.md}). */
public class LedMatrixBlock extends DisplayBlock {

    public static final MapCodec<LedMatrixBlock> CODEC = simpleCodec(LedMatrixBlock::new);

    public LedMatrixBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<LedMatrixBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LedMatrixBlockEntity(pos, state);
    }
}
