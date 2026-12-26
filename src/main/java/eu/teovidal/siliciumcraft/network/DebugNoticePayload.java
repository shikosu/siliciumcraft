package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur vers client : pourquoi le débogueur n'a pas fait ce qu'on lui demandait. */
public record DebugNoticePayload(BlockPos pos, Notice notice) implements CustomPacketPayload {

    public enum Notice { UNKNOWN_TARGET, TOO_MANY_BREAKPOINTS }

    public static final Type<DebugNoticePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "debug_notice"));

    public static final StreamCodec<ByteBuf, DebugNoticePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DebugNoticePayload::pos,
            ByteBufCodecs.VAR_INT.map(i -> Notice.values()[i], Notice::ordinal), DebugNoticePayload::notice,
            DebugNoticePayload::new);

    @Override
    public Type<DebugNoticePayload> type() {
        return TYPE;
    }
}
