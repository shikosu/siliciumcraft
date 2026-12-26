package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.challenge.ChallengeCodecs;
import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → client : ce qu'a donné un essai, et le carnet du joueur à jour. */
public record ChallengeResultPayload(String challenge, ChallengeOutcome outcome, PlayerChallenges progress) implements CustomPacketPayload {

    public static final Type<ChallengeResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "challenge_result"));

    public static final StreamCodec<ByteBuf, ChallengeResultPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ChallengeResultPayload::challenge,
            ChallengeCodecs.OUTCOME_STREAM, ChallengeResultPayload::outcome,
            ChallengeCodecs.PLAYER_STREAM, ChallengeResultPayload::progress,
            ChallengeResultPayload::new);

    @Override
    public Type<ChallengeResultPayload> type() {
        return TYPE;
    }
}
