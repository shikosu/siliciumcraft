package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → serveur : présenter un plan à un défi. Le plan n'est pas dans le paquet : le serveur le lit dans
 * l'inventaire du joueur.
 *
 * @param pos       banc de défis utilisé
 * @param challenge identifiant du défi
 * @param slot      emplacement du plan dans l'inventaire du joueur
 */
public record SubmitChallengePayload(BlockPos pos, String challenge, int slot) implements CustomPacketPayload {

    static final int MAX_ID_LENGTH = 32;

    public static final Type<SubmitChallengePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "submit_challenge"));

    public static final StreamCodec<ByteBuf, SubmitChallengePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SubmitChallengePayload::pos,
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH), SubmitChallengePayload::challenge,
            ByteBufCodecs.VAR_INT, SubmitChallengePayload::slot,
            SubmitChallengePayload::new);

    @Override
    public Type<SubmitChallengePayload> type() {
        return TYPE;
    }
}
