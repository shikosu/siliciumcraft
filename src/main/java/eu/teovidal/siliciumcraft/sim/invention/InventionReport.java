package eu.teovidal.siliciumcraft.sim.invention;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;

/**
 * Verdict du banc de test. L'interface est scellée : un {@code switch} doit traiter les deux
 * cas, on ne peut donc pas oublier l'échec.
 */
public sealed interface InventionReport {

    /**
     * La porte est inventée.
     *
     * @param type             porte reconnue
     * @param inputCount       nombre d'entrées
     * @param family           famille logique testée
     * @param specs            caractéristiques mesurées, utilisées par l'éditeur logique
     * @param noiseMarginHighV NM_H : baisse tolérée sur un niveau 1, en volts
     * @param noiseMarginLowV  NM_L : hausse tolérée sur un niveau 0, en volts
     */
    record Accepted(GateType type, int inputCount, LogicFamily family, GateSpecs specs,
                    double noiseMarginHighV, double noiseMarginLowV) implements InventionReport {
    }

    /**
     * L'invention est refusée.
     *
     * @param reason  cause, pour choisir une icône ou une aide
     * @param message explication destinée au joueur
     */
    record Rejected(Reason reason, String message) implements InventionReport {
    }

    /** Causes de refus. */
    enum Reason {
        /** Composant que le banc ne sait pas tester (source, bobine). */
        UNSUPPORTED_COMPONENT,
        /** Nœud flottant ou court-circuit : le circuit n'a pas de solution. */
        NO_SOLUTION,
        /** La simulation n'a pas convergé. */
        NOT_CONVERGED,
        /** Une sortie n'est ni un 0 ni un 1 valable pour la famille. */
        INVALID_LEVEL,
        /** Niveaux corrects, mais table de vérité inconnue. */
        UNKNOWN_FUNCTION,
        /** La porte ne supporte pas les niveaux garantis par sa propre famille. */
        NO_NOISE_MARGIN,
        /** La sortie ne peut même pas piloter une entrée de la même porte. */
        NO_FAN_OUT,
        /** La sortie ne se stabilise pas à temps après un changement d'entrée. */
        TOO_SLOW,
        /** Un composant dépasse ses limites et grille pendant l'essai. */
        COMPONENT_BURNT
    }
}
