package eu.teovidal.siliciumcraft.sim.curves;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.BodeMeasures;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;

/** Réponse à une {@link CurveRequest} : des courbes, ou la raison pour laquelle il n'y en a pas. */
public sealed interface CurveResult {

    /**
     * @param curve         gain et phase
     * @param measures      mesures lues dessus
     * @param ratioUnit     unité du gain avant les décibels : vide, « Ω » (tension / courant) ou « S » (l'inverse)
     * @param loop          vrai si c'est le gain d'une boucle : la marge de phase a alors un sens
     * @param reversedMeter vrai si l'ampèremètre de la boucle était posé à l'envers : la courbe en tient compte
     * @param severalStates vrai si le circuit a un autre état de repos que celui-ci
     */
    record Bode(BodeCurve curve, BodeMeasures measures, String ratioUnit, boolean loop, boolean reversedMeter,
                boolean severalStates) implements CurveResult {
    }

    /**
     * @param traces    courbes, dans l'ordre de la famille ; l'aller, puis le retour s'il est demandé
     * @param xUnit     unité des abscisses, vide s'il n'y en a pas
     * @param yUnit     unité des ordonnées
     * @param missing   nombre de points sans solution
     * @param truncated vrai si le calcul a été coupé par son plafond
     */
    record Sweep(List<Trace> traces, String xUnit, String yUnit, int missing, boolean truncated)
            implements CurveResult {
    }

    /**
     * Une courbe. Le retour a les mêmes indices que l'aller : il se lit de la fin vers le début. Un point sans
     * solution vaut NaN.
     *
     * @param family      rang dans la famille
     * @param familyValue valeur de la deuxième grandeur ; NaN sans famille
     * @param back        vrai pour le retour
     * @param variable    grandeur balayée à chaque point
     */
    record Trace(int family, double familyValue, boolean back, double[] variable, double[] x, double[] y) {
    }

    /**
     * Aucune courbe.
     *
     * @param hertz fréquence de l'oscillation si on la connaît, sinon NaN
     * @param issue défaut du schéma, pour {@link Reason#DEFECT}
     */
    record Refused(Reason reason, double hertz, Optional<ErcIssue> issue) implements CurveResult {

        Refused(Reason reason) {
            this(reason, Double.NaN, Optional.empty());
        }
    }

    enum Reason {
        /** Le circuit oscille : il n'a pas de point de repos. */
        OSCILLATES,
        /** Le seul équilibre trouvé ne tient pas. */
        UNSTABLE,
        /** Le solveur montre un composant ou un nœud en cause. */
        DEFECT,
        /** La sortie ne dépend pas de l'entrée. */
        NO_SIGNAL,
        /** Une sonde ne touche aucun composant. */
        LOOSE_PROBE
    }
}
