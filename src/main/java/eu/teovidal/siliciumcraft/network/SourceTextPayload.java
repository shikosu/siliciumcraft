package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Serveur vers client : texte source de la bande (vide si elle n'en a pas), pour ouvrir l'éditeur.
 *
 * @param missing la bande désigne un texte que le serveur n'a plus
 */
public record SourceTextPayload(BlockPos pos, InteractionHand hand, String name, byte[] utf8,
                                boolean missing)
        implements CustomPacketPayload {

    public static final Type<SourceTextPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "source_text"));

    public static final StreamCodec<ByteBuf, SourceTextPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SourceTextPayload::pos,
            ByteBufCodecs.BOOL.map(off -> off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    hand -> hand == InteractionHand.OFF_HAND), SourceTextPayload::hand,
            ByteBufCodecs.stringUtf8(BlobRef.MAX_NAME_LENGTH), SourceTextPayload::name,
            ByteBufCodecs.byteArray(Assembler.MAX_SOURCE_BYTES), SourceTextPayload::utf8,
            ByteBufCodecs.BOOL, SourceTextPayload::missing,
            SourceTextPayload::new);

    @Override
    public Type<SourceTextPayload> type() {
        return TYPE;
    }
}
