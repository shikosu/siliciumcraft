package eu.teovidal.siliciumcraft.sim.audio.engine;

/**
 * Double la cadence d'un signal, ou la divise par deux, sans repliement audible. Un objet garde la mémoire d'un seul
 * sens : il en faut un pour monter et un autre pour descendre.
 *
 * <p>Filtre demi-bande elliptique, en deux branches de cellules passe-tout (Valenzuela et Constantinides, 1983) :
 *
 * <pre>
 *   H(z) = ½·[A₀(z²) + z⁻¹·A₁(z²)]          A(z) = Π (a_i + z⁻¹) / (1 + a_i·z⁻¹)
 * </pre>
 *
 * Les branches tournent à la cadence basse. Comparaison mesurée avec un filtre à réponse finie (FIR), pour un
 * aller-retour 48 → 96 → 48 kHz :
 *
 * <pre>
 *                           réjection     ondulation à 20 kHz   retard      un bloc de 32
 *   celui-ci, 6 cellules    96 dB         10⁻⁹ dB               0,06 ms     0,38 µs
 *   FIR de 79 coefficients  100 dB        10⁻⁴ dB               0,81 ms     0,63 µs
 * </pre>
 *
 * Le retard décide : un son filtré se mélange souvent au son d'origine, et 0,81 ms y creuserait un peigne dès 600 Hz.
 * En échange, le retard n'est pas le même partout : 0,18 ms à 20 kHz.
 */
final class HalfBand {

    /** Termes gardés des séries, qui convergent comme q^(m²) avec q < 0,1. */
    private static final int SERIES_TERMS = 8;

    /** Coefficients des deux branches, sans unité. */
    private final double[][] coefficients;
    /** Dernière entrée et dernière sortie de chaque cellule. */
    private final double[][] lastIn;
    private final double[][] lastOut;
    /** Signal de chaque branche pendant un bloc. */
    private final double[][] branches;

    /**
     * @param cells      nombre de cellules passe-tout
     * @param edgeHz     fréquence jusqu'où le signal est intact ; il est coupé dès {@code highRateHz/2 − edgeHz}
     * @param highRateHz cadence haute
     * @param maxBlock   échantillons d'un bloc à la cadence basse, au plus
     */
    HalfBand(int cells, double edgeHz, double highRateHz, int maxBlock) {
        double[] all = design(cells, edgeHz / highRateHz);
        this.coefficients = new double[][] {everyOther(all, 0), everyOther(all, 1)};
        this.lastIn = new double[][] {new double[coefficients[0].length], new double[coefficients[1].length]};
        this.lastOut = new double[][] {new double[coefficients[0].length], new double[coefficients[1].length]};
        this.branches = new double[2][maxBlock];
    }

    private static double[] everyOther(double[] values, int from) {
        double[] kept = new double[(values.length - from + 1) / 2];
        for (int i = 0; i < kept.length; i++) {
            kept[i] = values[from + 2 * i];
        }
        return kept;
    }

    /**
     * Coefficients du filtre elliptique demi-bande d'ordre N = 2·cells + 1. Sa sélectivité k donne q, le « nome » des
     * fonctions elliptiques, dont les séries thêta placent les pôles.
     *
     * @param edge bord de la bande intacte, divisé par la cadence haute
     */
    private static double[] design(int cells, double edge) {
        double tangent = Math.tan(Math.PI * edge);
        double k = tangent * tangent;
        double root = Math.sqrt(Math.sqrt(1.0 - k * k));
        double e = 0.5 * (1.0 - root) / (1.0 + root);
        double q = e + 2.0 * Math.pow(e, 5) + 15.0 * Math.pow(e, 9) + 150.0 * Math.pow(e, 13);
        double[] found = new double[cells];
        for (int i = 0; i < cells; i++) {
            double angle = Math.PI * (i + 1) / (2 * cells + 1);
            double numerator = 0.0;
            double denominator = 0.5;
            double sign = 1.0;
            for (int m = 0; m < SERIES_TERMS; m++) {
                numerator += sign * Math.pow(q, m * (m + 1)) * Math.sin((2 * m + 1) * angle);
                sign = -sign;
                denominator += sign * Math.pow(q, (m + 1) * (m + 1)) * Math.cos(2.0 * (m + 1) * angle);
            }
            double w = Math.sqrt(Math.sqrt(q)) * numerator / denominator;
            double w2 = w * w;
            double v = Math.sqrt((1.0 - w2 * k) * (1.0 - w2 / k)) / (1.0 + w2);
            found[i] = (1.0 - v) / (1.0 + v);
        }
        return found;
    }

    /**
     * Monte la cadence.
     *
     * @param low  {@code count} échantillons, jamais modifiés
     * @param high reçoit {@code 2·count} échantillons, au même niveau
     */
    void up(double[] low, double[] high, int count) {
        System.arraycopy(low, 0, branches[0], 0, count);
        System.arraycopy(low, 0, branches[1], 0, count);
        filter(count);
        for (int i = 0; i < count; i++) {
            high[2 * i] = branches[0][i];
            high[2 * i + 1] = branches[1][i];
        }
    }

    /**
     * Descend la cadence.
     *
     * @param high {@code 2·count} échantillons
     * @param low  reçoit {@code count} échantillons ; peut être le même tableau
     */
    void down(double[] high, double[] low, int count) {
        for (int i = 0; i < count; i++) {
            branches[0][i] = high[2 * i + 1];
            branches[1][i] = high[2 * i];
        }
        filter(count);
        for (int i = 0; i < count; i++) {
            low[i] = 0.5 * (branches[0][i] + branches[1][i]);
        }
    }

    private void filter(int count) {
        for (int branch = 0; branch < coefficients.length; branch++) {
            for (int cell = 0; cell < coefficients[branch].length; cell++) {
                allPass(branch, cell, count);
            }
        }
    }

    /** y[n] = x[n−1] + a·(x[n] − y[n−1]) */
    private void allPass(int branch, int cell, int count) {
        double[] signal = branches[branch];
        double a = coefficients[branch][cell];
        double x = lastIn[branch][cell];
        double y = lastOut[branch][cell];
        for (int i = 0; i < count; i++) {
            double in = signal[i];
            y = x + a * (in - y);
            x = in;
            signal[i] = y;
        }
        lastIn[branch][cell] = SampleGuard.flush(x);
        lastOut[branch][cell] = SampleGuard.flush(y);
    }

    /**
     * Chaque cellule retarde le grave de (1 − a)/(1 + a) échantillon bas. Le filtre rend la moyenne des deux
     * branches, dont la seconde a un échantillon haut de plus. {@link #down} rend l'échantillon haut le plus récent des
     * deux : il en rattrape un.
     *
     * @return le retard d'un aller-retour, {@link #up} puis {@link #down}, dans le grave, en échantillons de la cadence
     *         haute
     */
    double roundTripSamples() {
        double oneWay = 0.5;
        for (double[] branch : coefficients) {
            for (double a : branch) {
                oneWay += (1.0 - a) / (1.0 + a);
            }
        }
        return 2.0 * oneWay - 1.0;
    }
}
