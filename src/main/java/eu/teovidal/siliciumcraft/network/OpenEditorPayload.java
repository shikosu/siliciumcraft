package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Serveur → client : ouvrir l'éditeur électronique.
 *
 * <p>Notion NeoForge, <b>payload</b> : un message à nous, identifié par son {@link #type()}, avec
 * le {@code StreamCodec} qui l'écrit et le relit.
 *
 * @param pos  l'établi utilisé
 * @param hand la main qui tient le plan à éditer
 */
public record OpenEditorPayload(BlockPos pos, InteractionHand hand) implements CustomPacketPayload {

    public static final Type<OpenEditorPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_editor"));

    /** Une main tient sur un booléen. */
    static final StreamCodec<ByteBuf, InteractionHand> HAND_CODEC = ByteBufCodecs.BOOL.map(
            main -> main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
            hand -> hand == InteractionHand.MAIN_HAND);

    public static final StreamCodec<ByteBuf, OpenEditorPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenEditorPayload::pos,
            HAND_CODEC, OpenEditorPayload::hand,
            OpenEditorPayload::new);

    @Override
    public Type<OpenEditorPayload> type() {
        return TYPE;
    }
}
