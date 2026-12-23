package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/** Client vers serveur : envoyez-moi le texte de la bande tenue dans cette main. */
public record RequestSourcePayload(BlockPos pos, InteractionHand hand) implements CustomPacketPayload {

    public static final Type<RequestSourcePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "request_source"));

    public static final StreamCodec<ByteBuf, RequestSourcePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RequestSourcePayload::pos,
            ByteBufCodecs.BOOL.map(off -> off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    hand -> hand == InteractionHand.OFF_HAND), RequestSourcePayload::hand,
            RequestSourcePayload::new);

    @Override
    public Type<RequestSourcePayload> type() {
        return TYPE;
    }
}
