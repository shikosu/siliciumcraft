package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.RackCodecs;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → joueurs qui voient le rack : son bus a changé. Les mots se jouent à l'écart de leurs dates, quel que soit le
 * retard des paquets ({@code docs/15-AUDIO.md} §9).
 *
 * @param dateMs date du serveur, par l'horloge du rack : elle avance de la durée réelle d'un tick
 */
public record RackBusPayload(BlockPos pos, long dateMs, BusWord word) implements CustomPacketPayload {

    public static final Type<RackBusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "rack_bus"));

    public static final StreamCodec<ByteBuf, RackBusPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RackBusPayload::pos,
                    ByteBufCodecs.VAR_LONG, RackBusPayload::dateMs,
                    RackCodecs.BUS_WORD, RackBusPayload::word,
                    RackBusPayload::new);

    @Override
    public Type<RackBusPayload> type() {
        return TYPE;
    }
}
