package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.BlobRef;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Client vers serveur : un morceau d'un fichier à écrire sur la bande tenue dans {@code hand}.
 *
 * @param source {@code true} : texte source, que le serveur assemble lui-même ; sinon programme compilé
 * @param total  taille du fichier entier
 * @param offset place de ce morceau
 */
public record UploadChunkPayload(BlockPos pos, InteractionHand hand, String name, boolean source, int total,
                                 int offset, byte[] data) implements CustomPacketPayload {

    public static final Type<UploadChunkPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "upload_chunk"));

    public static final StreamCodec<ByteBuf, UploadChunkPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, chunk) -> {
                BlockPos.STREAM_CODEC.encode(buffer, chunk.pos);
                buffer.writeBoolean(chunk.hand == InteractionHand.OFF_HAND);
                ByteBufCodecs.stringUtf8(BlobRef.MAX_NAME_LENGTH).encode(buffer, chunk.name);
                buffer.writeBoolean(chunk.source);
                ByteBufCodecs.VAR_INT.encode(buffer, chunk.total);
                ByteBufCodecs.VAR_INT.encode(buffer, chunk.offset);
                ByteBufCodecs.byteArray(ChunkAssembler.CHUNK_BYTES).encode(buffer, chunk.data);
            },
            buffer -> new UploadChunkPayload(BlockPos.STREAM_CODEC.decode(buffer),
                    buffer.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    ByteBufCodecs.stringUtf8(BlobRef.MAX_NAME_LENGTH).decode(buffer), buffer.readBoolean(),
                    ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                    ByteBufCodecs.byteArray(ChunkAssembler.CHUNK_BYTES).decode(buffer)));

    @Override
    public Type<UploadChunkPayload> type() {
        return TYPE;
    }
}
