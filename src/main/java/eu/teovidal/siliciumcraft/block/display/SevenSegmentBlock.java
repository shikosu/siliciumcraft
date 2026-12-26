package eu.teovidal.siliciumcraft.block.display;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Afficheur 7 segments : un chiffre, commandé segment par segment ({@code docs/08-MONDE.md}). */
public class SevenSegmentBlock extends DisplayBlock {

    public static final MapCodec<SevenSegmentBlock> CODEC = simpleCodec(SevenSegmentBlock::new);

    public SevenSegmentBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<SevenSegmentBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SevenSegmentBlockEntity(pos, state);
    }
}
