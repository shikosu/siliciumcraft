package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.challenge.ChallengeCodecs;
import eu.teovidal.siliciumcraft.challenge.LeaderboardView;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → client : classement d'un défi, vu par ce joueur. */
public record LeaderboardPayload(LeaderboardView view) implements CustomPacketPayload {

    public static final Type<LeaderboardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "leaderboard"));

    public static final StreamCodec<ByteBuf, LeaderboardPayload> STREAM_CODEC =
            ChallengeCodecs.VIEW_STREAM.map(LeaderboardPayload::new, LeaderboardPayload::view);

    @Override
    public Type<LeaderboardPayload> type() {
        return TYPE;
    }
}
