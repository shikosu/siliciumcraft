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
 * @param highV   haut du signal, sans la dérive, en volts
 * @param lowV    bas du signal, sans la dérive, en volts
 * @param drift   dérive de sa moyenne
 * @param pace    régularité, de la première moitié de la fenêtre à la seconde, sans la dérive
 */
record Rhythm(double periodS, double startS, double highV, double lowV, Drift drift, Pace pace) {

    /** Régularité d'un signal. */
    enum Pace {
        /** Même durée, même hauteur, même forme à chaque période. */
        STEADY,
        /** Les périodes diffèrent, mais leur moyenne et la hauteur ne bougent plus : deux oscillateurs désaccordés. */
        UNEVEN,
        /** La durée ou la hauteur change encore. */
        CHANGING
    }

    /** Périodes à voir dans une fenêtre, au moins : deux par moitié, et trois comparaisons de forme. */
    static final int MIN_PERIODS = 4;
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
    /**
     * La même chose quand les périodes se suivent sans se ressembler : une moitié de fenêtre n'en contient pas le même
     * mélange que l'autre. Un oscillateur qui s'établit n'est pas concerné, ses périodes voisines sont presque égales.
     */
    private static final double UNEVEN_PERIOD_REL = 2.0e-2;
    private static final double UNEVEN_LEVEL_REL = 5.0e-2;
    /** Une moyenne qui bouge moins que cela par période, en fraction de la hauteur, ne dérive pas : bruit du calcul. */
    private static final double NO_DRIFT_REL = 2.5e-6;
    /**
     * Écart moyen entre deux périodes de même forme, en fraction de la hauteur : −60 dB, le silence des autres essais.
     * Sur un vrai oscillateur, le calcul en laisse 50 fois moins.
     */
    private static final double SAME_SHAPE_REL = 1.0e-3;
    /** Moyennes comparées dans une période : un front un peu décalé n'y compte que pour sa durée. */
    private static final int SHAPE_CELLS = 128;

    /** @return la période dans la partie de la courbe qui suit {@code fromS} ; vide s'il y a trop peu de passages */
    static Optional<Rhythm> find(Curve curve, double fromS) {
        Optional<Rhythm> raw = find(curve, fromS, Drift.NONE);
        if (raw.isEmpty() || raw.get().drift.slopeVPerS() == 0.0) {
            return raw;
        }
        Drift drift = raw.get().drift;
        Optional<Rhythm> flat = find(drift.removeFrom(curve, fromS), fromS, drift);
        // Un mélange irrégulier n'a pas de moyenne stable : on n'y retire rien.
        return flat.isPresent() && flat.get().pace != Pace.UNEVEN ? flat
                : raw.map(one -> new Rhythm(one.periodS, one.startS, one.highV, one.lowV, Drift.NONE, one.pace));
    }

    /** @param removed dérive déjà retirée de la courbe ; {@link Drift#NONE} pour la mesurer */
    private static Optional<Rhythm> find(Curve curve, double fromS, Drift removed) {
        double endS = curve.endS();
        List<Double> crossings = crossings(curve, fromS, curve.highest(fromS, endS), curve.lowest(fromS, endS));
        if (crossings.size() - 1 < MIN_PERIODS) {
            return Optional.empty();
        }
        // Le plus petit nombre de passages après lequel tout se répète ; sinon, celui qui répète au moins les durées.
        int similar = 0;
        boolean even = false;
        int perPeriod = 1;
        for (int m = 1; m <= MAX_CROSSINGS && !even; m++) {
            if (repeats(crossings, m)) {
                similar = similar == 0 ? m : similar;
                even = sameShape(curve, crossings, m);
                perPeriod = even ? m : similar;
            }
        }
        return (crossings.size() - 1) / perPeriod < MIN_PERIODS ? Optional.empty()
                : Optional.of(of(curve, crossings, perPeriod, even, removed));
    }

    /** @param even vrai si les périodes se ressemblent */
    private static Rhythm of(Curve curve, List<Double> crossings, int perPeriod, boolean even, Drift removed) {
        int last = crossings.size() - 1;
        int half = last / perPeriod / 2;
        double lastS = crossings.get(last);
        double middleS = crossings.get(last - half * perPeriod);
        double firstS = crossings.get(last - 2 * half * perPeriod);
        double periodS = (lastS - firstS) / (2 * half);
        double changeRel = Math.abs((lastS - middleS) - (middleS - firstS)) / (lastS - middleS);
        double highV = curve.highest(middleS, lastS);
        double lowV = curve.lowest(middleS, lastS);
        double levelRel = Math.abs(highV - lowV - (curve.highest(firstS, middleS) - curve.lowest(firstS, middleS)))
                / (highV - lowV);
        Pace pace = even && changeRel < STEADY_PERIOD_REL && levelRel < STEADY_LEVEL_REL ? Pace.STEADY
                : !even && changeRel < UNEVEN_PERIOD_REL && levelRel < UNEVEN_LEVEL_REL ? Pace.UNEVEN : Pace.CHANGING;
        Drift drift = removed != Drift.NONE ? removed
                : driftOf(curve, crossings, perPeriod, periodS, NO_DRIFT_REL * (highV - lowV));
        return new Rhythm(periodS, crossings.get(last - perPeriod), highV, lowV, drift, pace);
    }

    /** @param noiseV variation de la moyenne, par période, qui n'est que l'erreur du calcul */
    private static Drift driftOf(Curve curve, List<Double> crossings, int perPeriod, double periodS, double noiseV) {
        int last = crossings.size() - 1;
        int third = last / perPeriod / 3; // périodes
        double[] meanV = new double[3];
        for (int i = 0; i < 3; i++) {
            meanV[i] = curve.mean(crossings.get(last - (3 - i) * third * perPeriod),
                    crossings.get(last - (2 - i) * third * perPeriod));
        }
        return Math.abs(meanV[2] - meanV[1]) <= noiseV * third ? Drift.NONE
                : Drift.through(meanV[0], meanV[1], meanV[2], third * periodS, crossings.get(last));
    }

    boolean steady() {
        return pace == Pace.STEADY;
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
    private static boolean repeats(List<Double> crossings, int m) {
        for (int i = 0; i + m + 1 < crossings.size(); i++) {
            double lengthS = crossings.get(i + 1) - crossings.get(i);
            double laterS = crossings.get(i + m + 1) - crossings.get(i + m);
            if (Math.abs(laterS - lengthS) > SAME_LENGTH_REL * Math.max(lengthS, laterS)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Des montées régulières ne suffisent pas : deux impulsions de largeurs différentes, ou un sous-harmonique, en
     * donnent aussi. On compare donc la courbe à elle-même, m passages plus tôt.
     */
    private static boolean sameShape(Curve curve, List<Double> crossings, int m) {
        int last = crossings.size() - 1;
        for (int end = last; end > last - MAX_CROSSINGS && end - 2 * m >= 0; end--) {
            if (difference(curve, crossings.get(end - 2 * m), crossings.get(end - m), crossings.get(end))
                    > SAME_SHAPE_REL) {
                return false;
            }
        }
        return true;
    }

    /** @return l'écart moyen entre deux périodes voisines, en fraction de leur hauteur ; leurs moyennes sont mises à part */
    private static double difference(Curve curve, double fromS, double middleS, double toS) {
        double offsetV = curve.mean(middleS, toS) - curve.mean(fromS, middleS);
        double beforeS = (middleS - fromS) / SHAPE_CELLS;
        double afterS = (toS - middleS) / SHAPE_CELLS;
        double sumV = 0.0;
        for (int i = 0; i < SHAPE_CELLS; i++) {
            double beforeV = curve.mean(fromS + i * beforeS, fromS + (i + 1) * beforeS);
            double afterV = curve.mean(middleS + i * afterS, middleS + (i + 1) * afterS);
            sumV += Math.abs(afterV - beforeV - offsetV);
        }
        double heightV = curve.highest(fromS, toS) - curve.lowest(fromS, toS);
        return heightV > 0.0 ? sumV / SHAPE_CELLS / heightV : 0.0;
    }
}
