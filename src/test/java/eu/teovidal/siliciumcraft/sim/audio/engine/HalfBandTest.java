package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HalfBandTest {

    private static final int BLOCK = 32;
    private static final int SAMPLES = 9_600;
    /** Le filtre du son : 48 vers 96 kHz, intact jusqu'à 20 kHz. */
    private static final double LOW_RATE_HZ = 48_000.0;
    private static final double HIGH_RATE_HZ = 96_000.0;

    private static HalfBand sound() {
        return new HalfBand(6, 2.0e4, HIGH_RATE_HZ, BLOCK);
    }

    private static double[] sine(double hz, double rateHz, int samples) {
        double[] sine = new double[samples];
        for (int i = 0; i < samples; i++) {
            sine[i] = Math.sin(2.0 * Math.PI * hz * i / rateHz);
        }
        return sine;
    }

    private static double[] up(double[] low) {
        HalfBand filter = sound();
        double[] high = new double[2 * low.length];
        double[] in = new double[BLOCK];
        double[] out = new double[2 * BLOCK];
        for (int from = 0; from < low.length; from += BLOCK) {
            System.arraycopy(low, from, in, 0, BLOCK);
            filter.up(in, out, BLOCK);
            System.arraycopy(out, 0, high, 2 * from, 2 * BLOCK);
        }
        return high;
    }

    private static double[] down(double[] high) {
        HalfBand filter = sound();
        double[] low = new double[high.length / 2];
        double[] in = new double[2 * BLOCK];
        double[] out = new double[BLOCK];
        for (int from = 0; from < low.length; from += BLOCK) {
            System.arraycopy(high, 2 * from, in, 0, 2 * BLOCK);
            filter.down(in, out, BLOCK);
            System.arraycopy(out, 0, low, from, BLOCK);
        }
        return low;
    }

    /** @return amplitude et phase d'une raie, sur la seconde moitié du signal : un nombre entier de périodes */
    private static double[] line(double[] signal, double hz, double rateHz) {
        double re = 0.0;
        double im = 0.0;
        int from = signal.length / 2;
        for (int i = from; i < signal.length; i++) {
            double angle = 2.0 * Math.PI * hz * i / rateHz;
            re += signal[i] * Math.cos(angle);
            im += signal[i] * Math.sin(angle);
        }
        return new double[] {2.0 * Math.hypot(re, im) / (signal.length - from), Math.atan2(im, re)};
    }

    @Test
    void theAudibleBandIsUntouched() {
        for (double hz = 100.0; hz <= 20_000.0; hz += 1_990.0) {
            double[] there = up(sine(hz, LOW_RATE_HZ, SAMPLES));
            assertEquals(1.0, line(there, hz, HIGH_RATE_HZ)[0], 1.0e-6, "montée à " + hz + " Hz");
            assertEquals(1.0, line(down(there), hz, LOW_RATE_HZ)[0], 1.0e-6, "aller-retour à " + hz + " Hz");
        }
    }

    @Test
    void imagesAndAliasesAreNinetySixDecibelsDown() {
        double image = 0.0;
        double alias = 0.0;
        for (double hz = 100.0; hz <= 20_000.0; hz += 1_990.0) {
            double imageHz = LOW_RATE_HZ - hz; // au-dessus de 28 kHz
            image = Math.max(image, line(up(sine(hz, LOW_RATE_HZ, SAMPLES)), imageHz, HIGH_RATE_HZ)[0]);
            alias = Math.max(alias, line(down(sine(imageHz, HIGH_RATE_HZ, 2 * SAMPLES)), hz, LOW_RATE_HZ)[0]);
        }
        System.out.printf("Demi-bande : images %.1f dB, repliement %.1f dB%n", VoiceProbe.decibels(image),
                VoiceProbe.decibels(alias));
        assertTrue(VoiceProbe.decibels(image) < -96.0);
        assertTrue(VoiceProbe.decibels(alias) < -96.0);
    }

    @Test
    void theAnnouncedDelayIsTheRealOne() {
        double hz = 100.0;
        double[] back = down(up(sine(hz, LOW_RATE_HZ, SAMPLES)));
        // Un sinus a une phase de +90° dans la mesure : ce qui s'y ajoute est le retard.
        double delayS = (line(back, hz, LOW_RATE_HZ)[1] - Math.PI / 2.0) / (2.0 * Math.PI * hz);
        System.out.printf("Demi-bande : aller-retour de %.1f µs%n", 1.0e6 * delayS);
        assertEquals(sound().roundTripSamples() / HIGH_RATE_HZ, delayS, 1.0e-8);
    }
}
