package eu.teovidal.siliciumcraft.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Mémoire d'un boîtier d'apprentissage.
 *
 * @param arm  bras relié
 * @param pick prise déjà montrée, en attente de la dépose
 */
public record TeachState(GlobalPos arm, Optional<BlockPos> pick) {

    public static final Codec<TeachState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GlobalPos.CODEC.fieldOf("arm").forGetter(TeachState::arm),
            BlockPos.CODEC.optionalFieldOf("pick").forGetter(TeachState::pick)
    ).apply(instance, TeachState::new));

    public static final StreamCodec<ByteBuf, TeachState> STREAM_CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, TeachState::arm,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), TeachState::pick,
            TeachState::new);
}
