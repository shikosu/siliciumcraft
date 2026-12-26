package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.EnvelopeSamples;
import eu.teovidal.siliciumcraft.sim.audio.bench.HardSheets;

class EnvelopeVoiceTest {

    private static final double DT_S = 1.0 / ModuleVoice.RATE_HZ;
    private static final double GATE_V = 5.0;
    private static final long SEED = 20261224L;

    private static Envelope attackRelease;
    private static Envelope adsr;
    private static Envelope percussive;

    @BeforeAll
    static void measure() {
        attackRelease = EnvelopeSamples.attackRelease();
        adsr = EnvelopeSamples.adsr();
        percussive = EnvelopeSamples.percussive();
        for (Envelope.Point point : percussive.opened().subList(0, 4)) {
            System.out.println("percussive, ouverture " + point);
        }
        System.out.println("percussive, fermeture " + percussive.closed().subList(0, 3));
    }

    /** Joue des phases successives : porte ouverte, fermée, ouverte… en secondes. */
    static double[] play(ModuleVoice voice, double... phasesS) {
        int total = 0;
        for (double phase : phasesS) {
            total += (int) Math.round(phase / DT_S);
        }
        double[] result = new double[total];
        double[][] inputs = new double[1][ModuleVoice.MAX_BLOCK];
        double[] output = new double[ModuleVoice.MAX_BLOCK];
        int done = 0;
        for (int phase = 0; phase < phasesS.length; phase++) {
            Arrays.fill(inputs[0], phase % 2 == 0 ? GATE_V : 0.0);
            for (int left = (int) Math.round(phasesS[phase] / DT_S); left > 0;) {
                int count = Math.min(left, ModuleVoice.MAX_BLOCK);
                voice.process(inputs, output, count);
                System.arraycopy(output, 0, result, done, count);
                done += count;
                left -= count;
            }
        }
        return result;
    }

    private static double interpolate(List<Envelope.Point> points, double timeS) {
        for (int i = 1; i < points.size(); i++) {
            Envelope.Point a = points.get(i - 1);
            Envelope.Point b = points.get(i);
            if (timeS < b.timeS()) {
                return a.volts() + (b.volts() - a.volts()) * (timeS - a.timeS()) / (b.timeS() - a.timeS());
            }
        }
        return points.getLast().volts();
    }

    private static void checkLongNote(String name, Envelope envelope) {
        double openS = envelope.opened().getLast().timeS() + 0.1;
        double closeS = envelope.closed().getLast().timeS() + 0.1;
        double[] y = play(new EnvelopeVoice(envelope), openS, closeS);
        int opened = (int) Math.round(openS / DT_S);
        double heightV = envelope.peakV() - envelope.restV();
        double worstV = 0.0;
        double peakV = -100.0;
        for (int i = 0; i < y.length; i++) {
            double expected = i < opened ? interpolate(envelope.opened(), (i + 1) * DT_S)
                    : interpolate(envelope.closed(), (i - opened + 1) * DT_S);
            worstV = Math.max(worstV, Math.abs(y[i] - expected));
            peakV = Math.max(peakV, y[i]);
        }
        int attack = 0;
        while (y[attack] < envelope.peakV() - 0.05 * heightV) {
            attack++;
        }
        double endV = envelope.closed().getLast().volts();
        int release = y.length - 1;
        while (Math.abs(y[release] - endV) <= 0.05 * Math.max(0.05 * heightV, Math.abs(envelope.sustainV() - endV))) {
            release--;
        }
        double attackS = attack * DT_S;
        double releaseS = (release - opened) * DT_S;
        System.out.printf("%s : écart aux courbes %.2e V ; attaque %.3f ms (banc %.3f) ; sommet %.4f V (banc %.4f) ;"
                + " maintien %.4f V (banc %.4f) ; relâchement %.4f s (banc %.4f)%n", name, worstV, 1e3 * attackS,
                1e3 * envelope.attackS(), peakV, envelope.peakV(), y[opened - 1], envelope.sustainV(), releaseS,
                envelope.releaseS());
        assertTrue(worstV < 1e-6 * heightV);
        assertEquals(envelope.peakV(), peakV, 0.01 * heightV);
        assertEquals(envelope.sustainV(), y[opened - 1], 0.01 * heightV);
        assertEquals(envelope.attackS(), attackS, 0.01 * envelope.attackS() + DT_S);
        assertEquals(envelope.releaseS(), releaseS, 0.01 * envelope.releaseS() + DT_S);
    }

    @Test
    void longNoteFollowsTheMeasuredCurves() {
        checkLongNote("AR", attackRelease);
        checkLongNote("ADSR", adsr);
    }

    @Test
    void shortAndReplayedNotesFollowTheRcLaw() {
        double attackTau = EnvelopeSamples.AR_ATTACK_TAU_S;
        double releaseTau = EnvelopeSamples.AR_RELEASE_TAU_S;
        // Note courte, relâchement entamé, nouvelle note courte, puis fin.
        double[] phases = {attackTau, 0.4 * releaseTau, 0.5 * attackTau, 2.0 * releaseTau};
        double[] y = play(new EnvelopeVoice(attackRelease), phases);
        double v = attackRelease.restV();
        double worstV = 0.0;
        int i = 0;
        for (int phase = 0; phase < phases.length; phase++) {
            boolean open = phase % 2 == 0;
            double startV = v;
            int count = (int) Math.round(phases[phase] / DT_S);
            for (int k = 1; k <= count; k++, i++) {
                v = open ? GATE_V + (startV - GATE_V) * Math.exp(-k * DT_S / attackTau)
                        : startV * Math.exp(-k * DT_S / releaseTau);
                worstV = Math.max(worstV, Math.abs(y[i] - v));
            }
        }
        System.out.printf("AR, notes courtes : écart à la formule RC %.1f mV%n", 1e3 * worstV);
        assertTrue(worstV < 0.01 * GATE_V);
    }

    private static double largestStep(double[] y, double startV) {
        double largest = 0.0;
        double previous = startV;
        for (double v : y) {
            largest = Math.max(largest, Math.abs(v - previous));
            previous = v;
        }
        return largest;
    }

    private static double[] randomPhases(double scaleS) {
        Random random = new Random(SEED);
        double[] phases = new double[400];
        for (int i = 0; i < phases.length; i++) {
            // De l'échantillon isolé à plusieurs constantes de temps.
            phases[i] = DT_S + scaleS * Math.pow(random.nextDouble(), 4.0);
        }
        return phases;
    }

    private static double longNoteStep(Envelope envelope) {
        double[] y = play(new EnvelopeVoice(envelope), envelope.opened().getLast().timeS() + 0.1,
                envelope.closed().getLast().timeS() + 0.1);
        return largestStep(y, envelope.restV());
    }

    private static void checkRandomGates(String name, Envelope envelope, double factor) {
        double[] y = play(new EnvelopeVoice(envelope), randomPhases(envelope.releaseS() + envelope.attackS()));
        double step = largestStep(y, envelope.restV());
        double bound = factor * longNoteStep(envelope);
        System.out.printf("%s, portes aléatoires : plus grande marche %.4f V (note longue %.4f V)%n", name, step,
                bound / factor);
        assertTrue(step <= bound, () -> name + " : " + step + " > " + bound);
    }

    @Test
    void randomGatesNeverMakeAJump() {
        // Une marche ne dépasse jamais celles d'une note entière. La percussive du banc saute d'elle-même, à travers son
        // condensateur : pas plus haut que ce saut mesuré.
        checkRandomGates("AR", attackRelease, 1.01);
        checkRandomGates("ADSR", adsr, 1.01);
        checkRandomGates("Percussive dessinée", drum(), 1.01);
        // Près du maintien, elle part de la courbe d'une longue note, qui saute un peu plus.
        checkRandomGates("Percussive mesurée", percussive, 1.02);
    }

    private static Envelope drum() {
        return envelope(0.0, new double[][] {{0, 0}, {0.01, 5}, {0.02, 2.5}, {0.03, 1.25}, {0.1, 0}},
                new double[][] {{0, 0}, {0.1, 0}},
                new double[][] {{0, 5}, {0.01, 2.5}, {0.02, 1.25}, {0.09, 0}});
    }

    private static Envelope envelope(double restV, double[][] opened, double[][] closed, double[][] closedAtPeak) {
        List<Envelope.Point> down = points(closed);
        return new Envelope(restV, 5.0, down.getFirst().volts(), 0.01, 0.0, 0.05, points(opened), down,
                points(closedAtPeak), 0.0);
    }

    private static List<Envelope.Point> points(double[][] curve) {
        List<Envelope.Point> points = new ArrayList<>();
        for (double[] p : curve) {
            points.add(new Envelope.Point(p[0], p[1]));
        }
        return points;
    }

    @Test
    void percussiveEnvelopeContinuesItsDecayWhenTheGateCloses() {
        Envelope drum = drum();
        // Fermée en plein déclin, à 2,5 V : le déclin continue comme si de rien n'était.
        double[] y = play(new EnvelopeVoice(drum), 0.02, 0.01);
        assertEquals(1.25, y[y.length - 1], 1e-6);
        // Fermée en pleine attaque, à 2,5 V : on rejoint le déclin à cette tension.
        y = play(new EnvelopeVoice(drum), 0.005, 0.01);
        assertEquals(2.5, y[239], 1e-6);
        assertEquals(1.25, y[y.length - 1], 1e-6);
        assertTrue(largestStep(y, 0.0) <= 500.0 * DT_S + 1e-9);
    }

    /** Montages de docs/16 et variantes : la note courte est jugée contre le vrai circuit, pas contre la fiche. */
    private static Map<String, AudioSheet> solvedSheets() {
        Map<String, AudioSheet> sheets = new LinkedHashMap<>();
        sheets.put("ADSR, maintien moyen", HardSheets.adsr(1.0e5, 1.0e5));
        sheets.put("ADSR, maintien de 6 %", HardSheets.adsr(4.7e5, 2.2e4));
        sheets.put("ADSR, maintien de 3 %", HardSheets.adsr(1.0e6, 2.2e4));
        sheets.put("ADSR, maintien nul", HardSheets.adsr(1.0e9, 2.2e4));
        sheets.put("déclin selon la porte", HardSheets.gatedDecay());
        sheets.put("déclin sans la porte", HardSheets.triggeredDecay());
        return sheets;
    }

    @Test
    void shortNotesFollowTheSolverWhateverTheSustain() {
        solvedSheets().forEach((name, sheet) -> {
            Envelope envelope = HardSheets.envelope(sheet);
            for (double openS : new double[] {0.005, 0.02, 0.19}) {
                double[] exact = HardSheets.note(sheet, openS, 0.3, ModuleVoice.RATE_HZ);
                double[] fast = play(new EnvelopeVoice(envelope), openS, 0.3);
                double worstV = 0.0;
                for (int i = (int) Math.round(openS / DT_S); i < exact.length; i++) {
                    worstV = Math.max(worstV, Math.abs(fast[i] - exact[i]));
                }
                System.out.printf("%s, porte de %.0f ms : %.1f mV du solveur au plus après la fermeture%n", name,
                        1.0e3 * openS, 1.0e3 * worstV);
                assertTrue(worstV < 0.01 * GATE_V, name + ", " + openS + " s : " + worstV + " V");
            }
        });
    }

    /**
     * Ces deux circuits ont deux mémoires : fermer la porte au maintien ou au sommet donne des suites bien différentes.
     * La note est longue, mais n'a pas tout à fait fini son déclin.
     */
    @Test
    void aLongNoteEndsLikeTheMeasuredLongNote() {
        Map.of("diviseur compensé", HardSheets.compensatedDivider(), "porte couplée", HardSheets.gateCoupledDecay())
                .forEach((name, sheet) -> {
                    double openS = 0.5;
                    double[] exact = HardSheets.note(sheet, openS, 0.3, ModuleVoice.RATE_HZ);
                    double[] fast = play(new EnvelopeVoice(HardSheets.envelope(sheet)), openS, 0.3);
                    double worstV = 0.0;
                    // Trois échantillons de marge : le saut de la porte n'a pas la même date à un échantillon près.
                    for (int i = (int) Math.round(openS / DT_S) + 3; i < exact.length; i++) {
                        worstV = Math.max(worstV, Math.abs(fast[i] - exact[i]));
                    }
                    System.out.printf("%s, porte de 500 ms : %.1f mV du solveur au plus%n", name, 1.0e3 * worstV);
                    assertTrue(worstV < 0.01 * GATE_V, name + " : " + worstV + " V");
                });
    }

    @Test
    void oddCurvesBreakNothing() {
        Envelope wavy = envelope(1.0,
                new double[][] {{0, 1}, {0.001, 0}, {0.002, 6}, {0.0020000000000001, 6.5}, {0.0020000001, 3}, {0.004, 3}, {0.006, 5}},
                new double[][] {{0, 4}, {0.001, 4}, {0.002, 7}, {0.003, -3}, {0.004, 1.2}},
                new double[][] {{0, -8}, {0.001, 9}, {0.0010000000000001, 2}, {0.003, 6}, {0.004, -20}});
        Envelope flat = envelope(2.0, new double[][] {{0, 2}, {1, 2}}, new double[][] {{0, 2}, {1, 2}},
                new double[][] {{0, 2}, {1, 2}});
        Envelope wild = envelope(Double.NaN, new double[][] {{0, Double.NaN}, {Double.MIN_VALUE, 40}, {Double.POSITIVE_INFINITY, -40}},
                new double[][] {{0, Double.POSITIVE_INFINITY}, {1, -40}},
                new double[][] {{0, Double.NaN}, {Double.MIN_VALUE, Double.NEGATIVE_INFINITY}, {Double.POSITIVE_INFINITY, 3}});
        for (Envelope odd : List.of(wavy, flat, wild)) {
            for (double v : play(new EnvelopeVoice(odd), randomPhases(0.01))) {
                assertTrue(Double.isFinite(v) && Math.abs(v) <= ModuleVoice.RAIL_V);
            }
        }
        for (double v : play(new EnvelopeVoice(flat), 0.1, 0.1, 0.1)) {
            assertEquals(2.0, v, 1e-12);
        }
    }

    @Test
    void readsTheGateAtTwoAndAHalfVoltsAndIgnoresNonFiniteValues() {
        double[] gates = {Double.NaN, Double.POSITIVE_INFINITY, 2.5, Double.NEGATIVE_INFINITY};
        EnvelopeVoice voice = new EnvelopeVoice(attackRelease);
        double[] output = new double[gates.length];
        voice.process(new double[][] {gates}, output, gates.length);
        for (double v : output) {
            assertEquals(attackRelease.restV(), v, 1e-12);
        }
        voice.process(new double[][] {{2.6}}, output, 1);
        assertTrue(output[0] > attackRelease.restV());
    }
}
