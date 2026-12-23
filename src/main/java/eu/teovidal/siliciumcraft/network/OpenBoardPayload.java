package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → client : ouvrir l'écran de la carte posée à cet endroit. */
public record OpenBoardPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<OpenBoardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_board"));

    public static final StreamCodec<ByteBuf, OpenBoardPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(OpenBoardPayload::new, OpenBoardPayload::pos);

    @Override
    public Type<OpenBoardPayload> type() {
        return TYPE;
    }
}
