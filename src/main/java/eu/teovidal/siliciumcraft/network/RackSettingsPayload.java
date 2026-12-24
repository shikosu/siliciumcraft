package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.RackCodecs;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSync;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → joueurs : les réglages qui font foi, peu après des gestes (voir {@link RackSync}). Les modules, bien plus
 * lourds, n'y sont pas : ils partent avec les données du bloc quand ils changent.
 *
 * @param heard numéro du dernier geste reçu de ce joueur
 */
public record RackSettingsPayload(BlockPos pos, RackSettings settings, int heard) implements CustomPacketPayload {

    public static final Type<RackSettingsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "rack_settings"));

    public static final StreamCodec<ByteBuf, RackSettingsPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RackSettingsPayload::pos,
            RackCodecs.SETTINGS_STREAM, RackSettingsPayload::settings,
            ByteBufCodecs.VAR_INT, RackSettingsPayload::heard,
            RackSettingsPayload::new);

    @Override
    public Type<RackSettingsPayload> type() {
        return TYPE;
    }
}
