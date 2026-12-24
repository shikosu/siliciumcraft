package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Période d'un signal, trouvée par ses passages montants à mi-hauteur. Chaque passage est interpolé entre deux pas, et
 * la période est une moyenne sur toutes celles de la fenêtre.
 *
 * @param periodS période, en secondes
 * @param startS  début de la dernière période complète, en secondes
 * @param highV   haut du signal, en volts
 * @param lowV    bas du signal, en volts
 * @param steady  vrai si les deux moitiés de la fenêtre donnent la même période et la même amplitude
 */
record Rhythm(double periodS, double startS, double highV, double lowV, boolean steady) {

    /** Périodes à voir dans une fenêtre, au moins : trois par moitié. */
    static final int MIN_PERIODS = 6;
    /**
     * Un passage ne compte qu'après un creux nettement sous la mi-hauteur : cette fraction de l'écart entre le haut et
     * le bas. Sans elle, une ondulation compterait double.
     */
    private static final double HYSTERESIS = 0.1;
    /** Une période peut couper la mi-hauteur jusqu'à ce nombre de fois en montant. */
    private static final int MAX_CROSSINGS = 4;
    /** Deux durées plus proches que cela sont la même, en fraction : bien en dessous d'un demi-ton. */
    private static final double SAME_LENGTH_REL = 5.0e-3;
    /** Écart admis entre les deux moitiés de la fenêtre, en fraction : 0,17 cent. */
    private static final double STEADY_PERIOD_REL = 1.0e-4;
    private static final double STEADY_LEVEL_REL = 2.0e-3;

    /** @return la période dans la partie de la courbe qui suit {@code fromS} ; vide s'il y a trop peu de passages */
    static Optional<Rhythm> find(Curve curve, double fromS) {
        double endS = curve.endS();
        double highV = curve.highest(fromS, endS);
        double lowV = curve.lowest(fromS, endS);
        List<Double> crossings = crossings(curve, fromS, highV, lowV);
        int perPeriod = crossingsPerPeriod(crossings);
        int periods = (crossings.size() - 1) / perPeriod;
        if (periods < MIN_PERIODS) {
            return Optional.empty();
        }
        int last = crossings.size() - 1;
        double lastS = crossings.get(last);
        int half = periods / 2;
        double middleS = crossings.get(last - half * perPeriod);
        double firstS = crossings.get(last - 2 * half * perPeriod);
        double periodS = (lastS - firstS) / (2 * half);
        double driftRel = Math.abs((lastS - middleS) - (middleS - firstS)) / (lastS - middleS);
        double heightBeforeV = curve.highest(firstS, middleS) - curve.lowest(firstS, middleS);
        double heightAfterV = curve.highest(middleS, lastS) - curve.lowest(middleS, lastS);
        boolean steady = driftRel < STEADY_PERIOD_REL
                && Math.abs(heightAfterV - heightBeforeV) < STEADY_LEVEL_REL * heightAfterV;
        return Optional.of(new Rhythm(periodS, crossings.get(last - perPeriod), curve.highest(middleS, lastS),
                curve.lowest(middleS, lastS), steady));
    }

    /** @return la moitié de l'écart entre le haut et le bas, en volts */
    double amplitudeV() {
        return (highV - lowV) / 2.0;
    }

    private static List<Double> crossings(Curve curve, double fromS, double highV, double lowV) {
        double middleV = (highV + lowV) / 2.0;
        double marginV = HYSTERESIS * (highV - lowV);
        List<Double> crossings = new ArrayList<>();
        boolean armed = false;
        double candidateS = Double.NaN;
        for (int i = Math.max(1, curve.indexAt(fromS)); i < curve.size(); i++) {
            double beforeV = curve.value(i - 1);
            double afterV = curve.value(i);
            if (beforeV < middleV && afterV >= middleV) {
                candidateS = curve.timeS(i - 1) + (middleV - beforeV) / (afterV - beforeV)
                        * (curve.timeS(i) - curve.timeS(i - 1));
            }
            if (afterV < middleV - marginV) {
                armed = true;
            } else if (armed && afterV > middleV + marginV) {
                crossings.add(candidateS);
                armed = false;
            }
        }
        return crossings;
    }

    /** Certaines formes d'onde montent plusieurs fois par période : les durées se répètent alors de m en m. */
    private static int crossingsPerPeriod(List<Double> crossings) {
        for (int m = 1; m <= MAX_CROSSINGS; m++) {
            if ((crossings.size() - 1) / m < MIN_PERIODS) {
                break;
            }
            boolean repeats = true;
            for (int i = 0; i + m + 1 < crossings.size() && repeats; i++) {
                double lengthS = crossings.get(i + 1) - crossings.get(i);
                double laterS = crossings.get(i + m + 1) - crossings.get(i + m);
                repeats = Math.abs(laterS - lengthS) <= SAME_LENGTH_REL * Math.max(lengthS, laterS);
            }
            if (repeats) {
                return m;
            }
        }
        return 1; // irrégulier : on garde la moyenne de tous les passages
    }
}
