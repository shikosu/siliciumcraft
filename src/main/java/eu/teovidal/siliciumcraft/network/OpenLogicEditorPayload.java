package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Serveur → client : ouvrir l'éditeur logique.
 *
 * @param pos  l'établi utilisé
 * @param hand la main qui tient le plan à éditer
 */
public record OpenLogicEditorPayload(BlockPos pos, InteractionHand hand) implements CustomPacketPayload {

    public static final Type<OpenLogicEditorPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_logic_editor"));

    public static final StreamCodec<ByteBuf, OpenLogicEditorPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenLogicEditorPayload::pos,
            OpenEditorPayload.HAND_CODEC, OpenLogicEditorPayload::hand,
            OpenLogicEditorPayload::new);

    @Override
    public Type<OpenLogicEditorPayload> type() {
        return TYPE;
    }
}
