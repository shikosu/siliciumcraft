package eu.teovidal.siliciumcraft.sim.scope;

import eu.teovidal.siliciumcraft.sim.dsp.Fft;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;

/**
 * Spectre d'une voie : rééchantillonnage régulier, fenêtre de Hann, puis FFT.
 *
 * <p>Les amplitudes sont des valeurs <b>crête</b> : un sinus d'amplitude A dont la fréquence tombe sur
 * une raie s'y lit A (entre deux raies, jusqu'à 1,4 dB de moins). La moyenne est retirée avant la
 * fenêtre et rendue seule dans la raie 0.
 *
 * <p>Seules les raies 0 à {@link #MAX_BIN} sont rendues. La mémoire ne garantit que 2000 points par écran :
 * au-delà de 1000 périodes par écran, il n'y aurait que des repliements.
 *
 * @param binHz      écart entre deux raies, Δf = 1/durée
 * @param amplitudes amplitude de chaque raie, en volts ou en ampères crête
 */
public record Spectrum(double binHz, double[] amplitudes) {

    /** Points de la FFT. */
    public static final int POINTS = 4096;
    /** Dernière raie rendue : la moitié des points réguliers d'un écran, soit Δf·1000. */
    public static final int MAX_BIN = TimeBase.SAMPLES / 2;
    public static final Spectrum NONE = new Spectrum(0.0, new double[0]);

    /**
     * @param timesS dates croissantes
     * @param values valeurs, une par date
     * @param fromS  début de la durée analysée
     * @param toS    fin de la durée analysée ; la durée est rognée à celle des points
     * @return le spectre, ou {@link #NONE} s'il n'y a pas assez de points
     */
    public static Spectrum of(double[] timesS, double[] values, double fromS, double toS) {
        if (timesS.length < 2) {
            return NONE;
        }
        double from = Math.max(fromS, timesS[0]);
        double span = Math.min(toS, timesS[timesS.length - 1]) - from;
        if (!(span > 0.0)) {
            return NONE;
        }
        double[] real = new double[POINTS];
        double[] window = new double[POINTS];
        double windowSum = 0.0;
        double weighted = 0.0;
        int next = 1;
        for (int n = 0; n < POINTS; n++) {
            double timeS = from + span * n / POINTS;
            while (next < timesS.length - 1 && timesS[next] < timeS) {
                next++;
            }
            double share = (timeS - timesS[next - 1]) / (timesS[next] - timesS[next - 1]);
            real[n] = values[next - 1] + share * (values[next] - values[next - 1]);
            if (Double.isNaN(real[n])) {
                return NONE;
            }
            window[n] = 0.5 - 0.5 * Math.cos(2.0 * Math.PI * n / POINTS);
            windowSum += window[n];
            weighted += window[n] * real[n];
        }
        double mean = weighted / windowSum;
        for (int n = 0; n < POINTS; n++) {
            real[n] = (real[n] - mean) * window[n];
        }
        double[] imaginary = new double[POINTS];
        Fft.forward(real, imaginary);
        double[] amplitudes = new double[MAX_BIN + 1];
        amplitudes[0] = Math.abs(mean);
        for (int k = 1; k < amplitudes.length; k++) {
            amplitudes[k] = 2.0 * Math.hypot(real[k], imaginary[k]) / windowSum;
        }
        return new Spectrum(1.0 / span, amplitudes);
    }

    public double frequencyHz(int bin) {
        return bin * binHz;
    }

    /** @return la raie la plus forte, hors composante continue ; 0 s'il n'y en a pas */
    public int peakBin() {
        int peak = 0;
        for (int k = 1; k < amplitudes.length; k++) {
            if (amplitudes[k] > (peak == 0 ? 0.0 : amplitudes[peak])) {
                peak = k;
            }
        }
        return peak;
    }
}
