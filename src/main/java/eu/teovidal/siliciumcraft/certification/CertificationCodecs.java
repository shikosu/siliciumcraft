package eu.teovidal.siliciumcraft.certification;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.CheckedCodecs;
import eu.teovidal.siliciumcraft.design.SiliconCodecs;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTiming;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.cpu.cert.Field;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Écriture des certificats et des verdicts du banc : registre, sauvegarde du bloc et réseau. */
public final class CertificationCodecs {

    /** Forme d'un verdict, écrite dans sa clé « type ». */
    private enum Kind {
        CERTIFIED, REFUSED, FAILED, CRASHED;

        static Kind of(CertificationReport report) {
            return switch (report) {
                case CertificationReport.Certified certified -> CERTIFIED;
                case CertificationReport.Refused refused -> REFUSED;
                case CertificationReport.Failed failed -> FAILED;
                case CertificationReport.Crashed crashed -> CRASHED;
            };
        }
    }

    private static final Codec<CpuTiming> TIMING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("core_ps").forGetter(CpuTiming::corePs),
            Codec.LONG.fieldOf("via_rom_ps").forGetter(CpuTiming::viaRomPs),
            Codec.LONG.fieldOf("via_ram_ps").forGetter(CpuTiming::viaRamPs),
            Codec.LONG.fieldOf("via_both_ps").forGetter(CpuTiming::viaBothPs)
    ).apply(instance, CpuTiming::new));

    private static final Codec<CycleCosts> CYCLES = Codec.INT.listOf(0, InstrClass.values().length)
            .xmap(CycleCosts::new, CycleCosts::q8);

    private static final Codec<CpuSpec> SPEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(CpuSpec::name),
            TIMING.fieldOf("timing").forGetter(CpuSpec::timing),
            CYCLES.fieldOf("cycles_q8").forGetter(CpuSpec::cycles),
            Codec.DOUBLE.fieldOf("energy_per_cycle_j").forGetter(CpuSpec::energyPerCycleJ),
            Codec.DOUBLE.fieldOf("static_power_w").forGetter(CpuSpec::staticPowerW)
    ).apply(instance, CpuSpec::new));

    /** {@code guarded} : des performances impossibles donnent une erreur de codec, pas une exception. */
    public static final Codec<CpuCertificate> CERTIFICATE = CheckedCodecs.guarded(
            RecordCodecBuilder.<CpuCertificate>create(instance -> instance.group(
                    SiliconCodecs.CHIP_KEY.fieldOf("chip").forGetter(CpuCertificate::chip),
                    SPEC.fieldOf("spec").forGetter(CpuCertificate::spec),
                    Codec.INT.fieldOf("suite").forGetter(CpuCertificate::suiteVersion)
            ).apply(instance, CpuCertificate::new)));

    private static final Codec<CertificationReport.Refused> REFUSED =
            RecordCodecBuilder.create(instance -> instance.group(
                    CheckedCodecs.enumByName(ErcIssue.Code.class).fieldOf("code")
                            .forGetter(refused -> refused.issue().code()),
                    Codec.INT.fieldOf("x").forGetter(refused -> refused.issue().at().x()),
                    Codec.INT.fieldOf("y").forGetter(refused -> refused.issue().at().y()),
                    Codec.STRING.fieldOf("detail").forGetter(refused -> refused.issue().detail())
            ).apply(instance, (code, x, y, detail) ->
                    new CertificationReport.Refused(new ErcIssue(code, new GridPoint(x, y), detail))));

    private static final Codec<CertificationReport.Failed> FAILED =
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.STRING.fieldOf("test").forGetter(CertificationReport.Failed::test),
                    Codec.INT.fieldOf("index").forGetter(CertificationReport.Failed::index),
                    Codec.INT.fieldOf("pc").forGetter(CertificationReport.Failed::pc),
                    Codec.INT.fieldOf("word").forGetter(CertificationReport.Failed::word),
                    CheckedCodecs.enumByName(Field.class).fieldOf("field")
                            .forGetter(CertificationReport.Failed::field),
                    Codec.INT.fieldOf("expected").forGetter(CertificationReport.Failed::expected),
                    Codec.INT.fieldOf("actual").forGetter(CertificationReport.Failed::actual)
            ).apply(instance, CertificationReport.Failed::new));

    private static MapCodec<? extends CertificationReport> codecOf(Kind kind) {
        return switch (kind) {
            case CERTIFIED -> CERTIFICATE.fieldOf("certificate").xmap(
                    CertificationReport.Certified::new, CertificationReport.Certified::certificate);
            case REFUSED -> REFUSED.fieldOf("refusal");
            case FAILED -> FAILED.fieldOf("failure");
            case CRASHED -> MapCodec.unit(new CertificationReport.Crashed());
        };
    }

    public static final Codec<CertificationReport> REPORT = CheckedCodecs.enumByName(Kind.class)
            .dispatch("type", Kind::of, CertificationCodecs::codecOf);

    /** Sur le réseau : la même écriture, en NBT. */
    public static final StreamCodec<ByteBuf, CertificationReport> REPORT_STREAM = ByteBufCodecs.fromCodec(REPORT);

    private CertificationCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
