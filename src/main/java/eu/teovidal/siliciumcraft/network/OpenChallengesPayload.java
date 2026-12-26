package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.challenge.ChallengeCodecs;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → client : ouvrir l'écran du banc de défis posé à cet endroit, avec le carnet du joueur. */
public record OpenChallengesPayload(BlockPos pos, PlayerChallenges progress) implements CustomPacketPayload {

    public static final Type<OpenChallengesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_challenges"));

    public static final StreamCodec<ByteBuf, OpenChallengesPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenChallengesPayload::pos,
            ChallengeCodecs.PLAYER_STREAM, OpenChallengesPayload::progress,
            OpenChallengesPayload::new);

    @Override
    public Type<OpenChallengesPayload> type() {
        return TYPE;
    }
}
