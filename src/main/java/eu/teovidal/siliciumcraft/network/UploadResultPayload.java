package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur vers client : sort d'un envoi.
 *
 * @param bytes  taille du programme écrit sur la bande
 * @param errors nombre d'erreurs d'assemblage
 * @param reason pour {@link Status#INVALID}, raison du refus d'un programme compilé (en minuscules, clé
 *               {@code program_file.}), ou vide
 */
public record UploadResultPayload(BlockPos pos, Status status, int bytes, int errors, String reason)
        implements CustomPacketPayload {

    public enum Status {
        /** Programme écrit sur la bande. */
        OK,
        /** Source enregistrée, mais avec des erreurs : la bande n'a plus de programme. */
        SOURCE_ERRORS,
        /** Source enregistrée, mais son programme est vide ou dépasse la plus grande ROM. */
        NO_PROGRAM,
        /** Fichier illisible, vide ou trop gros. */
        INVALID,
        NO_TAPE,
        /** Quota du monde atteint, ou disque refusé. */
        STORE_FULL,
        /** Un envoi ou un assemblage est déjà en cours. */
        BUSY,
        /** Demande refusée : morceaux incohérents ou envois trop rapprochés. */
        REFUSED
    }

    private static final int MAX_REASON = 32;

    public static final Type<UploadResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "upload_result"));

    public static final StreamCodec<ByteBuf, UploadResultPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, UploadResultPayload::pos,
            ByteBufCodecs.VAR_INT.map(i -> Status.values()[i], Status::ordinal), UploadResultPayload::status,
            ByteBufCodecs.VAR_INT, UploadResultPayload::bytes,
            ByteBufCodecs.VAR_INT, UploadResultPayload::errors,
            ByteBufCodecs.stringUtf8(MAX_REASON), UploadResultPayload::reason,
            UploadResultPayload::new);

    public static UploadResultPayload of(BlockPos pos, Status status) {
        return new UploadResultPayload(pos, status, 0, 0, "");
    }

    @Override
    public Type<UploadResultPayload> type() {
        return TYPE;
    }
}
