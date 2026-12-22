package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;
import java.util.Optional;

/**
 * Photo de la simulation à un instant, publiée par {@link PreviewSession} et lue par l'écran. Elle
 * n'est plus jamais modifiée après sa publication : les deux fils peuvent la lire sans verrou.
 *
 * @param revision  numéro du schéma simulé, pour reconnaître une photo périmée
 * @param timeS     temps simulé, en secondes
 * @param speed     vitesse mesurée : secondes simulées par seconde réelle
 * @param netVolts  tension de chaque équipotentielle, en volts ; {@code NaN} si elle n'a pas de nœud
 * @param traces    voies de l'oscilloscope, dans l'ordre des sondes
 * @param issue     défaut qui a arrêté la simulation
 */
public record PreviewSnapshot(int revision, double timeS, double speed, double[] netVolts,
                              List<Trace> traces, Optional<ErcIssue> issue) {

    /**
     * Voie de l'oscilloscope.
     *
     * @param isCurrent {@code true} pour des ampères, {@code false} pour des volts
     * @param samples   derniers échantillons, du plus ancien au plus récent, un par pas de temps
     */
    public record Trace(boolean isCurrent, double[] samples) {
    }
}
