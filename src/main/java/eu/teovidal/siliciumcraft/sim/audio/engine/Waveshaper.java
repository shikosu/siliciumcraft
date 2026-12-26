package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Harmonic;

/**
 * Courbe de distorsion d'un étage : elle redonne les harmoniques mesurés avec un sinus de ±5 V.
 *
 * <pre>
 *   f(x) = Σ c_k·T_k(x) − f(0)          x = v / 5 V          car T_k(cos θ) = cos kθ
 * </pre>
 *
 * <p>Le banc mesure les harmoniques à la sortie du module, donc après son filtre H, qui change leur niveau et les
 * décale. Avec H_k la réponse au rang k, et φ_k sa phase :
 *
 * <pre>
 *   |c_k| = |h_k| / |H_k / H_1|         signe de c_1 : cos(ψ_1 − φ_1)
 *                                       signe de c_k : cos(ψ_k − φ_k + k·φ_1) · (signe de c_1)^k
 * </pre>
 *
 * Pour une distorsion sans mémoire à l'entrée, ces cosinus valent ±1. Le signe de c_1 est la polarité du module : s'il
 * inverse, les rangs impairs changent de signe, pas les rangs pairs. Un cosinus presque nul trahit une distorsion née
 * ailleurs, par exemple dans la boucle d'un filtre résonant : la phase ne dit alors plus rien, et un rang impair prend
 * le signe qui rapproche la pente en 0 du gain à petit niveau.
 *
 * <p>La pente en 0 est le gain à petit niveau, que le banc mesure aussi. Huit harmoniques n'y suffisent pas quand la
 * courbe a un coin (écrêtage) : le rang 9, que le banc ne mesure pas, reçoit ce qui manque. S'il en manque trop, ou si
 * l'étage devait dépasser les rails sous ±5 V, c'est que la distorsion naît après le filtre : on compense alors moins le
 * filtre, gain et phase, voire pas du tout.
 *
 * <p>Au-delà de ±5 V, un polynôme s'envole. La courbe part du bord avec la même valeur et la même pente, puis rejoint
 * une droite et s'arrondit près des rails. Cette droite a la pente moyenne du dernier volt : huit rangs font onduler la
 * courbe, et sa pente au bord exact peut avoir le mauvais signe. À 8 V, sur onze étages types (écrêtages, tanh,
 * croisements, redresseur), l'écart efficace vaut 4,6 V avec la pente du bord et 0,2 V avec cette droite.
 */
final class Waveshaper {

    /** Crête du sinus d'essai du banc, en volts (décision D125). */
    static final double LEVEL_V = 5.0;
    /**
     * Rang le plus élevé du polynôme : celui qui corrige la pente en 0, où T_9'(0) = 9. À 192 kHz, il ne se replie sous
     * 20 kHz qu'à partir d'un sinus de 19 kHz.
     */
    private static final int DEGREE = 9;
    /** Cosinus en dessous duquel la phase ne décide pas du signe d'un harmonique : à 17° de la quadrature. */
    private static final double MIN_DECIDED = 0.3;
    /** Correction la plus forte de la pente, rapportée au plus grand harmonique : le rang 9 vaut alors −20 dB. */
    private static final double MAX_CORRECTION = 0.9;
    /** Parts de la compensation du filtre à essayer, dans l'ordre : un exposant, sans unité. */
    private static final double[] COMPENSATIONS = {1.0, 0.5, 0.0};
    /** Points d'une demi-période où l'on cherche le sommet de l'étage ; le rang 9 y fait 4,5 périodes. */
    private static final int PEAK_POINTS = 72;
    /** Un harmonique plus faible que le plus grand de 80 dB n'est que l'erreur du solveur. */
    private static final double NOISE = 1.0e-4;
    /** Le filtre n'est compensé que jusqu'à 40 dB : au-delà, l'harmonique ne vient pas de l'étage d'entrée. */
    private static final double DEEPEST_GAIN = 1.0e-2;
    /** Coefficient le plus grand : toute la course des rails pour ±5 V, sans unité. */
    private static final double MAX_COEFFICIENT = 2.0 * ModuleVoice.RAIL_V / LEVEL_V;
    /** Début du dernier volt, qui donne la pente du prolongement, divisé par {@link #LEVEL_V}. */
    private static final double LAST_VOLT = 0.8;
    /** Distance au bord où la pente a fait la moitié du chemin vers celle de la droite, en volts. */
    private static final double BEND_V = 0.1;

    /** Coefficients de x¹ à x⁹, en volts. */
    private final double[] powers;
    private final Edge high;
    private final Edge low;
    private final boolean linear;

    /**
     * Prolongement d'un côté, à la distance e du bord : line·e + bend·e / (1 + |e| / {@link #BEND_V}).
     *
     * @param line pente de la droite, en volts par volt
     * @param bend ce qu'il faut y ajouter au bord pour avoir la pente de la courbe, en volts par volt
     */
    private record Edge(double line, double bend) {
    }

    /** Filtre placé derrière l'étage, vu aux multiples de la fréquence d'essai. */
    interface Behind {

        /** @return le gain au rang k, divisé par celui du rang 1 */
        double gain(int rank);

        /** @return la phase au rang k, en radians */
        double phase(int rank);
    }

    private Waveshaper(double[] powers) {
        this.powers = powers;
        this.high = edge(1.0);
        this.low = edge(-1.0);
        boolean straight = true;
        for (int k = 1; k < powers.length; k++) {
            straight &= powers[k] == 0.0;
        }
        this.linear = straight;
    }

    /**
     * @param harmonics harmoniques mesurés par le banc
     * @param smallGain gain du module à petit niveau, à la fréquence et à la commande d'essai de la distorsion
     * @param behind    filtre du module, à cette commande
     * @return la courbe, dont la sortie est celle du module à la fréquence d'essai, en volts
     */
    static Waveshaper of(List<Harmonic> harmonics, double smallGain, Behind behind) {
        double largest = 0.0;
        for (Harmonic harmonic : harmonics) {
            largest = Math.max(largest, limited(finite(harmonic.level()), MAX_COEFFICIENT));
        }
        double polarity = Math.cos(harmonics.getFirst().phaseRad() - behind.phase(1)) < 0.0 ? -1.0 : 1.0;
        double slope = polarity * limited(finite(smallGain), MAX_COEFFICIENT);
        double[] best = new double[DEGREE + 1];
        double leastMissing = Double.POSITIVE_INFINITY;
        for (double compensation : COMPENSATIONS) {
            double[] ranks = beforeFilter(harmonics, NOISE * largest, slope, behind, compensation);
            if (compensation > 0.0 && LEVEL_V * peak(ranks) > ModuleVoice.RAIL_V) {
                continue;
            }
            double missing = slope - slopeAtZero(ranks);
            if (Math.abs(missing) < leastMissing) {
                best = ranks;
                leastMissing = Math.abs(missing);
                if (distorts(ranks)) {
                    ranks[DEGREE] = limited(missing, MAX_CORRECTION * largest) / DEGREE;
                }
            }
            if (leastMissing <= MAX_CORRECTION * largest) {
                break;
            }
        }
        return new Waveshaper(toPowers(best));
    }

    /**
     * @param noise niveau sous lequel un harmonique est ignoré
     * @param slope pente voulue en 0, du signe de la polarité
     * @return les harmoniques à l'entrée du filtre, par rang
     */
    private static double[] beforeFilter(List<Harmonic> harmonics, double noise, double slope, Behind behind,
            double compensation) {
        double[] ranks = new double[DEGREE + 1];
        boolean[] undecided = new boolean[DEGREE + 1];
        for (int k = 1; k <= harmonics.size(); k++) {
            double level = finite(harmonics.get(k - 1).level());
            if (level <= noise) {
                continue;
            }
            double after = Math.max(DEEPEST_GAIN, finite(behind.gain(k)));
            double shift = compensation * (behind.phase(k) - k * behind.phase(1));
            double cosine = k == 1 ? 1.0 : Math.cos(harmonics.get(k - 1).phaseRad() - shift);
            double polarity = k % 2 == 0 ? 1.0 : Math.copySign(1.0, slope); // même pour un gain nul
            ranks[k] = (cosine < 0.0 ? -polarity : polarity)
                    * limited(level / Math.pow(after, compensation), MAX_COEFFICIENT);
            undecided[k] = Math.abs(cosine) < MIN_DECIDED;
        }
        for (int k = 3; k < DEGREE; k += 2) {
            double contribution = ranks[k] * slopeOfRank(k);
            if (undecided[k] && (slope - slopeAtZero(ranks)) * contribution < -contribution * contribution) {
                ranks[k] = -ranks[k];
            }
        }
        return ranks;
    }

    private static boolean distorts(double[] ranks) {
        for (int k = 2; k < ranks.length; k++) {
            if (ranks[k] != 0.0) {
                return true;
            }
        }
        return false;
    }

    /** @return le maximum de |f| sous ±5 V, divisé par 5 V */
    private static double peak(double[] ranks) {
        double peak = 0.0;
        for (int i = 0; i <= PEAK_POINTS; i++) {
            double sum = 0.0;
            for (int k = 1; k < ranks.length; k++) {
                sum += ranks[k] * (Math.cos(k * Math.PI * i / PEAK_POINTS) - Math.cos(k * Math.PI / 2.0));
            }
            peak = Math.max(peak, Math.abs(sum));
        }
        return peak;
    }

    /** @return Σ c_k·T_k'(0), avec T_k'(0) = k·sin(k·π/2) */
    private static double slopeAtZero(double[] ranks) {
        double slope = 0.0;
        for (int k = 1; k < ranks.length; k += 2) {
            slope += slopeOfRank(k) * ranks[k];
        }
        return slope;
    }

    /** @return T_k'(0) pour un rang impair */
    private static double slopeOfRank(int k) {
        return k % 4 == 1 ? k : -k;
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double limited(double value, double limit) {
        return Math.max(-limit, Math.min(limit, value));
    }

    /** Développe Σ c_k·T_k(x) par la récurrence T_(k+1) = 2x·T_k − T_(k−1), sans son terme constant. */
    private static double[] toPowers(double[] ranks) {
        double[] sum = new double[DEGREE];
        double[] before = new double[DEGREE + 1];
        double[] current = new double[DEGREE + 1];
        before[0] = 1.0;
        current[1] = 1.0;
        for (int k = 1; k <= DEGREE; k++) {
            double[] next = new double[DEGREE + 1];
            for (int power = 0; power <= DEGREE; power++) {
                if (power > 0) {
                    sum[power - 1] += LEVEL_V * ranks[k] * current[power];
                }
                next[power] = (power > 0 ? 2.0 * current[power - 1] : 0.0) - before[power];
            }
            before = current;
            current = next;
        }
        return sum;
    }

    private double polynomial(double x) {
        double sum = 0.0;
        for (int k = powers.length - 1; k >= 0; k--) {
            sum = (sum + powers[k]) * x;
        }
        return sum;
    }

    /** @param side +1 pour le bord à +5 V, −1 pour l'autre */
    private Edge edge(double side) {
        double line = (polynomial(side) - polynomial(LAST_VOLT * side)) / (side * (1.0 - LAST_VOLT) * LEVEL_V);
        return new Edge(line, slope(side) - line);
    }

    /** @return la pente, en volts par volt */
    private double slope(double x) {
        double sum = 0.0;
        for (int k = powers.length - 1; k >= 0; k--) {
            sum = sum * x + (k + 1) * powers[k];
        }
        return sum / LEVEL_V;
    }

    /** @return vrai si l'étage ne déforme pas sous ±5 V : il n'a alors pas besoin d'une cadence plus haute */
    boolean isLinear() {
        return linear;
    }

    /** Déforme un bloc de tensions, sur place. Sans branchement : le compilateur le calcule par paquets. */
    void process(double[] volts, int count) {
        double p1 = powers[0];
        double p2 = powers[1];
        double p3 = powers[2];
        double p4 = powers[3];
        double p5 = powers[4];
        double p6 = powers[5];
        double p7 = powers[6];
        double p8 = powers[7];
        double p9 = powers[8];
        double highLine = high.line();
        double highBend = high.bend();
        double lowLine = low.line();
        double lowBend = low.bend();
        for (int i = 0; i < count; i++) {
            double v = volts[i];
            double x = Math.max(-1.0, Math.min(1.0, v / LEVEL_V));
            double above = Math.max(0.0, v - LEVEL_V);
            double below = Math.min(0.0, v + LEVEL_V);
            double curve = ((((((((p9 * x + p8) * x + p7) * x + p6) * x + p5) * x + p4) * x + p3) * x + p2) * x + p1)
                    * x;
            volts[i] = curve + highLine * above + highBend * above / (1.0 + above / BEND_V)
                    + lowLine * below + lowBend * below / (1.0 - below / BEND_V);
        }
        SampleGuard.softLimit(volts, count);
    }
}
