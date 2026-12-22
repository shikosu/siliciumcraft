package eu.teovidal.siliciumcraft.network;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.progression.InventionCodecs;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → client : résultat d'un passage au banc de test.
 *
 * @param designName nom du plan testé
 * @param issues     défauts du schéma qui ont empêché l'essai
 * @param report     verdict du banc ; absent si l'essai n'a pas eu lieu
 */
public record BenchReportPayload(String designName, List<ErcIssue> issues, Optional<InventionReport> report)
        implements CustomPacketPayload {

    public static final Type<BenchReportPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "bench_report"));

    public static final StreamCodec<ByteBuf, BenchReportPayload> STREAM_CODEC = StreamCodec.composite(
            // Pas de borne serrée : un nom trop long est justement un des défauts à signaler.
            ByteBufCodecs.STRING_UTF8, BenchReportPayload::designName,
            SchematicCodecs.ISSUES_STREAM, BenchReportPayload::issues,
            ByteBufCodecs.optional(InventionCodecs.REPORT_STREAM), BenchReportPayload::report,
            BenchReportPayload::new);

    public BenchReportPayload {
        issues = SchematicCodecs.truncated(issues);
    }

    @Override
    public Type<BenchReportPayload> type() {
        return TYPE;
    }
}
