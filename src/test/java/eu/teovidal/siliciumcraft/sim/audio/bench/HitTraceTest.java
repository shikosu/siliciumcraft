package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Hit;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Point;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Tail;

/** Le tracé d'un coup, et le résumé en quelques centaines de points qu'en garde la fiche. */
class HitTraceTest {

    private static final double HZ = 50.0;
    private static final double DAMPING_PER_S = 6.0;
    private static final long SEED = 20261225L;

    /** v = 5·sin(2π·50·t)·e^(−6·t), en volts */
    private static double dampedSineV(double timeS) {
        return 5.0 * Math.sin(2.0 * Math.PI * HZ * timeS) * Math.exp(-DAMPING_PER_S * timeS);
    }

    /** Seize points par période : la courbe lisse doit retrouver le reste. */
    private static Hit hit(DoubleUnaryOperator volts, double endS) {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i / (16.0 * HZ) <= endS; i++) {
            points.add(new Point(i / (16.0 * HZ), volts.applyAsDouble(i / (16.0 * HZ))));
        }
        return new Hit(0.0, 0.0, points, new Tail(HZ, DAMPING_PER_S));
    }

    @Test
    @DisplayName("Entre ses points, puis après eux, la courbe suit le sinus amorti à 1 %")
    void followsADampedSine() {
        HitTrace trace = HitTrace.of(hit(HitTraceTest::dampedSineV, 0.3));
        int segment = 0;
        for (double timeS = 0.0; timeS < 0.8; timeS += 1.7e-4) {
            segment = trace.segmentAt(timeS, segment);
            assertEquals(dampedSineV(timeS), trace.valueAt(segment, timeS), 0.05, "à " + timeS + " s");
        }
        assertEquals(0.0, trace.valueAt(trace.segmentAt(trace.endS(), 0), trace.endS()));
    }

    @Test
    void readsTheNoteOfEachCycle() {
        for (double sign : new double[] {1.0, -1.0}) { // partir vers le bas décale les cycles d'une demi-période
            HitTrace trace = HitTrace.of(hit(timeS -> sign * dampedSineV(timeS), 0.3));
            assertEquals(sign > 0.0 ? 0.0 : 0.01, trace.cycleStartS(0), 1.0e-4);
            for (int cycle = 0; cycle < 20; cycle++) {
                assertEquals(HZ, trace.frequencyHz(cycle), 0.3, "cycle " + cycle);
            }
            assertEquals(HZ, trace.startHz(), 0.3);
            assertEquals(HZ, trace.finalHz(), 0.1);
            assertEquals(Math.log(10.0) / DAMPING_PER_S, trace.lengthS(HitTrace.HEARD_SHARE), 0.5 / HZ + 0.02);
        }
    }

    /** Une diode qui se met à conduire arrête la tension net : une courbe lisse déborderait. */
    @Test
    void doesNotOvershootAtAKink() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i <= 20; i++) {
            points.add(new Point(i * 1.0e-3, Math.min(i, 10) * 0.5));
        }
        HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, new Tail(0.0, 100.0)));
        for (double timeS = 0.0; timeS < 0.02; timeS += 1.0e-4) {
            assertEquals(Math.min(timeS * 500.0, 5.0), trace.valueAt(trace.segmentAt(timeS, 0), timeS), 0.01);
        }
    }

    /** Un résumé trop long ou infini figerait le rack. Rien n'est joué au-delà des rails non plus. */
    @Test
    void anyHitGivesAFiniteCurve() {
        Random random = new Random(SEED);
        for (int trial = 0; trial < 500; trial++) {
            List<Point> points = new ArrayList<>(List.of(new Point(0.0, 24.0 * random.nextDouble() - 12.0)));
            for (int i = random.nextInt(40) + 1; i > 0; i--) {
                double gapS = Math.max(1.0e-6, 0.06 * Math.pow(random.nextDouble(), 8.0));
                points.add(new Point(points.getLast().timeS() + gapS, 24.0 * random.nextDouble() - 12.0));
            }
            double hz = random.nextBoolean() ? 0.0 : AudioModule.HIGHEST_HZ * Math.pow(random.nextDouble(), 6.0);
            Tail tail = new Tail(hz, Math.clamp(Math.pow(10.0, 14.0 * random.nextDouble() - 5.0),
                    Tail.MIN_DAMPING_PER_S, Tail.MAX_DAMPING_PER_S));
            HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, tail));
            String at = "essai " + trial + " " + tail;
            assertTrue(trace.endS() < 1.0e5, at + " : " + trace.endS() + " s");
            int segment = 0;
            for (int i = 0; i <= 1000; i++) {
                double timeS = trace.endS() * i / 1000.0;
                segment = trace.segmentAt(timeS, segment);
                assertTrue(Double.isFinite(trace.valueAt(segment, timeS)), at);
            }
            int stride = 1 + trace.cycles() / 1000; // une fin très lente en compte des millions
            for (int cycle = 0; cycle < trace.cycles(); cycle += stride) {
                assertTrue(trace.frequencyHz(cycle) > 0.0 && trace.frequencyHz(cycle) <= 1.01 * AudioModule.HIGHEST_HZ,
                        at + " : " + trace.frequencyHz(cycle) + " Hz");
            }
        }
    }

    // ---- Fin rejouée ----------------------------------------------------------------------------------------------

    private static final double LONG_HZ = 200.0;
    private static final double LONG_PERIOD_S = 1.0 / LONG_HZ;
    /** α = π·f/Q avec Q = 200, en 1/s */
    private static final double LONG_DAMPING_PER_S = Math.PI * LONG_HZ / 200.0;
    private static final double LONG_PEAK_V = 2.0;
    /** La fin calculée s'arrête à cette tension, en volts (HitTrace). */
    private static final double END_V = 5.0e-4;

    /** v = 2·sin(2π·200·t)·e^(−α·t), écouté 0,3 s à seize points par période */
    private static HitTrace longHit() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i <= 960; i++) {
            double timeS = i / (16.0 * LONG_HZ);
            points.add(new Point(timeS, LONG_PEAK_V * Math.sin(2.0 * Math.PI * LONG_HZ * timeS)
                    * Math.exp(-LONG_DAMPING_PER_S * timeS)));
        }
        return HitTrace.of(new Hit(0.0, 0.0, points, new Tail(LONG_HZ, LONG_DAMPING_PER_S)));
    }

    /** @return la plus grande tension, sans signe, sur la période qui commence à cet instant, en volts */
    private static double periodPeakV(HitTrace trace, double fromS) {
        double peakV = 0.0;
        for (int i = 0; i < 200; i++) {
            double timeS = fromS + i * LONG_PERIOD_S / 200.0;
            peakV = Math.max(peakV, Math.abs(trace.valueAt(trace.segmentAt(timeS, 0), timeS)));
        }
        return peakV;
    }

    @Test
    @DisplayName("Loin après la mesure, la fin garde l'amortissement du Tail")
    void theReplayedEndKeepsItsDamping() {
        HitTrace trace = longHit();
        for (double timeS : new double[] {1.0, 2.0}) {
            // La crête d'une période est à son premier quart. 3 % : l'arrondi des points et la courbe lisse.
            double expectedV = LONG_PEAK_V * Math.exp(-LONG_DAMPING_PER_S * (timeS + LONG_PERIOD_S / 4.0));
            Reports.assertClose(expectedV, periodPeakV(trace, timeS), 0.03, "niveau à " + timeS + " s");
        }
        assertEquals(Math.log(10.0) / LONG_DAMPING_PER_S, trace.lengthS(HitTrace.HEARD_SHARE), LONG_PERIOD_S);
        // Arrêt sous 0,5 mV, à deux périodes près : la boucle ne finit que sur un tour entier.
        double endS = Math.log(LONG_PEAK_V / END_V) / LONG_DAMPING_PER_S;
        assertEquals(endS, trace.endS(), 2.0 * LONG_PERIOD_S);
        Reports.assertClose(END_V, periodPeakV(trace, trace.endS() - LONG_PERIOD_S), 0.05, "dernier niveau, en volts");
        assertEquals(0.0, trace.valueAt(trace.segmentAt(trace.endS(), 0), trace.endS()));
    }

    /** Un point posé pile une période avant la fin ne doit pas se confondre avec elle, à l'arrondi près. */
    @Test
    void aPointOnePeriodBeforeTheEndIsNotRepeated() {
        for (int periodUs = 2000; periodUs <= 40000; periodUs += 1000) {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i <= 20; i++) { // deux périodes, dix points par période
                points.add(new Point(i * periodUs / 10 * 1.0e-6, Math.sin(2.0 * Math.PI * i / 10.0 + 0.3)));
            }
            HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, new Tail(1.0e6 / periodUs, 20.0)));
            int segment = 0;
            for (double timeS = 0.0; timeS < 5.0e-6 * periodUs; timeS += 1.0e-6 * periodUs / 10.0) {
                segment = trace.segmentAt(timeS, segment);
                assertTrue(Double.isFinite(trace.valueAt(segment, timeS)), periodUs + " µs, à " + timeS + " s");
            }
        }
    }

    /** Un saut au raccord ou d'un tour de boucle au suivant dépasserait ce qu'un sinus peut parcourir en 1 µs. */
    @Test
    void theReplayedEndHasNoStep() {
        HitTrace trace = longHit();
        double stepS = 1.0e-6;
        double slopeVPerS = LONG_PEAK_V * 2.0 * Math.PI * LONG_HZ;
        int segment = 0;
        double beforeV = 0.0;
        for (int i = 1; i * stepS < trace.endS(); i++) {
            double timeS = i * stepS;
            segment = trace.segmentAt(timeS, segment);
            double v = trace.valueAt(segment, timeS);
            // 10 % : la pente de la courbe lisse n'est pas exactement celle du sinus. 2 µV pour l'arrondi.
            double allowedV = 1.1 * slopeVPerS * Math.exp(-LONG_DAMPING_PER_S * timeS) * stepS + 2.0e-6;
            if (Math.abs(v - beforeV) > allowedV) {
                fail("saut de " + (v - beforeV) + " V à " + timeS + " s");
            }
            beforeV = v;
        }
    }

    @Test
    void theCyclesStayRightFarIntoTheEnd() {
        HitTrace trace = longHit();
        assertEquals(trace.endS() * LONG_HZ, trace.cycles(), 2.0);
        for (int cycle : new int[] {0, 59, 60, 61, 200, 400, trace.cycles() - 1}) {
            double startS = cycle * LONG_PERIOD_S; // le coup part vers le haut : le cycle 0 commence à 0
            assertEquals(startS, trace.cycleStartS(cycle), 1.0e-5, "début du cycle " + cycle);
            assertEquals(LONG_HZ, trace.frequencyHz(cycle), 0.2, "note du cycle " + cycle);
            assertEquals(cycle, trace.cycleAt(startS + LONG_PERIOD_S / 2.0), "cycle au milieu de " + cycle);
        }
        assertEquals(LONG_HZ, trace.finalHz(), 0.1);
    }

    @Test
    @DisplayName("Aux deux bouts de l'amortissement, tout reste fini")
    void extremeDampingsGiveFiniteValues() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i <= 64; i++) {
            double timeS = i / (16.0 * LONG_HZ);
            points.add(new Point(timeS, LONG_PEAK_V * Math.sin(2.0 * Math.PI * LONG_HZ * timeS)));
        }
        for (double dampingPerS : new double[] {Tail.MIN_DAMPING_PER_S, 1.0e5, Tail.MAX_DAMPING_PER_S}) {
            HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, new Tail(LONG_HZ, dampingPerS)));
            String at = "α = " + dampingPerS + " 1/s";
            assertTrue(Double.isFinite(trace.endS()), at + " : fin à " + trace.endS() + " s");
            assertTrue(Double.isFinite(trace.lengthS(HitTrace.HEARD_SHARE)), at + " : durée");
            assertTrue(trace.cycles() >= 0, at + " : " + trace.cycles() + " cycles");
            int segment = 0;
            for (int i = 0; i <= 1000; i++) {
                double timeS = trace.endS() * i / 1000.0;
                segment = trace.segmentAt(timeS, segment);
                double v = trace.valueAt(segment, timeS);
                assertTrue(Double.isFinite(v), at + " : " + v + " V à " + timeS + " s");
            }
        }
    }

    // ---- Résumé ---------------------------------------------------------------------------------------------------

    private static Curve curve(DoubleUnaryOperator volts, double stepS, double endS) {
        Curve curve = new Curve();
        for (int i = 0; i * stepS <= endS; i++) {
            curve.add(i * stepS, volts.applyAsDouble(i * stepS));
        }
        return curve;
    }

    private static double worstV(DoubleUnaryOperator volts, List<Point> points, double endS) {
        HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, new Tail(0.0, 300.0)));
        double worstV = 0.0;
        int segment = 0;
        for (double timeS = 0.0; timeS < endS; timeS += 1.0e-4) {
            segment = trace.segmentAt(timeS, segment);
            worstV = Math.max(worstV, Math.abs(trace.valueAt(segment, timeS) - volts.applyAsDouble(timeS)));
        }
        return worstV;
    }

    @Test
    @DisplayName("Un sinus amorti d'une seconde tient dans la fiche, à 0,5 % de sa crête")
    void outlinesADampedSine() {
        double restV = 0.7;
        List<Point> points = HitOutline.of(curve(timeS -> restV + dampedSineV(timeS), 2.0e-5, 1.0), restV);
        assertTrue(points.size() < AudioModule.MAX_HIT_POINTS, () -> points.size() + " points"); // 18 par période
        assertTrue(worstV(HitTraceTest::dampedSineV, points, 0.99) < 0.025);
    }

    /** Un son trop riche pour la fiche : elle reste pleine, jamais trop, et couvre tout le coup. */
    @Test
    void outlinesANoiseWithoutOverflow() {
        Random random = new Random(SEED);
        List<Point> points = HitOutline.of(curve(timeS -> random.nextGaussian(), 5.0e-5, 1.0), 0.0);
        assertTrue(points.size() <= AudioModule.MAX_HIT_POINTS, () -> points.size() + " points");
        assertTrue(points.size() > AudioModule.MAX_HIT_POINTS / 2, () -> points.size() + " points");
        assertEquals(1.0, points.getLast().timeS(), 1.0e-3);
    }
}
