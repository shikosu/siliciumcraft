package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Ratings;

/**
 * Photo de la simulation à un instant, publiée par {@link PreviewSession} et lue par l'écran. Elle
 * n'est plus jamais modifiée après sa publication : les deux fils peuvent la lire sans verrou.
 *
 * @param revision  numéro du schéma simulé, pour reconnaître une photo périmée
 * @param timeS     temps simulé, en secondes
 * @param speed     vitesse mesurée : secondes simulées par seconde réelle
 * @param netVolts  tension de chaque équipotentielle, en volts ; {@code NaN} si elle n'a pas de nœud
 * @param traces    voies de l'oscilloscope, dans l'ordre des sondes
 * @param heat      échauffement des composants qui chauffent : 1 à la limite permanente, 2 à la
 *                  destruction ; les autres sont absents
 * @param burn      composant qui vient de griller, ce qui arrête la simulation
 * @param issue     défaut qui a arrêté la simulation
 * @param motion    ce qui bouge dans un composant, de 0 à 1 : position de l'armature d'un relais,
 *                  échauffement du filament d'un tube ; les autres sont absents
 */
public record PreviewSnapshot(int revision, double timeS, double speed, double[] netVolts,
                              List<Trace> traces, Map<Part, Double> heat, Optional<Burn> burn,
                              Optional<ErcIssue> issue, Map<Part, Double> motion) {

    /** Un composant grillé, et le dépassement qui l'a tué. */
    public record Burn(Part part, Ratings.Excess excess) {
    }

    /**
     * Voie de l'oscilloscope.
     *
     * @param isCurrent {@code true} pour des ampères, {@code false} pour des volts
     * @param samples   derniers échantillons, du plus ancien au plus récent, un par pas de temps
     */
    public record Trace(boolean isCurrent, double[] samples) {
    }
}
