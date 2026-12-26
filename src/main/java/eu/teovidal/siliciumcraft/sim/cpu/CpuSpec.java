package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.Objects;

/**
 * Performances d'un processeur, telles que l'émulateur les reproduit. Celles d'un processeur certifié sont
 * mesurées sur son propre schéma.
 *
 * @param name            nom affiché
 * @param timing          chemins critiques
 * @param cycles          cycles par famille d'instructions
 * @param energyPerCycleJ énergie de commutation d'un cycle, en joules
 * @param staticPowerW    consommation horloge arrêtée, en watts
 */
public record CpuSpec(String name, CpuTiming timing, CycleCosts cycles, double energyPerCycleJ,
                      double staticPowerW) {

    public CpuSpec {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(timing, "timing");
        Objects.requireNonNull(cycles, "cycles");
        if (!(energyPerCycleJ >= 0 && energyPerCycleJ < 1 && staticPowerW >= 0 && staticPowerW < 1.0e3)) {
            throw new IllegalArgumentException("Consommation impossible");
        }
    }
}
