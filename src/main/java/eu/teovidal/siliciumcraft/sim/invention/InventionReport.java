package eu.teovidal.siliciumcraft.sim.invention;

import java.util.List;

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
     * @param reason cause ; l'interface en tire une phrase traduite
     * @param values valeurs à placer dans la phrase, dans l'ordre donné par {@link Reason}
     */
    record Rejected(Reason reason, List<String> values) implements InventionReport {

        public Rejected {
            values = List.copyOf(values);
        }
    }

    /** Causes de refus, et valeurs qui les accompagnent. */
    enum Reason {
        /** Composant que le banc ne sait pas tester (source, bobine, transformateur) : son repère. */
        UNSUPPORTED_COMPONENT,
        /** Une partie du circuit n'est reliée à rien. */
        FLOATING_PART,
        SHORT_CIRCUIT,
        /** Valeurs des composants trop éloignées les unes des autres pour la matrice. */
        BAD_SCALE,
        /** La simulation n'a pas convergé. */
        NOT_CONVERGED,
        /** Une sortie n'est ni un 0 ni un 1 : entrées, tension, famille, 0 maximal, 1 minimal. */
        INVALID_LEVEL,
        /** Pareil pendant l'essai d'une mémoire : tension, famille, 0 maximal, 1 minimal. */
        INVALID_LEVEL_IN_SEQUENCE,
        /** Niveaux corrects, mais aucune porte connue : table de vérité. */
        UNKNOWN_FUNCTION,
        /** Le circuit a une mémoire, mais pas celle d'un verrou ni d'une bascule connus. */
        UNKNOWN_MEMORY,
        /** L'état n'est qu'une charge dans un condensateur : il s'efface. */
        FORGETFUL_MEMORY,
        /** La porte ne supporte pas les niveaux garantis par sa propre famille : NM_L, NM_H. */
        NO_NOISE_MARGIN,
        /** La sortie ne peut même pas piloter une entrée de la même porte. */
        NO_FAN_OUT,
        /** Les tensions ne se stabilisent jamais. */
        OSCILLATES,
        /** La sortie ne se stabilise pas à temps après un changement d'entrée. */
        TOO_SLOW,
        /** Une bascule demande un temps de préparation démesuré. */
        SETUP_TOO_LONG,
        /** L'essai demande trop de pas de calcul. */
        TRIAL_TOO_LONG,
        /** Un composant dépasse ses limites et grille pendant l'essai : valeur, limite, unité, repère. */
        COMPONENT_BURNT,
        /** Relais, tube, puce ou JFET : le banc n'accepte que des bipolaires et des MOSFET. Son repère. */
        TRANSISTORS_REQUIRED
    }
}
