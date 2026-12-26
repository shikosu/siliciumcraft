package eu.teovidal.siliciumcraft.sim.audio.engine;

import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.bandPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.firstHighPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.highPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.lowPass;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.Complex;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** La voix d'un filtre, comparée aux mesures du banc sur de vrais schémas, et à des filtres faits d'une formule. */
class FilterVoiceTest {

    /** Limites de docs/15 §7. */
    private static final double GAIN_TOLERANCE_DB = 1.0;
    private static final double HARMONIC_TOLERANCE_DB = 0.5;
    /** Gains comparés : jusqu'à 40 dB sous le maximum du module, toutes commandes confondues. */
    private static final double COMPARED = 1.0e-2;
    /** Harmoniques comparés : jusqu'à 60 dB sous le fondamental. */
    private static final double COMPARED_HARMONIC = 1.0e-3;

    private static final double[] PITCHES_V = {-5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5};
    private static final double[] CONTROLS_V = {0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4, 4.5, 5};
    /** Un étage d'OTA assez poussé : 10 % de distorsion à ±5 V. */
    private static final DoubleUnaryOperator STAGE = volts -> 4.0 * Math.tanh(volts / 4.0);

    private static final Map<String, AudioSheet> SHEETS = sheets();
    private static final Map<String, Filter> FILTERS = filters();

    private static Map<String, AudioSheet> sheets() {
        Map<String, AudioSheet> sheets = new LinkedHashMap<>();
        sheets.put("Sallen-Key", MeasuredFilters.sallenKey());
        sheets.put("MOSFET", MeasuredFilters.mosfet());
        sheets.put("OTA", MeasuredFilters.ota());
        sheets.put("OTA et JFET", MeasuredFilters.otaWithJfet());
        sheets.put("OTA résonant", MeasuredFilters.otaResonant());
        return sheets;
    }

    private static double cutoffHz(double pitchV) {
        return 600.0 * Math.pow(2.0, pitchV);
    }

    private static Filter byPitch(Kind kind, MeasuredFilters.Response response) {
        return MeasuredFilters.formula(kind, Optional.of(JackSignal.PITCH), PITCHES_V, response, STAGE);
    }

    private static Map<String, Filter> filters() {
        Map<String, Filter> filters = new LinkedHashMap<>();
        SHEETS.forEach((name, sheet) -> filters.put(name, MeasuredFilters.filter(sheet)));
        filters.put("passe-haut", byPitch(Kind.HIGH_PASS, (v, hz) -> highPass(hz, cutoffHz(v), 1.5)));
        filters.put("passe-bande", byPitch(Kind.BAND_PASS, (v, hz) -> bandPass(hz, cutoffHz(v), 4.0)));
        filters.put("coupe-bande", MeasuredFilters.formula(Kind.BAND_STOP, Optional.of(JackSignal.CONTROL), CONTROLS_V,
                (v, hz) -> {
                    double x = hz / (200.0 * Math.pow(2.0, v));
                    return new Complex(1.0 - x * x, 0.02 * x).times(lowPass(x, 1.0, 0.7));
                }, STAGE));
        // Quatre cellules RC dans une boucle de gain 3,6 : 1 / ((1 + jx)⁴ + 3,6).
        filters.put("échelle", byPitch(Kind.LOW_PASS, (v, hz) -> {
            Complex one = new Complex(1.0, hz / cutoffHz(v));
            Complex square = one.times(one);
            Complex fourth = square.times(square);
            return new Complex(fourth.re() + 3.6, fourth.im()).inverse();
        }));
        filters.put("liaison", byPitch(Kind.LOW_PASS,
                (v, hz) -> lowPass(hz, cutoffHz(v), 3.0).times(firstHighPass(hz, 16.0))));
        return filters;
    }

    // ---- Gain -----------------------------------------------------------------------------------------------

    /** @return le plus grand écart entre la voix et des gains mesurés, en décibels, là où ils s'entendent */
    private static double worstGainDb(Filter filter, double commandV, List<Double> gains) {
        double[] response = VoiceProbe.impulseResponse(new FilterVoice(filter), commandV);
        double loudest = filter.points().stream().flatMap(point -> point.gains().stream())
                .mapToDouble(Double::doubleValue).max().orElseThrow();
        double worst = 0.0;
        for (int i = 0; i < gains.size(); i++) {
            if (gains.get(i) > COMPARED * loudest) {
                double gain = VoiceProbe.gain(response, AudioModule.responseHz(i));
                worst = Math.max(worst, Math.abs(VoiceProbe.decibels(gain / gains.get(i))));
            }
        }
        return worst;
    }

    @Test
    void theGainIsTheMeasuredOneAtEachCommand() {
        FILTERS.forEach((name, filter) -> {
            double worst = 0.0;
            for (Filter.Point point : filter.points()) {
                worst = Math.max(worst, worstGainDb(filter, point.commandV(), point.gains()));
            }
            System.out.printf("%s : %s, %.3f dB au plus aux commandes mesurées%n", name,
                    FilterFit.of(filter).model().cells(), worst);
            assertTrue(worst <= GAIN_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void betweenTwoCommandsTheVoiceStillFollowsTheCircuit() {
        SHEETS.forEach((name, sheet) -> {
            Filter filter = FILTERS.get(name);
            double worst = 0.0;
            for (int i = 0; i + 1 < filter.points().size(); i++) {
                double middleV = 0.5 * (filter.points().get(i).commandV() + filter.points().get(i + 1).commandV());
                List<Double> gains = MeasuredFilters.gainsAt(sheet, filter.command().orElseThrow(), middleV);
                worst = Math.max(worst, worstGainDb(filter, middleV, gains));
            }
            System.out.printf("%s : %.3f dB au plus entre deux commandes%n", name, worst);
            assertTrue(worst <= GAIN_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void beyondTheMeasuredCommandsTheFilterStaysAtTheLastOne() {
        Filter filter = FILTERS.get("OTA");
        assertTrue(worstGainDb(filter, 11.0, filter.points().getLast().gains()) <= GAIN_TOLERANCE_DB);
        assertTrue(worstGainDb(filter, -1.0e9, filter.points().getFirst().gains()) <= GAIN_TOLERANCE_DB);
    }

    @Test
    void aGapInTheCommandsIsBridged() {
        // Le banc saute les réglages où le filtre siffle : ici 2, 3, −3 et −2 V.
        MeasuredFilters.Response response = (v, hz) -> lowPass(hz, cutoffHz(v), 10.0);
        Filter filter = MeasuredFilters.formula(Kind.LOW_PASS, Optional.of(JackSignal.PITCH),
                new double[] {-5, -4, -1, 0, 1, 4}, response, STAGE);
        Filter whole = byPitch(Kind.LOW_PASS, response);
        for (Filter.Point point : whole.points().subList(0, 10)) {
            assertTrue(worstGainDb(filter, point.commandV(), point.gains()) <= GAIN_TOLERANCE_DB,
                    "à " + point.commandV() + " V");
        }
    }

    @Test
    void aSingleCommandMakesAFixedFilter() {
        Filter filter = MeasuredFilters.formula(Kind.LOW_PASS, Optional.of(JackSignal.CONTROL), new double[] {2.5},
                (v, hz) -> lowPass(hz, 800.0, 2.0), STAGE);
        FilterVoice voice = new FilterVoice(filter);
        assertEquals(List.of(JackSignal.AUDIO, JackSignal.CONTROL), voice.inputs());
        for (double commandV : new double[] {0.0, 2.5, 5.0}) {
            assertTrue(worstGainDb(filter, commandV, filter.points().getFirst().gains()) <= GAIN_TOLERANCE_DB);
        }
        assertEquals(List.of(JackSignal.AUDIO), new FilterVoice(FILTERS.get("Sallen-Key")).inputs());
    }

    @Test
    void aVeryNarrowResonanceIsPlayed() {
        double q = 50.0;
        Filter filter = byPitch(Kind.LOW_PASS, (v, hz) -> lowPass(hz, cutoffHz(v), q));
        for (double commandV : new double[] {-1.0, 0.0, 2.0}) {
            double[] response = VoiceProbe.impulseResponse(new FilterVoice(filter), commandV);
            assertEquals(0.0, VoiceProbe.decibels(VoiceProbe.gain(response, cutoffHz(commandV)) / q), 0.5,
                    commandV + " V");
        }
    }

    // ---- Distorsion -------------------------------------------------------------------------------------------

    /** @return le réglage où le banc a mesuré la distorsion */
    private static Filter.Point widest(Filter filter) {
        Filter.Point widest = filter.points().getFirst();
        for (Filter.Point point : filter.points()) {
            if (filter.kind() == Kind.HIGH_PASS ? point.cutoffHz() < widest.cutoffHz()
                    : point.cutoffHz() > widest.cutoffHz()) {
                widest = point;
            }
        }
        return widest;
    }

    @Test
    void theTestFrequencyIsThatOfTheBench() {
        for (Kind kind : Kind.values()) {
            for (double hz = 5.0; hz <= 8.0e4; hz *= 1.7) {
                assertEquals(MeasuredFilters.testHz(kind, hz), FilterVoice.testHz(kind, hz));
            }
        }
    }

    @Test
    void harmonicsAtFullLevelAreTheMeasuredOnes() {
        FILTERS.forEach((name, filter) -> {
            Filter.Point widest = widest(filter);
            double hz = MeasuredFilters.testHz(filter.kind(), widest.cutoffHz());
            double[] output = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(hz, Waveshaper.LEVEL_V),
                    i -> widest.commandV(), 96_000);
            double first = filter.harmonics().getFirst().level();
            double worst = 0.0;
            for (int rank = 1; rank <= filter.harmonics().size() && rank * hz < AudioModule.HIGHEST_HZ; rank++) {
                double expected = filter.harmonics().get(rank - 1).level();
                if (expected > COMPARED_HARMONIC * first) {
                    double line = VoiceProbe.line(output, 48_000, rank * hz) / Waveshaper.LEVEL_V;
                    worst = Math.max(worst, Math.abs(VoiceProbe.decibels(line / expected)));
                }
            }
            System.out.printf("%s : distorsion %.2f %% à %.0f Hz, harmoniques à %.3f dB près%n", name,
                    100.0 * AudioModule.distortion(filter.harmonics()), hz, worst);
            assertTrue(worst <= HARMONIC_TOLERANCE_DB, name + " : " + worst + " dB");
        });
    }

    @Test
    void aCrossoverStageStaysSane() {
        // Rien ou presque sous 0,6 V : 1 % de gain à petit niveau, 85 % à ±5 V.
        Filter filter = MeasuredFilters.formula(Kind.LOW_PASS, Optional.empty(), new double[] {0.0},
                (v, hz) -> lowPass(hz, 8.0e3, 0.7),
                volts -> 0.01 * volts + Math.signum(volts) * Math.max(0.0, Math.abs(volts) - 0.6));
        assertTrue(worstGainDb(filter, 0.0, filter.points().getFirst().gains()) <= GAIN_TOLERANCE_DB);
        for (double level : new double[] {0.5, 5.0, 12.0}) {
            double[] output = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(440.0, level), i -> 0.0, 48_000);
            assertTrue(VoiceProbe.peak(output, 0) <= 1.05 * level, level + " V");
        }
    }

    /** Un sinus de 15 kHz se répète tous les 16 échantillons : toute raie, repliée ou non, est un multiple de 3 kHz. */
    @Test
    void aLoudHighNoteDoesNotFoldBack() {
        double hz = 15_000.0;
        for (String name : List.of("MOSFET", "coupe-bande", "OTA et JFET")) {
            Filter filter = FILTERS.get(name);
            double folded = foldedDb(filter, hz, Waveshaper.LEVEL_V);
            // Au-delà de ±5 V, la courbe n'est plus un polynôme : ses harmoniques n'ont pas de fin. Mesuré, pas limité.
            System.out.printf("%s : sinus de 15 kHz, repliement de %.1f dB à ±5 V, %.1f dB à ±10 V%n", name, folded,
                    foldedDb(filter, hz, 2.0 * Waveshaper.LEVEL_V));
            assertTrue(folded < -90.0, name + " : " + folded + " dB");
        }
    }

    /** @return la plus forte raie audible autre que le sinus, rapportée à lui, en décibels */
    private static double foldedDb(Filter filter, double hz, double level) {
        double[] output = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(hz, level), i -> 5.0, 48_000);
        double folded = 0.0;
        for (double line = 3_000.0; line < 20_000.0; line += 3_000.0) {
            if (line != hz) {
                folded = Math.max(folded, VoiceProbe.line(output, 24_000, line));
            }
        }
        return VoiceProbe.decibels(folded / VoiceProbe.line(output, 24_000, hz));
    }

    // ---- Solidité -----------------------------------------------------------------------------------------------

    @Test
    void nothingMakesItUnstable() {
        Map<String, Filter> filters = new LinkedHashMap<>(FILTERS);
        filters.put("Q de 50", byPitch(Kind.LOW_PASS, (v, hz) -> lowPass(hz, cutoffHz(v), 50.0)));
        double[] broken = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1.0e300, -1.0e300, 5.0};
        filters.forEach((name, filter) -> {
            Random random = new Random(1);
            FilterVoice voice = new FilterVoice(filter);
            // Commande balayée à 777 Hz, puis au hasard d'un bord à l'autre, puis des valeurs impossibles partout.
            assertBounded(name, VoiceProbe.play(voice, VoiceProbe.sine(440.0, 5.0),
                    i -> 6.0 * Math.sin(2.0 * Math.PI * 777.0 * i / VoiceProbe.RATE_HZ), 96_000));
            assertBounded(name, VoiceProbe.play(voice, i -> 10.0 * random.nextGaussian(),
                    i -> random.nextBoolean() ? 5.0 : -5.0, 96_000));
            assertBounded(name, VoiceProbe.play(voice, i -> broken[random.nextInt(broken.length)],
                    i -> broken[random.nextInt(broken.length)], 96_000));
            // Et rien n'en reste : le filtre rejoue juste, une fois ses mémoires vidées.
            VoiceProbe.play(voice, i -> 0.0, i -> 5.0, 480_000);
            double[] after = VoiceProbe.play(voice, VoiceProbe.sine(1_000.0, 1.0), i -> 5.0, 48_000);
            double[] fresh = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(1_000.0, 1.0), i -> 5.0, 48_000);
            assertEquals(fresh[47_999], after[47_999], 1.0e-3, name);
        });
    }

    private static void assertBounded(String name, double[] output) {
        for (double volts : output) {
            assertTrue(Math.abs(volts) <= ModuleVoice.RAIL_V, () -> name + " : " + volts + " V");
        }
    }

    @Test
    void anImpossibleInputCountsForZero() {
        Filter filter = FILTERS.get("OTA");
        double[] broken = VoiceProbe.play(new FilterVoice(filter), i -> i % 3 == 0 ? Double.NaN : 1.0,
                i -> Double.NEGATIVE_INFINITY, 4_800);
        double[] zeros = VoiceProbe.play(new FilterVoice(filter), i -> i % 3 == 0 ? 0.0 : 1.0, i -> 0.0, 4_800);
        assertTrue(Arrays.equals(zeros, broken));
    }

    @Test
    void silenceInSilenceOut() {
        FILTERS.forEach((name, filter) -> {
            FilterVoice voice = new FilterVoice(filter);
            assertEquals(0.0, VoiceProbe.peak(VoiceProbe.play(voice, i -> 0.0, i -> 2.0, 4_800), 0), name);
            // Après un son, les mémoires s'éteignent jusqu'à zéro exactement : aucun nombre dénormal n'y reste.
            VoiceProbe.play(voice, VoiceProbe.sine(440.0, 5.0), i -> 2.0, 4_800);
            double[] tail = VoiceProbe.play(voice, i -> 0.0, i -> 2.0, 480_000);
            assertEquals(0.0, VoiceProbe.peak(tail, 479_000), name);
        });
    }

    @Test
    void inputsAreLeftAsTheyWere() {
        double[][] inputs = {new double[ModuleVoice.MAX_BLOCK], new double[ModuleVoice.MAX_BLOCK]};
        Arrays.fill(inputs[0], Double.NaN);
        Arrays.fill(inputs[1], 1.0e9);
        double[][] before = {inputs[0].clone(), inputs[1].clone()};
        double[] output = new double[ModuleVoice.MAX_BLOCK];
        new FilterVoice(FILTERS.get("MOSFET")).process(inputs, output, output.length);
        assertTrue(Arrays.deepEquals(before, inputs));
    }

    @Test
    void theBlockSizeDoesNotChangeTheSound() {
        Filter filter = FILTERS.get("MOSFET");
        double[] whole = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(440.0, 5.0), i -> 3.0, 960);
        FilterVoice voice = new FilterVoice(filter);
        double[][] inputs = new double[2][1];
        double[] one = new double[1];
        for (int i = 0; i < whole.length; i++) {
            inputs[0][0] = VoiceProbe.sine(440.0, 5.0).applyAsDouble(i);
            inputs[1][0] = 3.0;
            voice.process(inputs, one, 1);
            assertEquals(whole[i], one[0], 1.0e-12);
        }
    }

    // ---- Coût ----------------------------------------------------------------------------------------------------

    @Test
    void aFilterCostsAFractionOfACore() {
        double blockS = ModuleVoice.MAX_BLOCK / VoiceProbe.RATE_HZ;
        FILTERS.forEach((name, filter) -> {
            long startNs = VoiceProbe.cpuNs();
            FilterVoice voice = new FilterVoice(filter);
            double buildMs = 1.0e-6 * (VoiceProbe.cpuNs() - startNs);
            double[][] inputs = new double[2][ModuleVoice.MAX_BLOCK];
            double[] output = new double[ModuleVoice.MAX_BLOCK];
            double bestNs = Double.POSITIVE_INFINITY;
            int blocks = 20_000;
            for (int round = 0; round < 8; round++) { // les premiers tours laissent la JVM compiler
                long fromNs = VoiceProbe.cpuNs();
                for (int block = 0; block < blocks; block++) {
                    for (int i = 0; i < ModuleVoice.MAX_BLOCK; i++) {
                        inputs[0][i] = ((block + i) & 63) / 6.4 - 5.0;
                        inputs[1][i] = (block & 1023) / 204.8;
                    }
                    voice.process(inputs, output, ModuleVoice.MAX_BLOCK);
                }
                bestNs = Math.min(bestNs, (double) (VoiceProbe.cpuNs() - fromNs) / blocks);
            }
            double share = 1.0e-9 * bestNs / blockS;
            System.out.printf("%s : %.2f %% d'un cœur, construction en %.1f ms, retard de %.0f µs%n", name,
                    100.0 * share, buildMs, 1.0e6 * voice.delayS());
            // Visé : 0,5 %. Le test laisse une marge de dix pour une machine lente ou occupée.
            assertTrue(share < 0.05, name + " : " + share);
        });
    }
}
