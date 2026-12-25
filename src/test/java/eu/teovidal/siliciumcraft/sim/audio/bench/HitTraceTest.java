package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
            Tail tail = new Tail(hz, Math.max(Tail.MIN_DAMPING_PER_S, Math.pow(10.0, 14.0 * random.nextDouble() - 5.0)));
            HitTrace trace = HitTrace.of(new Hit(0.0, 0.0, points, tail));
            String at = "essai " + trial + " " + tail;
            assertTrue(trace.endS() < 1.0e5, at + " : " + trace.endS() + " s");
            int segment = 0;
            for (int i = 0; i <= 1000; i++) {
                double timeS = trace.endS() * i / 1000.0;
                segment = trace.segmentAt(timeS, segment);
                assertTrue(Double.isFinite(trace.valueAt(segment, timeS)), at);
            }
            for (int cycle = 0; cycle < trace.cycles(); cycle++) {
                assertTrue(trace.frequencyHz(cycle) > 0.0 && trace.frequencyHz(cycle) <= 1.01 * AudioModule.HIGHEST_HZ,
                        at + " : " + trace.frequencyHz(cycle) + " Hz");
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
