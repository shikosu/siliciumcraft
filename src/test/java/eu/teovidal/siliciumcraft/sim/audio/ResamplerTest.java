package eu.teovidal.siliciumcraft.sim.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rééchantillonnage : la courbe entre par des points irréguliers, comme ceux du solveur. */
class ResamplerTest {

    /** @param maxStepS pas le plus long ; les pas sont tirés au hasard, reproductibles */
    private static double[] resample(DoubleUnaryOperator curve, double durationS, double maxStepS) {
        Resampler resampler = new Resampler(durationS);
        Random random = new Random(7);
        double timeS = 0.0;
        while (timeS < durationS) {
            timeS = Math.min(durationS, timeS + maxStepS * (0.01 + 0.99 * random.nextDouble()));
            resampler.add(timeS, curve.applyAsDouble(timeS));
        }
        return resampler.samples();
    }

    private static DoubleUnaryOperator sine(double frequencyHz) {
        return timeS -> Math.sin(2.0 * Math.PI * frequencyHz * timeS);
    }

    @Test
    @DisplayName("Un sinus de 1 kHz garde sa fréquence à 0,001 % et son amplitude à 0,1 %")
    void sineIsKept() {
        double[] samples = resample(sine(1.0e3), 0.5, 1.0 / 48_000.0);
        assertEquals(1.0e3, AudioSheet.frequencyHz(samples, 100), 1.0e-2);
        assertEquals(1.0, AudioSheet.amplitude(samples, 1.0e3, 480, samples.length - 480), 1.0e-3);
    }

    @Test
    @DisplayName("La bande audible passe : moins de 0,2 dB de perte à 20 kHz")
    void audibleBandPasses() {
        for (double frequencyHz : new double[] {100.0, 5.0e3, 15.0e3, 20.0e3}) {
            double[] samples = resample(sine(frequencyHz), 0.1, 1.0e-6);
            double gainDb = 20.0 * Math.log10(AudioSheet.amplitude(samples, frequencyHz, 480, 4_320));
            assertTrue(Math.abs(gainDb) < 0.2, frequencyHz + " Hz : " + gainDb + " dB");
        }
    }

    @Test
    @DisplayName("Repliement : à partir de 28 kHz, il reste moins de 1/3 000 (−70 dB) du signal")
    void nothingFoldsBack() {
        for (double frequencyHz : new double[] {28.0e3, 30.0e3, 40.0e3, 47.5e3, 60.0e3, 95.0e3, 191.0e3}) {
            double[] samples = resample(sine(frequencyHz), 0.05, 2.0e-7);
            double levelDb = 20.0 * Math.log10(AudioSheet.peak(samples, 240, samples.length - 240));
            // À 191 kHz, seule la moyenne d'une case agit : sin(x)/x vaut 1/191.
            assertTrue(levelDb < (frequencyHz > 1.64e5 ? -45.0 : -70.0), frequencyHz + " Hz : " + levelDb + " dB");
        }
    }

    @Test
    @DisplayName("Nombre d'échantillons exact, quels que soient les pas, et calcul arrêté en route")
    void exactCount() {
        assertEquals(144_000, resample(sine(440.0), 3.0, 1.0 / 48_000.0).length);
        assertEquals(4_801, resample(sine(440.0), 4_801 / 48_000.0, 3.0e-6).length);

        Resampler stopped = new Resampler(3.0);
        for (int i = 1; i <= 1_000; i++) {
            stopped.add(i * 1.0e-5, 1.0);
        }
        double[] samples = stopped.samples(); // arrêté à 10 ms
        assertEquals(480, samples.length);
        assertEquals(1.0, samples[0], 1.0e-9);
        assertEquals(1.0, samples[479], 1.0e-9);
        assertEquals(0, new Resampler(3.0).samples().length);
    }

    @Test
    @DisplayName("Les droites sont rendues exactement : les moyennes ne perdent rien entre deux points")
    void rampIsExact() {
        double[] samples = resample(timeS -> 1.0e3 * timeS, 0.05, 1.0e-3);
        // La courbe est supposée plate avant le premier point, qui arrive à moins de 1 ms (48 échantillons).
        for (int i = 80; i < samples.length - 40; i++) {
            // Le centre de la case 4·i est à (4·i + 0,5) / 192 000 s.
            assertEquals(1.0e3 * (4.0 * i + 0.5) / 192_000.0, samples[i], 1.0e-9);
        }
    }
}
