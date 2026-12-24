package eu.teovidal.siliciumcraft.sim.audio;

/**
 * Passe de la courbe du solveur, faite de points à des dates quelconques, à des échantillons réguliers à 48 kHz.
 *
 * <pre>
 *   points du solveur ─► moyenne sur chaque case de 1/192 000 s ─► filtre passe-bas, une valeur sur 4 ─► 48 kHz
 * </pre>
 *
 * <p>Prendre simplement la valeur de la courbe à chaque date ferait <b>replier</b> les aigus : un signal de 30 kHz,
 * inaudible, ressortirait à 48 − 30 = 18 kHz. La moyenne puis le filtre les retirent avant de réduire la cadence.
 *
 * <p>Entre deux points, la courbe est une droite : la moyenne d'une case est donc exacte (des trapèzes). Le bord
 * d'une case est calculé par une division, jamais par une somme : aucun arrondi ne s'accumule.
 */
final class Resampler {

    /** Cadence du son rendu, en hertz. */
    static final int RATE_HZ = 48_000;
    /** Cases par échantillon rendu. */
    private static final int DECIMATION = 4;
    private static final double BIN_RATE_HZ = (double) RATE_HZ * DECIMATION;
    /** Part d'une case qui peut manquer à la fin, à cause des arrondis de la dernière date (sans unité). */
    private static final double BIN_MARGIN = 1.0e-6;

    /**
     * Fréquence où le filtre coupe à moitié, en hertz : au milieu entre 20 kHz, la limite de l'oreille, et 28 kHz.
     * Ce qui reste entre 24 et 28 kHz se replie entre 20 et 24 kHz : inaudible.
     */
    private static final double CUTOFF_HZ = 24_000.0;
    /**
     * Coefficients de chaque côté du centre. Avec une fenêtre de Blackman, le passage du plein signal à la
     * réjection de 74 dB prend 5,5 · 192 000 / (2·70 + 1) = 7,5 kHz : de 20,3 à 27,7 kHz.
     */
    private static final int HALF_LENGTH = 70;
    private static final double[] FILTER = lowPass();

    /** Intégrale de la courbe dans chaque case, en volts·secondes ou ampères·secondes. */
    private final double[] integrals;
    /** Case en cours de remplissage. */
    private int bin;
    private boolean started;
    private double lastS;
    private double lastValue;

    /** @param durationS durée prévue, en secondes ; ce qui vient après est ignoré */
    Resampler(double durationS) {
        this.integrals = new double[(int) Math.round(durationS * BIN_RATE_HZ)];
    }

    /**
     * Ajoute un point de la courbe. Avant le premier, la courbe est supposée plate.
     *
     * @param timeS date, en secondes, plus grande que celle du point précédent
     */
    void add(double timeS, double value) {
        if (!started) {
            started = true;
            lastValue = value;
        }
        double slope = (value - lastValue) / (timeS - lastS);
        double fromS = lastS;
        double from = lastValue;
        while (bin < integrals.length) {
            double binEndS = (bin + 1) / BIN_RATE_HZ;
            boolean crosses = binEndS <= timeS;
            double toS = crosses ? binEndS : timeS;
            double to = value + slope * (toS - timeS);
            integrals[bin] += 0.5 * (from + to) * (toS - fromS);
            if (!crosses) {
                break;
            }
            bin++;
            fromS = toS;
            from = to;
        }
        lastS = timeS;
        lastValue = value;
    }

    /** @return le nombre de cases remplies ; la dernière compte s'il ne lui manque qu'un arrondi */
    private int filledBins() {
        return bin < integrals.length && lastS * BIN_RATE_HZ - bin >= 1.0 - BIN_MARGIN ? bin + 1 : bin;
    }

    /** @return le plus grand écart de la courbe à sa valeur moyenne, avant le filtre, dans l'unité de la courbe */
    double peak() {
        int bins = filledBins();
        double mean = 0.0;
        for (int i = 0; i < bins; i++) {
            mean += integrals[i] / bins;
        }
        double peak = 0.0;
        for (int i = 0; i < bins; i++) {
            peak = Math.max(peak, Math.abs(integrals[i] - mean));
        }
        return peak * BIN_RATE_HZ; // de l'intégrale d'une case à sa moyenne
    }

    /** @return les échantillons à 48 kHz, dans l'unité de la courbe ; la dernière case incomplète est perdue */
    double[] samples() {
        int bins = filledBins();
        double[] samples = new double[bins / DECIMATION];
        for (int n = 0; n < samples.length; n++) {
            double sum = 0.0;
            for (int k = -HALF_LENGTH; k <= HALF_LENGTH; k++) {
                // Au-delà des bords, le signal est prolongé par sa première ou sa dernière valeur.
                int source = Math.clamp(n * DECIMATION + k, 0, bins - 1);
                sum += FILTER[k + HALF_LENGTH] * integrals[source];
            }
            samples[n] = sum * BIN_RATE_HZ;
        }
        return samples;
    }

    /**
     * Passe-bas à réponse impulsionnelle finie : un sinus cardinal, la réponse du filtre idéal, arrêté en douceur
     * par une fenêtre de Blackman. Symétrique, il retarde toutes les fréquences d'autant.
     *
     * @return les coefficients, dont la somme vaut 1
     */
    private static double[] lowPass() {
        double[] filter = new double[2 * HALF_LENGTH + 1];
        double total = 0.0;
        for (int i = 0; i < filter.length; i++) {
            int k = i - HALF_LENGTH;
            double angle = 2.0 * Math.PI * CUTOFF_HZ / BIN_RATE_HZ * k;
            double ideal = k == 0 ? 1.0 : Math.sin(angle) / angle;
            double turn = Math.PI * k / (HALF_LENGTH + 1); // de −π à +π sur la fenêtre
            double window = 0.42 + 0.5 * Math.cos(turn) + 0.08 * Math.cos(2.0 * turn);
            filter[i] = ideal * window;
            total += filter[i];
        }
        for (int i = 0; i < filter.length; i++) {
            filter[i] /= total;
        }
        return filter;
    }
}
