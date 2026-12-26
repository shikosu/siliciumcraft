package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.RackCodecs;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Joueur → serveur : la touche jouée sur ce bloc clavier a changé. Ignoré si ce joueur n'est pas assis à ce clavier.
 *
 * @param pos    place du clavier
 * @param dateMs date par l'horloge de ce joueur, en millisecondes
 */
public record KeyboardKeyPayload(BlockPos pos, int dateMs, RackSignals.Key key) implements CustomPacketPayload {

    public static final Type<KeyboardKeyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "keyboard_key"));

    public static final StreamCodec<ByteBuf, KeyboardKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, KeyboardKeyPayload::pos,
                    ByteBufCodecs.INT, KeyboardKeyPayload::dateMs,
                    RackCodecs.KEY, KeyboardKeyPayload::key,
                    KeyboardKeyPayload::new);

    @Override
    public Type<KeyboardKeyPayload> type() {
        return TYPE;
    }
}
