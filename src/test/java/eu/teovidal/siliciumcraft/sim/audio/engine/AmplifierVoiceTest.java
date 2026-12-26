package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;
import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier.Law;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** La voix d'un ampli commandé, comparée aux mesures du banc sur deux vrais schémas, et à des fiches faites à la main. */
class AmplifierVoiceTest {

    private static final double POINT_TOLERANCE_DB = 0.2;
    private static final double BETWEEN_TOLERANCE_DB = 0.5;
    private static final double RESPONSE_TOLERANCE_DB = 1.0;
    private static final double HARMONIC_TOLERANCE_DB = 0.5;
    /** Entre deux commandes, on compare les gains au-dessus de −40 dB. */
    private static final double COMPARED = 1.0e-2;
    private static final double COMPARED_HARMONIC = 1.0e-3;
    /** Point de la réponse le plus proche de 1 kHz : le banc lit la fiche à 1 kHz, la réponse à 1002 Hz. */
    private static final int NEAR_1K = 17;
    private static final double RATE = VoiceProbe.RATE_HZ;

    private static final Map<String, AudioSheet> SHEETS = sheets();
    private static final Map<String, ControlledAmplifier> AMPLIFIERS = amplifiers();

    private static Map<String, AudioSheet> sheets() {
        Map<String, AudioSheet> sheets = new LinkedHashMap<>();
        sheets.put("paire différentielle", MeasuredFilters.differentialVca());
        sheets.put("VCA à OTA", MeasuredFilters.otaVca());
        return sheets;
    }

    private static Map<String, ControlledAmplifier> amplifiers() {
        Map<String, ControlledAmplifier> amplifiers = new LinkedHashMap<>();
        SHEETS.forEach((name, sheet) -> amplifiers.put(name, MeasuredFilters.amplifier(sheet)));
        return amplifiers;
    }

    /** Fiche faite à la main : réponse plate, gain et repos donnés à 0, 1, … 5 V. */
    private static ControlledAmplifier formula(Law law, DoubleUnaryOperator gain, DoubleUnaryOperator rest) {
        List<ControlledAmplifier.Point> points = new ArrayList<>();
        for (int v = 0; v <= 5; v++) {
            points.add(new ControlledAmplifier.Point(v, gain.applyAsDouble(v), rest.applyAsDouble(v)));
        }
        double open = gain.applyAsDouble(5);
        return new ControlledAmplifier(law, points,
                Collections.nCopies(AudioModule.RESPONSE_POINTS, open), gain.applyAsDouble(0),
                List.of(new AudioModule.Harmonic(open, 0.0)), 0.1);
    }

    private static double[] play(ModuleVoice voice, IntToDoubleFunction audio, IntToDoubleFunction command,
            int samples) {
        return VoiceProbe.play(voice, audio, command, samples);
    }

    /** @return le gain de la voix à cette fréquence et à cette commande, à petit niveau */
    private static double gain(ControlledAmplifier amplifier, double commandV, double hz) {
        double level = 1.0e-2;
        double[] output = play(new AmplifierVoice(amplifier), VoiceProbe.sine(hz, level), i -> commandV, 96_000);
        return VoiceProbe.line(output, 48_000, hz) / level;
    }

    // ---- Gain -------------------------------------------------------------------------------------------------

    @Test
    void measuredPointsAreReturnedExactly() {
        for (ControlledAmplifier amplifier : AMPLIFIERS.values()) {
            AmplifierVoice voice = new AmplifierVoice(amplifier);
            for (ControlledAmplifier.Point point : amplifier.points()) {
                assertEquals(point.gain(), voice.gainAt(point.controlV()), 0.0);
                assertEquals(point.restV(), voice.restAt(point.controlV()), 1.0e-15);
            }
            assertEquals(amplifier.points().getFirst().gain(), voice.gainAt(-12.0), 0.0);
            assertEquals(amplifier.points().getLast().gain(), voice.gainAt(12.0), 0.0);
        }
    }

    @Test
    void theGainIsTheMeasuredOneAtEachCommand() {
        AMPLIFIERS.forEach((name, amplifier) -> {
            double worst = 0.0;
            for (ControlledAmplifier.Point point : amplifier.points()) {
                double found = gain(amplifier, point.controlV(), 1000.0);
                worst = Math.max(worst, Math.abs(VoiceProbe.decibels(found / point.gain())));
            }
            System.out.printf("%s : loi %s, gain à %.4f dB au plus aux commandes mesurées%n", name, amplifier.law(),
                    worst);
            assertTrue(worst <= POINT_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void betweenTwoCommandsTheVoiceStillFollowsTheCircuit() {
        SHEETS.forEach((name, sheet) -> {
            ControlledAmplifier amplifier = AMPLIFIERS.get(name);
            double worst = 0.0;
            for (int i = 0; i + 1 < amplifier.points().size(); i++) {
                double middleV = 0.5 * (amplifier.points().get(i).controlV() + amplifier.points().get(i + 1).controlV());
                double expected = MeasuredFilters.gainsAt(sheet, JackSignal.CONTROL, middleV).get(NEAR_1K);
                if (expected > COMPARED) {
                    double found = gain(amplifier, middleV, AudioModule.responseHz(NEAR_1K));
                    double error = Math.abs(VoiceProbe.decibels(found / expected));
                    System.out.printf("%s %.2f V : gain %.5f, solveur %.5f (%.3f dB)%n", name, middleV, found,
                            expected, error);
                    worst = Math.max(worst, error);
                }
            }
            System.out.printf("%s : %.3f dB au plus entre deux commandes%n", name, worst);
            assertTrue(worst <= BETWEEN_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void theResponseIsTheMeasuredOne() {
        AMPLIFIERS.forEach((name, amplifier) -> {
            // Commande la plus ouverte : celle où le banc a relevé la réponse.
            ControlledAmplifier.Point open = amplifier.points().stream()
                    .max((a, b) -> Double.compare(a.gain(), b.gain())).orElseThrow();
            double[] base = play(new AmplifierVoice(amplifier), i -> 0.0, i -> open.controlV(), 96_000);
            double[] kicked = play(new AmplifierVoice(amplifier), i -> i == 100 ? 1.0e-2 : 0.0, i -> open.controlV(),
                    96_000);
            for (int i = 0; i < kicked.length; i++) {
                kicked[i] = (kicked[i] - base[i]) / 1.0e-2;
            }
            double worst = 0.0;
            for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
                double found = VoiceProbe.gain(kicked, AudioModule.responseHz(i));
                worst = Math.max(worst, Math.abs(VoiceProbe.decibels(found / amplifier.response().get(i))));
            }
            System.out.printf("%s : réponse à %.3f dB au plus, gain de %.2f à %.2f dB de 20 Hz à 20 kHz%n", name,
                    worst, VoiceProbe.decibels(amplifier.response().getFirst()),
                    VoiceProbe.decibels(amplifier.response().getLast()));
            assertTrue(worst <= RESPONSE_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void harmonicsAtFullLevelAreTheMeasuredOnes() {
        AMPLIFIERS.forEach((name, amplifier) -> {
            double openV = amplifier.points().getLast().controlV();
            double[] output = play(new AmplifierVoice(amplifier), VoiceProbe.sine(1000.0, Waveshaper.LEVEL_V),
                    i -> openV, 96_000);
            double first = amplifier.harmonics().getFirst().level();
            double worst = 0.0;
            int compared = 0;
            for (int rank = 1; rank <= amplifier.harmonics().size(); rank++) {
                double expected = amplifier.harmonics().get(rank - 1).level();
                if (expected > COMPARED_HARMONIC * first) {
                    double line = VoiceProbe.line(output, 48_000, rank * 1000.0) / Waveshaper.LEVEL_V;
                    worst = Math.max(worst, Math.abs(VoiceProbe.decibels(line / expected)));
                    compared++;
                }
            }
            System.out.printf("%s : distorsion %.3f %%, %d harmoniques à %.3f dB près%n", name,
                    100.0 * AudioModule.distortion(amplifier.harmonics()), compared, worst);
            assertTrue(worst <= HARMONIC_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    // ---- Loi --------------------------------------------------------------------------------------------------

    @Test
    void anExponentialLawIsAStraightLineInDecibels() {
        // 0 V : −120 dB, le plancher ; puis 24 dB par volt jusqu'à 0 dB.
        ControlledAmplifier amplifier = formula(Law.EXPONENTIAL, v -> Math.pow(10.0, (24.0 * v - 120.0) / 20.0),
                v -> 0.0);
        AmplifierVoice voice = new AmplifierVoice(amplifier);
        for (double v = 0.0; v <= 5.0; v += 0.25) {
            assertEquals(24.0 * v - 120.0, VoiceProbe.decibels(voice.gainAt(v)), 1.0e-9);
        }
        for (double gain : new double[] {0.0, 1.0e-300}) {
            AmplifierVoice closed = new AmplifierVoice(formula(Law.EXPONENTIAL, v -> v == 0.0 ? gain : v / 5.0,
                    v -> 0.0));
            assertEquals(gain, closed.gainAt(0.0), 0.0);
            assertEquals(Math.sqrt(1.0e-6 * 0.2), closed.gainAt(0.5), 1.0e-12);
            double[] output = play(closed, VoiceProbe.sine(1000.0, 5.0), i -> 5.0 * ((i / 480) % 2), 48_000);
            assertBounded("loi exponentielle", output);
        }
        assertEquals(VoiceProbe.decibels(gain(amplifier, 2.5, 1000.0)), -60.0, 0.05);
    }

    /** Un ampli peut faiblir à fond : la distorsion et la réponse sont celles de sa commande la plus ouverte. */
    @Test
    void theLoudestCommandIsTheReferenceWhereverItIs() {
        double[] gains = {0.0, 0.6, 1.5, 1.2, 0.9, 0.5};
        List<ControlledAmplifier.Point> points = new ArrayList<>();
        for (int v = 0; v < gains.length; v++) {
            points.add(new ControlledAmplifier.Point(v, gains[v], 0.0));
        }
        ControlledAmplifier amplifier = new ControlledAmplifier(Law.LINEAR, points,
                Collections.nCopies(AudioModule.RESPONSE_POINTS, 1.5), 0.0,
                List.of(new AudioModule.Harmonic(1.5, 0.0)), 0.1);
        for (int v = 1; v < gains.length; v++) {
            assertEquals(0.0, VoiceProbe.decibels(gain(amplifier, v, 1000.0) / gains[v]), 0.05, v + " V");
        }
    }

    // ---- Repos et fermeture ---------------------------------------------------------------------------------

    @Test
    void theRestVoltageFollowsTheCommandAndIsHeard() {
        AMPLIFIERS.forEach((name, amplifier) -> {
            for (ControlledAmplifier.Point point : amplifier.points()) {
                double[] output = play(new AmplifierVoice(amplifier), i -> 0.0, i -> point.controlV(), 96_000);
                assertEquals(point.restV(), output[output.length - 1], 1.0e-9, name);
            }
        });
        // Une fiche dont le repos monte de 0 à 2 V : la commande s'entend, et sans marche franche.
        ControlledAmplifier thumping = formula(Law.LINEAR, v -> v / 5.0, v -> 0.4 * v);
        double[] output = play(new AmplifierVoice(thumping), i -> 0.0, i -> i < 4_800 ? 0.0 : 5.0, 9_600);
        assertEquals(0.0, output[4_700], 1.0e-12);
        assertEquals(2.0, output[9_599], 1.0e-9);
        double[] ramp = play(new AmplifierVoice(thumping), i -> 0.0, i -> Math.min(5.0, i * 1.0e-3), 9_600);
        assertEquals(2.0, ramp[9_599], 1.0e-9);
        assertEquals(0.4 * 2.4, ramp[2_400], 2.0e-3); // au retard d'un chemin près, moins de 4 échantillons
    }

    @Test
    void aClosedAmplifierOnlyLeaks() {
        AMPLIFIERS.forEach((name, amplifier) -> {
            ControlledAmplifier.Point closed = amplifier.points().getFirst();
            double[] output = play(new AmplifierVoice(amplifier), VoiceProbe.sine(1000.0, 5.0),
                    i -> closed.controlV(), 96_000);
            double through = VoiceProbe.line(output, 48_000, 1000.0) / 5.0;
            System.out.printf("%s : fuite à 1 kHz %.1f dB (fiche : %.1f dB ; pire de la bande au banc %.1f dB)%n", name,
                    VoiceProbe.decibels(through), VoiceProbe.decibels(closed.gain()),
                    VoiceProbe.decibels(amplifier.leak()));
            // La distorsion à ±5 V change un peu le niveau du fondamental : 0,5 dB.
            assertEquals(VoiceProbe.decibels(closed.gain()), VoiceProbe.decibels(through), 0.5, name);
        });
    }

    // ---- Modulation -------------------------------------------------------------------------------------------

    /**
     * Commande à fréquence audio : le son est multiplié par g(t). On attend f, f ± m (et, la loi n'étant pas tout à
     * fait droite, f ± n·m). Reste à vérifier ni repliement d'un produit au-dessus de 28 kHz (19 + 13 = 32 kHz), ni
     * image de la commande (48 kHz − 13 kHz), qui retomberaient à 16 kHz.
     */
    @Test
    void audioRateModulationMakesSidebandsAndLittleElse() {
        ControlledAmplifier linear = formula(Law.LINEAR, v -> v / 5.0, v -> 0.0);
        double level = 1.0;
        for (double[] pair : new double[][] {{1_000, 300}, {5_000, 1_700}, {13_100, 4_700}, {3_300, 9_100}, {19_000, 13_000}}) {
            double hz = pair[0];
            double modulationHz = pair[1];
            double[] output = play(new AmplifierVoice(linear), VoiceProbe.sine(hz, level),
                    i -> 2.5 + 2.0 * Math.sin(2.0 * Math.PI * modulationHz * i / RATE), 96_000);
            double carrier = VoiceProbe.line(output, 48_000, hz);
            assertEquals(0.5 * level, carrier, 0.005 * level);
            // Bande latérale attendue : 2 V de commande sur 5, divisés par deux.
            double worstSideDb = 0.0;
            for (double side : new double[] {hz - modulationHz, hz + modulationHz}) {
                double found = VoiceProbe.line(output, 48_000, Math.abs(side));
                if (Math.abs(side) < 20_000) {
                    worstSideDb = Math.max(worstSideDb, Math.abs(VoiceProbe.decibels(found / (0.2 * level))));
                }
            }
            double folded = 0.0;
            double foldedHz = 0.0;
            for (double line = 100.0; line <= 20_000.0; line += 100.0) {
                boolean wanted = false;
                for (int n = -1; n <= 1; n++) {
                    wanted |= Math.abs(Math.abs(hz + n * modulationHz) - line) < 1.0;
                }
                double found = wanted ? 0.0 : VoiceProbe.line(output, 48_000, line);
                if (found > folded) {
                    folded = found;
                    foldedHz = line;
                }
            }
            System.out.printf("AM %.0f Hz par %.0f Hz : bandes latérales à %.3f dB, repliement %.1f dB à %.0f Hz%n", hz,
                    modulationHz, worstSideDb, VoiceProbe.decibels(folded / carrier), foldedHz);
            assertTrue(worstSideDb < 0.1, worstSideDb + " dB");
            assertTrue(VoiceProbe.decibels(folded / carrier) < -80.0);
        }
    }

    /**
     * Commande de 5 kHz, loi de 20 dB par volt : le gain a des harmoniques jusqu'au-delà de 48 kHz. Lue à 48 kHz, la loi
     * replierait le rang 9 (45 kHz) à 3 kHz et le rang 8 à 8 kHz.
     */
    @Test
    void anExponentialGainDoesNotFoldBack() {
        ControlledAmplifier amplifier = formula(Law.EXPONENTIAL, v -> Math.pow(10.0, v - 5.0), v -> 0.0);
        double[] output = play(new AmplifierVoice(amplifier), i -> 5.0,
                i -> 2.5 + 2.4 * Math.sin(2.0 * Math.PI * 5_000.0 * i / RATE), 96_000);
        double wanted = VoiceProbe.line(output, 48_000, 5_000.0);
        double folded = 0.0;
        for (double hz : new double[] {2_000.0, 3_000.0, 7_000.0, 8_000.0, 12_000.0, 13_000.0, 17_000.0, 18_000.0}) {
            folded = Math.max(folded, VoiceProbe.line(output, 48_000, hz));
        }
        System.out.printf("loi exponentielle à 5 kHz : repliement %.1f dB%n", VoiceProbe.decibels(folded / wanted));
        assertTrue(VoiceProbe.decibels(folded / wanted) < -80.0);
    }

    /** Une porte branchée droit sur la commande : le filtre de cadence dépasse, l'exponentielle l'amplifierait. */
    @Test
    void aJumpOfTheCommandHardlyOvershoots() {
        for (double lawDb : new double[] {60.0, 80.0}) {
            ControlledAmplifier amplifier = formula(Law.EXPONENTIAL,
                    v -> Math.pow(10.0, lawDb * (v / 5.0 - 1.0) / 20.0), v -> 0.0);
            double[] output = play(new AmplifierVoice(amplifier), i -> 5.0, i -> i < 480 ? 0.0 : 4.0, 4_800);
            double overDb = VoiceProbe.decibels(VoiceProbe.peak(output, 0) / output[output.length - 1]);
            System.out.printf("loi de %.0f dB, saut de 0 à 4 V : %.1f dB de trop en crête%n", lawDb, overDb);
            assertTrue(overDb < 2.5, overDb + " dB");
        }
    }

    // ---- Solidité ---------------------------------------------------------------------------------------------

    private static void assertBounded(String name, double[] output) {
        for (double volts : output) {
            assertTrue(Math.abs(volts) <= ModuleVoice.RAIL_V, () -> name + " : " + volts + " V");
        }
    }

    @Test
    void impossibleInputsAndSheetsStayBounded() {
        double[] broken = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1.0e300, -1.0e300, 5.0};
        Map<String, ControlledAmplifier> all = new LinkedHashMap<>(AMPLIFIERS);
        for (double odd : new double[] {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 1.0e300}) {
            // Un niveau d'harmonique ne peut être ni négatif ni NaN : le record les refuse.
            AudioModule.Harmonic harmonic = new AudioModule.Harmonic(odd >= 0.0 ? odd : 1.0, -2.0);
            for (Law law : Law.values()) {
                all.put(law + " " + odd, new ControlledAmplifier(law,
                        List.of(new ControlledAmplifier.Point(-1.0e308, odd, odd),
                                new ControlledAmplifier.Point(1.0, 1.0, odd),
                                new ControlledAmplifier.Point(1.0e308, odd, odd)),
                        Collections.nCopies(AudioModule.RESPONSE_POINTS, odd), odd,
                        List.of(harmonic, harmonic), odd));
            }
        }
        all.forEach((name, amplifier) -> {
            Random random = new Random(1);
            AmplifierVoice voice = new AmplifierVoice(amplifier);
            assertBounded(name, play(voice, i -> 10.0 * random.nextGaussian(), i -> 6.0 * random.nextGaussian(), 4_800));
            assertBounded(name, play(voice, i -> broken[random.nextInt(broken.length)],
                    i -> broken[random.nextInt(broken.length)], 4_800));
        });
        ControlledAmplifier real = AMPLIFIERS.get("VCA à OTA");
        double[] bad = play(new AmplifierVoice(real), i -> i % 3 == 0 ? Double.NaN : 1.0, i -> Double.NaN, 4_800);
        double[] zeros = play(new AmplifierVoice(real), i -> i % 3 == 0 ? 0.0 : 1.0, i -> 0.0, 4_800);
        assertTrue(Arrays.equals(zeros, bad));
    }

    @Test
    void silenceInSilenceOut() {
        ControlledAmplifier amplifier = formula(Law.LINEAR, v -> v / 5.0, v -> 0.0);
        AmplifierVoice voice = new AmplifierVoice(amplifier);
        assertEquals(0.0, VoiceProbe.peak(play(voice, i -> 0.0, i -> 3.0, 4_800), 0));
        play(voice, VoiceProbe.sine(440.0, 5.0), i -> 5.0, 4_800);
        assertEquals(0.0, VoiceProbe.peak(play(voice, i -> 0.0, i -> 5.0, 96_000), 95_000));
    }

    @Test
    void theBlockSizeDoesNotChangeTheSound() {
        ControlledAmplifier amplifier = AMPLIFIERS.get("VCA à OTA");
        IntToDoubleFunction command = i -> 2.5 + 2.5 * Math.sin(i * 0.3);
        double[] whole = play(new AmplifierVoice(amplifier), VoiceProbe.sine(440.0, 5.0), command, 960);
        AmplifierVoice voice = new AmplifierVoice(amplifier);
        double[][] inputs = new double[2][1];
        double[] one = new double[1];
        for (int i = 0; i < whole.length; i++) {
            inputs[0][0] = VoiceProbe.sine(440.0, 5.0).applyAsDouble(i);
            inputs[1][0] = command.applyAsDouble(i);
            voice.process(inputs, one, 1);
            assertEquals(whole[i], one[0], 1.0e-12);
        }
    }

    // ---- Coût -------------------------------------------------------------------------------------------------

    @Test
    void costsAFractionOfACoreAndAllocatesNothing() {
        Map<String, ControlledAmplifier> all = new LinkedHashMap<>(AMPLIFIERS);
        all.put("loi exponentielle", formula(Law.EXPONENTIAL, v -> Math.pow(10.0, v - 5.0), v -> 0.0));
        com.sun.management.ThreadMXBean bean =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        all.forEach((name, amplifier) -> {
            long startNs = VoiceProbe.cpuNs();
            AmplifierVoice voice = new AmplifierVoice(amplifier);
            double buildMs = 1.0e-6 * (VoiceProbe.cpuNs() - startNs);
            double[][] inputs = new double[2][ModuleVoice.MAX_BLOCK];
            double[] output = new double[ModuleVoice.MAX_BLOCK];
            for (int i = 0; i < ModuleVoice.MAX_BLOCK; i++) {
                inputs[0][i] = (i - 16) / 3.2;
                inputs[1][i] = i / 6.4;
            }
            int blocks = 20_000;
            double bestNs = Double.POSITIVE_INFINITY;
            long allocated = 0;
            for (int round = 0; round < 8; round++) {
                long before = bean.getCurrentThreadAllocatedBytes();
                long fromNs = VoiceProbe.cpuNs();
                for (int block = 0; block < blocks; block++) {
                    voice.process(inputs, output, ModuleVoice.MAX_BLOCK);
                }
                bestNs = Math.min(bestNs, (double) (VoiceProbe.cpuNs() - fromNs) / blocks);
                allocated = bean.getCurrentThreadAllocatedBytes() - before;
            }
            double share = 1.0e-9 * bestNs / (ModuleVoice.MAX_BLOCK / RATE);
            System.out.printf("%s : %.3f %% d'un cœur, construction en %.1f ms, retard de %.0f µs, %d octets alloués%n",
                    name, 100.0 * share, buildMs, 1.0e6 * voice.delayS(), allocated);
            assertTrue(share < 0.05, name + " : " + share);
            assertTrue(allocated < 1000, allocated + " octets");
        });
    }
}
