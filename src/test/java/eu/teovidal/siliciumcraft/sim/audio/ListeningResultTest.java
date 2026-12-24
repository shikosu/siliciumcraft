package eu.teovidal.siliciumcraft.sim.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.ListeningResult.Ending;

/** Mise au niveau du son : continu, fondus, pleine échelle. */
class ListeningResultTest {

    private static final ListenedSignal LINE = new ListenedSignal(List.of(), ListenedSignal.LINE_FULL_SCALE_V, "V");

    private static ListeningResult shape(int length, IntToDoubleFunction signal) {
        double[] values = new double[length];
        Arrays.setAll(values, signal);
        double mean = Arrays.stream(values).average().orElse(0.0);
        double peak = Arrays.stream(values).map(value -> Math.abs(value - mean)).max().orElse(0.0);
        return ListeningResult.of(values, peak, LINE, new Ending.Complete());
    }

    /** Un sinus de 1 kHz : 48 échantillons par période. */
    private static double sine(int i) {
        return Math.sin(2.0 * Math.PI * i / 48.0);
    }

    @Test
    @DisplayName("Une tension continue ne donne rien ; ajoutée à un sinus, elle ne change rien")
    void directVoltageIsRemoved() {
        ListeningResult flat = shape(4_800, i -> 7.0);
        assertTrue(flat.isSilent());
        assertEquals(0.0, flat.peak(), 1.0e-9);

        ListeningResult plain = shape(9_600, ListeningResultTest::sine);
        assertArrayEquals(plain.samples(), shape(9_600, i -> 7.0 + sine(i)).samples());
        assertFalse(plain.isSilent());
    }

    private static void assertArrayEquals(short[] expected, short[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], 1, "échantillon " + i); // au pas de quantification près
        }
    }

    @Test
    @DisplayName("Un signal faible n'est pas amplifié : 1 V sur 5 V donne 1/5 de la pleine échelle")
    void quietStaysQuiet() {
        ListeningResult result = shape(48_000, ListeningResultTest::sine);
        assertFalse(result.isLoud());
        assertEquals(1.0, result.peak(), 0.01);
        assertEquals(Short.MAX_VALUE / 5.0,
                AudioSheet.peak(AudioSheet.toDouble(result.samples()), 24_000, 40_000), 40.0);
    }

    @Test
    @DisplayName("Un signal trop fort est réduit sans écrêtage, et sa vraie crête est gardée")
    void loudIsReduced() {
        ListeningResult result = shape(48_000, i -> 11.0 * sine(i));
        assertTrue(result.isLoud());
        assertEquals(11.0, result.peak(), 0.1);
        double[] samples = AudioSheet.toDouble(result.samples());
        assertEquals(Short.MAX_VALUE, AudioSheet.peak(samples, 0, samples.length), 1.0);
        assertEquals(Short.MAX_VALUE, AudioSheet.amplitude(samples, 1.0e3, 4_800, 43_200), 0.01 * Short.MAX_VALUE);
    }

    @Test
    @DisplayName("Une dérive trop lente pour l'oreille, 0,2 Hz de ±10 V, ne fait pas baisser le son")
    void slowDriftIsNotLoud() {
        ListeningResult result = shape(240_000, i -> 10.0 * Math.sin(2.0 * Math.PI * 0.2 * i / 48_000.0));
        assertFalse(result.isLoud());
        assertTrue(result.peak() < 1.0, "crête : " + result.peak());
    }

    @Test
    @DisplayName("Fondus : le son part de zéro, y revient, et ses 5 premières millisecondes montent")
    void fades() {
        double[] samples = AudioSheet.toDouble(shape(48_000, i -> 5.0 * sine(i)).samples());
        assertEquals(0.0, samples[0]);
        assertEquals(0.0, samples[samples.length - 1]);
        assertTrue(AudioSheet.peak(samples, 0, 48) < 0.12 * Short.MAX_VALUE);
        assertTrue(AudioSheet.peak(samples, 240, 288) > 0.95 * Short.MAX_VALUE);
    }

    @Test
    @DisplayName("Durée exacte, et des sons trop courts pour un fondu complet")
    void shortSounds() {
        assertEquals(3.0, shape(144_000, i -> 0.0).durationS());
        for (int length : new int[] {0, 1, 2, 3, 100}) {
            ListeningResult result = shape(length, ListeningResultTest::sine);
            assertEquals(length, result.samples().length);
        }
        assertTrue(shape(0, i -> 0.0).isSilent());
    }
}
