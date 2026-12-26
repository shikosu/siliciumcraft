package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Optional;

/**
 * Mesures lues sur un {@link BodeCurve diagramme de Bode}. Chaque fréquence est recalculée par le solveur autour de
 * l'endroit trouvé, et non interpolée entre deux points.
 *
 * @param maxGainDb          gain maximal, en décibels
 * @param maxGainHz          fréquence de ce maximum, en hertz ; la plus basse si le gain est plat
 * @param plateau            faux si le gain monte encore à un bord de la plage : le vrai maximum est au-delà
 * @param cutoffs            passages à −3 dB sous ce maximum, par fréquence croissante : un seul pour un passe-bas,
 *                           deux pour un passe-bande ou un réjecteur. Aucun sans plateau : mesurés depuis le bord de
 *                           la plage, ils dépendraient d'elle, et non du circuit
 * @param startSlopeDbPerDec pente au début du balayage, en décibels par décade ; NaN si la sortie y est nulle
 * @param endSlopeDbPerDec   pente à la fin du balayage, de même
 * @param unityGain          dernier passage de 0 dB en descendant ; vide si le gain ne passe pas par 1
 */
public record BodeMeasures(double maxGainDb, double maxGainHz, boolean plateau, List<Cutoff> cutoffs,
                           double startSlopeDbPerDec, double endSlopeDbPerDec, Optional<UnityGain> unityGain) {

    /** Plafond de coupures gardées. */
    public static final int MAX_CUTOFFS = 16;

    public BodeMeasures {
        cutoffs = List.copyOf(cutoffs);
    }

    /**
     * Fréquence de coupure.
     *
     * @param hertz  fréquence, en hertz
     * @param rising vrai si le gain monte à cet endroit : la coupure basse d'un passe-haut
     */
    public record Cutoff(double hertz, boolean rising) {
    }

    /**
     * Gain unité d'une boucle ouverte.
     *
     * @param hertz          fréquence où le gain vaut 1, en hertz
     * @param phaseMarginDeg marge de phase, dans ]−180°, +180°] : ce qui manque à la phase pour que la boucle fermée
     *                       oscille. Négative, elle oscille. N'a de sens que si la courbe est celle d'une boucle
     */
    public record UnityGain(double hertz, double phaseMarginDeg) {
    }

    /** @return la largeur de bande entre les deux coupures d'un passe-bande, en hertz ; vide pour un autre filtre */
    public Optional<Double> bandwidthHz() {
        boolean band = cutoffs.size() == 2 && cutoffs.get(0).rising() && !cutoffs.get(1).rising();
        return band ? Optional.of(cutoffs.get(1).hertz() - cutoffs.get(0).hertz()) : Optional.empty();
    }
}
