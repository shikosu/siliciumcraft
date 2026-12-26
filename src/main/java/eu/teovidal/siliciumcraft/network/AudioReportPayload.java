package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.progression.AudioCodecs;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → client : verdict du banc audio, ou mesures d'une fiche qu'on relit.
 *
 * @param designName nom du plan testé
 * @param report     verdict du banc
 */
public record AudioReportPayload(String designName, AudioReport report) implements CustomPacketPayload {

    public static final Type<AudioReportPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "audio_report"));

    public static final StreamCodec<ByteBuf, AudioReportPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AudioReportPayload::designName,
            AudioCodecs.REPORT_STREAM, AudioReportPayload::report,
            AudioReportPayload::new);

    /** Les valeurs d'un refus sont coupées à ce que le paquet accepte : une longue liste de repères, par exemple. */
    public AudioReportPayload {
        if (report instanceof AudioReport.Rejected refusal) {
            report = new AudioReport.Rejected(refusal.reason(), refusal.values().stream()
                    .limit(AudioCodecs.MAX_VALUES)
                    .map(value -> value.length() <= AudioCodecs.MAX_VALUE_LENGTH ? value
                            : value.substring(0, AudioCodecs.MAX_VALUE_LENGTH - 1) + "…")
                    .toList());
        }
    }

    @Override
    public Type<AudioReportPayload> type() {
        return TYPE;
    }
}
