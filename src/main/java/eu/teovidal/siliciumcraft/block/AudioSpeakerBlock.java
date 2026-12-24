package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Haut-parleur : il ne consomme rien ; un câble audio le relie à un rack. */
public class AudioSpeakerBlock extends AudioPeripheralBlock {

    public static final MapCodec<AudioSpeakerBlock> CODEC = simpleCodec(AudioSpeakerBlock::new);

    public AudioSpeakerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<AudioSpeakerBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AudioSpeakerBlockEntity(pos, state);
    }
}
