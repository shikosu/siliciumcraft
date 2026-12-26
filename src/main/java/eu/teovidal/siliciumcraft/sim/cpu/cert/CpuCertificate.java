package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.Objects;

import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;

/**
 * Processeur reconnu compatible RV32I : l'émulateur peut le remplacer.
 *
 * @param chip         puce certifiée ; si le plan ou la gravure change, le certificat ne vaut plus
 * @param spec         performances mesurées
 * @param suiteVersion version de la suite de tests passée
 */
public record CpuCertificate(ChipKey chip, CpuSpec spec, int suiteVersion) {

    public CpuCertificate {
        Objects.requireNonNull(chip, "chip");
        Objects.requireNonNull(spec, "spec");
    }
}
