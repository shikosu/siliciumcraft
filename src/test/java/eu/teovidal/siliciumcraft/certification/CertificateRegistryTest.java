package eu.teovidal.siliciumcraft.certification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTiming;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.cpu.cert.Field;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

class CertificateRegistryTest {

    private static final ChipKey CHIP = new ChipKey("abc", Lithography.T2);

    private static CpuCertificate certificate(ChipKey chip, int suite) {
        CpuSpec spec = new CpuSpec("Mon CPU", new CpuTiming(9_000, -1, 12_000, 20_000), CycleCosts.uniform(3),
                1.5e-9, 0.02);
        return new CpuCertificate(chip, spec, suite);
    }

    private static CompoundTag save(CertificateRegistry registry) {
        return registry.save(new CompoundTag(), RegistryAccess.EMPTY);
    }

    private static CertificateRegistry load(CompoundTag tag) {
        return CertificateRegistry.load(tag, RegistryAccess.EMPTY);
    }

    @Test
    @DisplayName("Aller-retour sur le disque ; la révision ne compte que les nouveautés")
    void roundTrips() {
        CertificateRegistry registry = new CertificateRegistry();
        CpuCertificate certificate = certificate(CHIP, CertificationRun.SUITE_VERSION);
        registry.add(certificate);
        registry.add(certificate);
        assertEquals(1, registry.revision());
        assertTrue(registry.isDirty());

        CertificateRegistry read = load(save(registry));
        assertEquals(certificate, read.certificate(CHIP).orElseThrow());
        assertEquals(certificate.spec(), read.find(CHIP).orElseThrow());
        assertTrue(read.find(new ChipKey("abc", Lithography.T1)).isEmpty());
    }

    @Test
    @DisplayName("Entrée abîmée : ignorée, les autres sont lues ; fichier sans liste : registre vide")
    void skipsDamagedEntries() {
        CertificateRegistry registry = new CertificateRegistry();
        registry.add(certificate(CHIP, CertificationRun.SUITE_VERSION));
        registry.add(certificate(new ChipKey("def", Lithography.T1), CertificationRun.SUITE_VERSION));
        CompoundTag tag = save(registry);
        ListTag list = tag.getList("certificates", Tag.TAG_COMPOUND);
        list.getCompound(0).getCompound("spec").putDouble("static_power_w", -1.0); // consommation impossible

        CertificateRegistry read = load(tag);
        assertTrue(read.find(CHIP).isEmpty());
        assertTrue(read.find(new ChipKey("def", Lithography.T1)).isPresent());

        CompoundTag garbage = new CompoundTag();
        garbage.putString("certificates", "n'importe quoi");
        assertTrue(load(garbage).find(CHIP).isEmpty());
    }

    @Test
    @DisplayName("Un certificat d'une ancienne version de la suite ne compte pas")
    void ignoresOldSuite() {
        CertificateRegistry registry = new CertificateRegistry();
        registry.add(certificate(CHIP, CertificationRun.SUITE_VERSION - 1));
        assertTrue(registry.find(CHIP).isEmpty());
        assertTrue(load(save(registry)).certificate(CHIP).isEmpty());
    }

    @Test
    @DisplayName("Les quatre verdicts font l'aller-retour")
    void reportsRoundTrip() {
        Codec<CertificationReport> codec = CertificationCodecs.REPORT;
        for (CertificationReport report : List.of(
                new CertificationReport.Certified(certificate(CHIP, 1)),
                new CertificationReport.Refused(new ErcIssue(ErcIssue.Code.CPU_PORTS, new GridPoint(2, -3),
                        "clk, +x")),
                new CertificationReport.Failed("add", 7, 0x1C, 0x00A50533, Field.VALUE, -1, 5),
                new CertificationReport.Crashed())) {
            Tag written = codec.encodeStart(NbtOps.INSTANCE, report).getOrThrow();
            assertEquals(report, codec.parse(NbtOps.INSTANCE, written).getOrThrow());
        }
    }
}
