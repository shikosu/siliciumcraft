package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur vers client : octets reçus par le terminal depuis le dernier envoi. */
public record TerminalOutputPayload(BlockPos pos, byte[] data) implements CustomPacketPayload {

    /** Au-delà, l'écran entier est plus court à envoyer. */
    public static final int MAX_BYTES = 4096;

    public static final Type<TerminalOutputPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "terminal_output"));

    public static final StreamCodec<ByteBuf, TerminalOutputPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TerminalOutputPayload::pos,
            ByteBufCodecs.byteArray(MAX_BYTES), TerminalOutputPayload::data,
            TerminalOutputPayload::new);

    @Override
    public Type<TerminalOutputPayload> type() {
        return TYPE;
    }
}
