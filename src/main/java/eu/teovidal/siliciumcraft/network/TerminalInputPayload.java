package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client vers serveur : touches tapées dans un terminal. */
public record TerminalInputPayload(BlockPos pos, byte[] keys) implements CustomPacketPayload {

    public static final int MAX_KEYS = 64;

    public static final Type<TerminalInputPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "terminal_input"));

    public static final StreamCodec<ByteBuf, TerminalInputPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TerminalInputPayload::pos,
            ByteBufCodecs.byteArray(MAX_KEYS), TerminalInputPayload::keys,
            TerminalInputPayload::new);

    @Override
    public Type<TerminalInputPayload> type() {
        return TYPE;
    }
}
