package eu.teovidal.siliciumcraft.sim.computer;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;

/**
 * Registre des processeurs certifiés ({@code docs/09-CPU-RV32I.md}) : une puce logique du joueur ne peut
 * servir de processeur que si le banc de certification l'a validée.
 */
@FunctionalInterface
public interface CertificateLookup {

    /** Aucune puce certifiée : en attendant le banc de certification. */
    CertificateLookup NONE = chip -> Optional.empty();

    /** @return les performances mesurées de cette puce ; vide si elle n'est pas certifiée */
    Optional<CpuSpec> find(ChipKey chip);
}
