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
 * Serveur → joueurs qui voient le rack, sauf celui qui joue : une touche de son clavier a changé.
 *
 * @param dateMs date donnée par le client de celui qui joue ; elle ne sert qu'au rythme
 */
public record RackKeyPayload(BlockPos pos, int dateMs, RackSignals.Key key) implements CustomPacketPayload {

    public static final Type<RackKeyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "rack_key"));

    public static final StreamCodec<ByteBuf, RackKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RackKeyPayload::pos,
                    ByteBufCodecs.INT, RackKeyPayload::dateMs,
                    RackCodecs.KEY, RackKeyPayload::key,
                    RackKeyPayload::new);

    @Override
    public Type<RackKeyPayload> type() {
        return TYPE;
    }
}
