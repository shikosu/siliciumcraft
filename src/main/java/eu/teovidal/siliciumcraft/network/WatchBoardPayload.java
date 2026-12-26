package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → serveur : demander l'état d'une carte, à l'ouverture de son écran puis régulièrement. La
 * réponse est un {@link BoardStatusPayload}.
 */
public record WatchBoardPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<WatchBoardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "watch_board"));

    public static final StreamCodec<ByteBuf, WatchBoardPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(WatchBoardPayload::new, WatchBoardPayload::pos);

    @Override
    public Type<WatchBoardPayload> type() {
        return TYPE;
    }
}
