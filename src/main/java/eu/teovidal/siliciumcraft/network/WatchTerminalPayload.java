package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client vers serveur : commencer ({@code open}) ou cesser de regarder un terminal. */
public record WatchTerminalPayload(BlockPos pos, boolean open) implements CustomPacketPayload {

    public static final Type<WatchTerminalPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "watch_terminal"));

    public static final StreamCodec<ByteBuf, WatchTerminalPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, WatchTerminalPayload::pos,
            ByteBufCodecs.BOOL, WatchTerminalPayload::open,
            WatchTerminalPayload::new);

    @Override
    public Type<WatchTerminalPayload> type() {
        return TYPE;
    }
}
