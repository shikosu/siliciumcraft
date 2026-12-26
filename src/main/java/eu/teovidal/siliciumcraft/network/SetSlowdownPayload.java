package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → serveur : régler le ralenti d'une carte. La réponse est un {@link BoardStatusPayload}.
 *
 * @param factor une seconde simulée doit durer ce nombre de secondes ; le serveur le borne
 */
public record SetSlowdownPayload(BlockPos pos, long factor) implements CustomPacketPayload {

    public static final Type<SetSlowdownPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "set_slowdown"));

    public static final StreamCodec<ByteBuf, SetSlowdownPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetSlowdownPayload::pos,
            ByteBufCodecs.VAR_LONG, SetSlowdownPayload::factor,
            SetSlowdownPayload::new);

    @Override
    public Type<SetSlowdownPayload> type() {
        return TYPE;
    }
}
