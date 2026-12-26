package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client → serveur : demander le classement d'un défi, depuis le banc posé à cet endroit. */
public record RequestLeaderboardPayload(BlockPos pos, String challenge) implements CustomPacketPayload {

    public static final Type<RequestLeaderboardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "request_leaderboard"));

    public static final StreamCodec<ByteBuf, RequestLeaderboardPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RequestLeaderboardPayload::pos,
            ByteBufCodecs.stringUtf8(SubmitChallengePayload.MAX_ID_LENGTH), RequestLeaderboardPayload::challenge,
            RequestLeaderboardPayload::new);

    @Override
    public Type<RequestLeaderboardPayload> type() {
        return TYPE;
    }
}
