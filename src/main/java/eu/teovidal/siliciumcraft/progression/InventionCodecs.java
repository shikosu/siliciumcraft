package eu.teovidal.siliciumcraft.progression;

import java.util.HashMap;
import java.util.Map;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation des verdicts du banc. La famille logique est enregistrée avec ses niveaux : une
 * invention reste décrite telle qu'elle a été mesurée, même si le mod retouche ses familles.
 */
public final class InventionCodecs {

    private static final int MAX_FAMILY_LENGTH = 16;
    private static final int MAX_VALUE_LENGTH = 1024;
    private static final int MAX_VALUES = 8;

    // ---- Disque ---------------------------------------------------------

    private static final Codec<LogicFamily> FAMILY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.sizeLimitedString(MAX_FAMILY_LENGTH).fieldOf("name").forGetter(LogicFamily::name),
            Codec.DOUBLE.fieldOf("supply_v").forGetter(LogicFamily::supplyV),
            Codec.DOUBLE.fieldOf("max_output_low_v").forGetter(LogicFamily::maxOutputLowV),
            Codec.DOUBLE.fieldOf("min_output_high_v").forGetter(LogicFamily::minOutputHighV)
    ).apply(instance, LogicFamily::new));

    public static final Codec<GateSpecs> SPECS = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("propagation_delay_ps").forGetter(GateSpecs::propagationDelayPs),
            Codec.LONG.fieldOf("setup_time_ps").forGetter(GateSpecs::setupTimePs),
            Codec.LONG.fieldOf("clock_to_output_ps").forGetter(GateSpecs::clockToOutputPs),
            Codec.DOUBLE.fieldOf("switching_energy_j").forGetter(GateSpecs::switchingEnergyJ),
            Codec.DOUBLE.fieldOf("static_power_w").forGetter(GateSpecs::staticPowerW),
            Codec.INT.fieldOf("fan_out").forGetter(GateSpecs::fanOut)
    ).apply(instance, GateSpecs::new));

    public static final Codec<InventionReport.Accepted> ACCEPTED = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    CheckedCodecs.enumByName(GateType.class).fieldOf("gate")
                            .forGetter(InventionReport.Accepted::type),
                    Codec.intRange(1, GateUnderTest.MAX_INPUTS).fieldOf("inputs")
                            .forGetter(InventionReport.Accepted::inputCount),
                    FAMILY.fieldOf("family").forGetter(InventionReport.Accepted::family),
                    SPECS.fieldOf("specs").forGetter(InventionReport.Accepted::specs),
                    Codec.DOUBLE.fieldOf("noise_margin_high_v")
                            .forGetter(InventionReport.Accepted::noiseMarginHighV),
                    Codec.DOUBLE.fieldOf("noise_margin_low_v")
                            .forGetter(InventionReport.Accepted::noiseMarginLowV)
            ).apply(instance, InventionReport.Accepted::new)));

    public static final Codec<Bom> BOM = CheckedCodecs.guarded(
            Codec.unboundedMap(Codec.sizeLimitedString(SchematicLimits.MAX_ID_LENGTH), Codec.INT)
                    .xmap(Bom::new, Bom::counts));

    // ---- Réseau ---------------------------------------------------------

    public static final StreamCodec<ByteBuf, Bom> BOM_STREAM = CheckedCodecs.guarded(ByteBufCodecs
            .<ByteBuf, String, Integer, Map<String, Integer>>map(HashMap::new,
                    ByteBufCodecs.stringUtf8(SchematicLimits.MAX_ID_LENGTH), ByteBufCodecs.VAR_INT, Bom.MAX_KINDS)
            .map(Bom::new, Bom::counts));

    private static final StreamCodec<ByteBuf, LogicFamily> FAMILY_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(MAX_FAMILY_LENGTH), LogicFamily::name,
                    ByteBufCodecs.DOUBLE, LogicFamily::supplyV,
                    ByteBufCodecs.DOUBLE, LogicFamily::maxOutputLowV,
                    ByteBufCodecs.DOUBLE, LogicFamily::minOutputHighV,
                    LogicFamily::new));

    public static final StreamCodec<ByteBuf, GateSpecs> SPECS_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, GateSpecs::propagationDelayPs,
                    ByteBufCodecs.VAR_LONG, GateSpecs::setupTimePs,
                    ByteBufCodecs.VAR_LONG, GateSpecs::clockToOutputPs,
                    ByteBufCodecs.DOUBLE, GateSpecs::switchingEnergyJ,
                    ByteBufCodecs.DOUBLE, GateSpecs::staticPowerW,
                    ByteBufCodecs.VAR_INT, GateSpecs::fanOut,
                    GateSpecs::new));

    public static final StreamCodec<ByteBuf, InventionReport.Accepted> ACCEPTED_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(GateType.class), InventionReport.Accepted::type,
            ByteBufCodecs.VAR_INT, InventionReport.Accepted::inputCount,
            FAMILY_STREAM, InventionReport.Accepted::family,
            SPECS_STREAM, InventionReport.Accepted::specs,
            ByteBufCodecs.DOUBLE, InventionReport.Accepted::noiseMarginHighV,
            ByteBufCodecs.DOUBLE, InventionReport.Accepted::noiseMarginLowV,
            InventionReport.Accepted::new);

    private static final StreamCodec<ByteBuf, InventionReport.Rejected> REJECTED_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(InventionReport.Reason.class), InventionReport.Rejected::reason,
            ByteBufCodecs.stringUtf8(MAX_VALUE_LENGTH).apply(ByteBufCodecs.list(MAX_VALUES)),
            InventionReport.Rejected::values,
            InventionReport.Rejected::new);

    /** Un booléen (accepté ou refusé), puis le cas correspondant. */
    public static final StreamCodec<ByteBuf, InventionReport> REPORT_STREAM =
            ByteBufCodecs.either(ACCEPTED_STREAM, REJECTED_STREAM).map(
                    either -> either.map(accepted -> accepted, rejected -> rejected),
                    report -> switch (report) {
                        case InventionReport.Accepted accepted -> Either.left(accepted);
                        case InventionReport.Rejected rejected -> Either.right(rejected);
                    });

    private InventionCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
