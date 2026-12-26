package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.RackCodecs;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSync;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Un geste sur la façade d'un rack, dans les deux sens : le joueur le demande, puis le serveur l'annonce aux autres
 * joueurs qui voient le rack. Le demandeur, lui, l'a déjà appliqué. Un refus est corrigé peu après par un
 * {@link RackSettingsPayload}.
 *
 * @param number numéro du geste chez ce joueur (voir {@link RackSync}) ; {@link #FROM_SERVER} dans l'autre sens
 */
public record RackEditPayload(BlockPos pos, RackEdit edit, int number) implements CustomPacketPayload {

    public static final int FROM_SERVER = 0;

    public static final Type<RackEditPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "rack_edit"));

    public static final StreamCodec<ByteBuf, RackEditPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RackEditPayload::pos,
            RackCodecs.EDIT, RackEditPayload::edit,
            ByteBufCodecs.VAR_INT, RackEditPayload::number,
            RackEditPayload::new);

    @Override
    public Type<RackEditPayload> type() {
        return TYPE;
    }
}
