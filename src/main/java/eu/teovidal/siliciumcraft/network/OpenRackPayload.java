package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → client : ouvrir la façade du rack posé à cet endroit. */
public record OpenRackPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<OpenRackPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_rack"));

    public static final StreamCodec<ByteBuf, OpenRackPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(OpenRackPayload::new, OpenRackPayload::pos);

    @Override
    public Type<OpenRackPayload> type() {
        return TYPE;
    }
}
