package eu.teovidal.siliciumcraft.sim.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.scope.ScopeCapture.State;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings.Edge;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings.Mode;

/** Tests du déclenchement, des mesures et du spectre de l'oscilloscope. */
class ScopeTest {

    private static final double F_HZ = 1.0e3;
    private static final double WINDOW_S = 5.0e-3;

    /** Points à pas variable : le pas est tiré entre 0,2 et 1,8 fois {@code stepS}. */
    private static double[][] sample(DoubleUnaryOperator signal, double durationS, double stepS) {
        Random random = new Random(1);
        int count = (int) (durationS / stepS) + 1;
        double[] times = new double[count];
        double[] values = new double[count];
        double timeS = 0.0;
        for (int i = 0; i < count; i++) {
            times[i] = timeS;
            values[i] = signal.applyAsDouble(timeS);
            timeS += stepS * (0.2 + 1.6 * random.nextDouble());
        }
        return new double[][] {times, values};
    }

    private static DoubleUnaryOperator sine(double amplitude, double offset, double frequencyHz) {
        return t -> offset + amplitude * Math.sin(2.0 * Math.PI * frequencyHz * t);
    }

    private static Measurements measure(double[][] points) {
        return Measurements.of(points[0], points[1], 0.0, Double.POSITIVE_INFINITY);
    }

    @Test
    @DisplayName("Sinus : RMS = A/√2, fréquence juste avec un pas variable, sur des périodes entières")
    void sineMeasurements() {
        // 7,3 périodes : la moyenne sur toute la durée serait fausse.
        Measurements m = measure(sample(sine(2.0, 0.0, F_HZ), 7.3e-3, 5.0e-6));
        assertEquals(F_HZ, m.frequencyHz(), F_HZ * 1.0e-4);
        assertEquals(2.0 / Math.sqrt(2.0), m.rms(), 1.0e-3);
        assertEquals(0.0, m.mean(), 1.0e-3);
        assertEquals(4.0, m.peakToPeak(), 1.0e-3);
        assertEquals(0.5, m.duty(), 1.0e-3);
    }

    @Test
    @DisplayName("Carré 0/5 V à 30 % : moyenne 1,5 V, RMS 5·√0,3")
    void squareMeasurements() {
        Measurements m = measure(sample(t -> t * F_HZ % 1.0 < 0.3 ? 5.0 : 0.0, 6.0e-3, 1.0e-6));
        assertEquals(F_HZ, m.frequencyHz(), F_HZ * 1.0e-3);
        assertEquals(0.3, m.duty(), 2.0e-3);
        assertEquals(1.5, m.mean(), 1.0e-2);
        assertEquals(5.0 * Math.sqrt(0.3), m.rms(), 1.0e-2);
    }

    @Test
    @DisplayName("Signal continu : pas de fréquence, moyenne et RMS sur toute la durée")
    void flatSignal() {
        Measurements m = measure(sample(t -> -3.0, 1.0e-3, 1.0e-5));
        assertTrue(Double.isNaN(m.frequencyHz()) && Double.isNaN(m.duty()));
        assertEquals(-3.0, m.mean(), 1.0e-12);
        assertEquals(3.0, m.rms(), 1.0e-12);
    }

    private static SampleBuffer buffer(double[][] points, double untilS) {
        SampleBuffer buffer = new SampleBuffer(1, 1 << 15);
        for (int i = 0; i < points[0].length && points[0][i] <= untilS; i++) {
            buffer.add(points[0][i], new double[] {points[1][i]});
        }
        return buffer;
    }

    private static ScopeCapture capture(Acquisition acquisition, double[][] points, double untilS) {
        return acquisition.capture(buffer(points, untilS), new boolean[1], WINDOW_S);
    }

    private static Acquisition acquisition(TriggerSettings settings) {
        Acquisition acquisition = new Acquisition();
        acquisition.configure(settings, 0.0);
        return acquisition;
    }

    /** Sinus d'amplitude 2 V avec 0,1 V de bruit. */
    private static double[][] noisySine() {
        Random noise = new Random(2);
        return sample(t -> sine(2.0, 0.0, F_HZ).applyAsDouble(t) + 0.2 * (noise.nextDouble() - 0.5),
                40.0e-3, 5.0e-6);
    }

    @Test
    @DisplayName("Déclenchement sur sinus bruité : la trace reste calée, sur le bon front")
    void triggerOnNoisySine() {
        double[][] points = noisySine();
        for (Edge edge : Edge.values()) {
            Acquisition acquisition = acquisition(TriggerSettings.DEFAULT.withEdge(edge).withLevel(0.0)
                    .withHysteresis(0.1));
            for (double nowS = 12.0e-3; nowS < 40.0e-3; nowS += 1.37e-3) {
                ScopeCapture scope = capture(acquisition, points, nowS);
                assertEquals(State.TRIGGERED, scope.state());
                double phase = scope.triggerS() * F_HZ - (edge == Edge.RISING ? 0.0 : 0.5);
                // 0,1 V de bruit sur une pente de 12,6 V/ms : 8 µs au plus.
                assertEquals(0.0, phase - Math.rint(phase), 0.01, edge + " à " + nowS);
                assertEquals(scope.triggerS() - Acquisition.PRETRIGGER * WINDOW_S, scope.startS(), 1.0e-12);
                assertTrue(scope.endS() <= nowS, "écran complet");
            }
        }
    }

    @Test
    @DisplayName("Sans hystérésis suffisante, le bruit déclencherait sur le front descendant")
    void hysteresisRejectsNoise() {
        double[][] points = noisySine();
        EdgeDetector with = new EdgeDetector(0.0, 0.4, Edge.RISING);
        EdgeDetector without = new EdgeDetector(0.0, 0.0, Edge.RISING);
        int clean = 0;
        int noisy = 0;
        for (int i = 0; i < points[0].length; i++) {
            clean += Double.isNaN(with.feed(points[0][i], points[1][i])) ? 0 : 1;
            noisy += Double.isNaN(without.feed(points[0][i], points[1][i])) ? 0 : 1;
        }
        assertTrue(clean >= 39 && clean <= 40, "40 périodes : " + clean);
        assertTrue(noisy > 50, "fronts parasites attendus : " + noisy);
    }

    @Test
    @DisplayName("Auto défile sans front, Normal garde la dernière trace, Monocoup fige la première")
    void modes() {
        // Un échelon à 8 ms, un autre à 20 ms, plat ensuite.
        double[][] steps = sample(t -> t % 12.0e-3 >= 8.0e-3 ? 5.0 : 0.0, 60.0e-3, 1.0e-5);
        double[][] flat = sample(t -> 1.0, 30.0e-3, 1.0e-5);
        ScopeCapture roll = capture(acquisition(TriggerSettings.DEFAULT), flat, 30.0e-3);
        assertEquals(State.ROLL, roll.state());
        assertEquals(30.0e-3, roll.endS(), 1.0e-4);

        TriggerSettings normal = TriggerSettings.DEFAULT.withMode(Mode.NORMAL).withLevel(2.5);
        Acquisition held = acquisition(normal);
        assertEquals(State.WAITING, capture(held, steps, 5.0e-3).state());
        assertEquals(8.0e-3, capture(held, steps, 15.0e-3).triggerS(), 2.0e-5);
        assertEquals(20.0e-3, capture(held, steps, 26.0e-3).triggerS(), 2.0e-5);
        assertEquals(20.0e-3, capture(held, flat, 30.0e-3).triggerS(), 2.0e-5);

        Acquisition single = acquisition(normal.withMode(Mode.SINGLE));
        ScopeCapture first = capture(single, steps, 40.0e-3);
        assertEquals(State.STOPPED, first.state());
        assertEquals(8.0e-3, first.triggerS(), 2.0e-5);
        assertEquals(first, capture(single, steps, 60.0e-3));
        // Réarmé à 40 ms : il prend le front suivant, à 44 ms.
        single.configure(normal.withMode(Mode.SINGLE).rearmed(), 40.0e-3);
        assertEquals(44.0e-3, capture(single, steps, 60.0e-3).triggerS(), 2.0e-5);
    }

    @Test
    @DisplayName("Voie en ampères : 0,8 mA et 80 µA crête à crête déclenchent")
    void triggersOnSmallCurrents() {
        for (double peakToPeakA : new double[] {0.8e-3, 80.0e-6}) {
            double[][] points = sample(sine(peakToPeakA / 2.0, 0.0, F_HZ), 20.0e-3, 5.0e-6);
            ScopeCapture scope = acquisition(TriggerSettings.DEFAULT)
                    .capture(buffer(points, 20.0e-3), new boolean[] {true}, WINDOW_S);
            assertEquals(State.TRIGGERED, scope.state(), peakToPeakA + " A");
            double phase = scope.triggerS() * F_HZ;
            assertEquals(0.0, phase - Math.rint(phase), 0.01);
        }
    }

    @Test
    @DisplayName("Spectre : pas de fausse raie en haut avec 200 ou 400 périodes à l'écran")
    void spectrumStopsBeforeImages() {
        for (int periods : new int[] {200, 400}) {
            // 2000 points réguliers par écran : ce que la mémoire garantit.
            double[] times = new double[2001];
            double[] values = new double[2001];
            for (int i = 0; i < times.length; i++) {
                times[i] = i * 5.0e-6;
                values[i] = Math.sin(2.0 * Math.PI * periods * i / 2000.0);
            }
            Spectrum spectrum = Spectrum.of(times, values, 0.0, 10.0e-3);
            assertEquals(Spectrum.MAX_BIN + 1, spectrum.amplitudes().length);
            assertEquals(periods, spectrum.peakBin());
            // L'interpolation linéaire abaisse un peu le haut de la bande.
            assertEquals(1.0, spectrum.amplitudes()[periods], 0.15);
            for (int k = 1; k < spectrum.amplitudes().length; k++) {
                assertTrue(Math.abs(k - periods) <= 2 || spectrum.amplitudes()[k] < 0.02,
                        "fausse raie " + k + " : " + spectrum.amplitudes()[k]);
            }
        }
    }

    @Test
    @DisplayName("Mémoire circulaire : les plus vieux points sont oubliés, l'ordre est gardé")
    void memoryWraps() {
        SampleBuffer memory = new SampleBuffer(1, 4);
        for (int i = 0; i < 7; i++) {
            memory.add(i, new double[] {10.0 * i});
        }
        assertEquals(4, memory.size());
        assertEquals(3.0, memory.timeS(0));
        assertEquals(60.0, memory.value(0, 3));
        assertEquals(2, memory.indexAt(4.5));
    }

    @Test
    @DisplayName("FFT d'une somme de deux sinus : les deux raies, à leur amplitude, et la moyenne")
    void spectrumOfTwoSines() {
        double[][] points = sample(t -> sine(3.0, 1.0, 1.0e3).applyAsDouble(t)
                + sine(0.5, 0.0, 5.0e3).applyAsDouble(t), 20.0e-3, 2.0e-6);
        Spectrum spectrum = Spectrum.of(points[0], points[1], 0.0, 10.0e-3);
        assertEquals(100.0, spectrum.binHz(), 1.0e-9);
        assertEquals(10, spectrum.peakBin());
        assertEquals(1.0, spectrum.amplitudes()[0], 1.0e-3);
        assertEquals(3.0, spectrum.amplitudes()[10], 1.0e-2);
        assertEquals(0.5, spectrum.amplitudes()[50], 5.0e-3);
        assertTrue(spectrum.amplitudes()[30] < 1.0e-3, "rien entre les deux raies");
    }
}
