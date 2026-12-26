package eu.teovidal.siliciumcraft.sim.audio.engine;

import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.firstHighPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.firstLowPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.highPass;
import static eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.lowPass;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class FilterFitTest {

    private static final double[] PITCHES_V = {-5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5};

    private static FilterFit fit(Kind kind, MeasuredFilters.Response response) {
        return FilterFit.of(MeasuredFilters.formula(kind, Optional.of(JackSignal.PITCH), PITCHES_V, response, v -> v));
    }

    private static List<Double> gains(DoubleUnaryOperator gain) {
        List<Double> gains = new ArrayList<>();
        for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
            gains.add(gain.applyAsDouble(AudioModule.responseHz(i)));
        }
        return gains;
    }

    @Test
    void findsTheCellsOfAKnownFilter() {
        FilterFit fit = fit(Kind.LOW_PASS,
                (pitch, hz) -> lowPass(hz, 600.0 * Math.pow(2.0, pitch), 3.0).times(firstHighPass(hz, 16.0)).times(0.8));
        assertEquals(List.of(CellShape.LOW_2, CellShape.HIGH_1), fit.model().cells());
        for (int i = 0; i < PITCHES_V.length; i++) {
            double[] found = new double[4];
            for (int k = 0; k < found.length; k++) {
                found[k] = Math.exp(fit.parameters()[i][k]);
            }
            double[] expected = {0.8, 600.0 * Math.pow(2.0, PITCHES_V[i]), 3.0, 16.0};
            for (int k = 0; k < found.length; k++) {
                assertEquals(1.0, found[k] / expected[k], 1.0e-2, "réglage " + k + " à " + PITCHES_V[i] + " V");
            }
        }
    }

    @Test
    void keepsTheSmallestOrderThatFits() {
        DoubleUnaryOperator cutoff = pitch -> 600.0 * Math.pow(2.0, pitch);
        assertEquals(List.of(CellShape.LOW_1),
                fit(Kind.LOW_PASS, (v, hz) -> firstLowPass(hz, cutoff.applyAsDouble(v))).model().cells());
        assertEquals(List.of(CellShape.HIGH_2),
                fit(Kind.HIGH_PASS, (v, hz) -> highPass(hz, cutoff.applyAsDouble(v), 1.5)).model().cells());
        assertEquals(List.of(CellShape.LOW_2, CellShape.LOW_2), fit(Kind.LOW_PASS,
                (v, hz) -> lowPass(hz, cutoff.applyAsDouble(v), 0.541)
                        .times(lowPass(hz, cutoff.applyAsDouble(v), 1.307))).model().cells());
    }

    @Test
    void aNarrowResonanceBetweenTwoMeasuredFrequenciesIsNotLost() {
        double cutoffHz = 700.0; // entre 632 et 796 Hz
        FilterFit fit = fit(Kind.LOW_PASS, (pitch, hz) -> lowPass(hz, cutoffHz * Math.pow(2.0, pitch), 50.0));
        assertEquals(50.0, fit.gain(5, cutoffHz), 0.5);
    }

    /** À 1 % près, les 31 gains ne disent plus la hauteur d'une résonance étroite : le sommet lu par le banc, si. */
    @Test
    void theMeasuredPeakSettlesANarrowResonance() {
        double q = 30.0;
        Random random = new Random(2);
        Filter clean = MeasuredFilters.formula(Kind.LOW_PASS, Optional.of(JackSignal.PITCH), PITCHES_V,
                (pitch, hz) -> lowPass(hz, 700.0 * Math.pow(2.0, pitch), q), v -> v);
        List<Filter.Point> points = clean.points().stream().map(point -> new Filter.Point(point.commandV(),
                point.cutoffHz(), point.passGain(), point.resonance(), point.slopeDbPerOctave(),
                point.gains().stream().map(gain -> gain * (1.0 + 0.01 * random.nextGaussian())).toList())).toList();
        FilterFit fit = FilterFit.of(new Filter(clean.kind(), clean.command(), points, clean.harmonics(), 0.0));
        double worstDb = 0.0;
        for (int i = 2; i < 9; i++) { // sommets de 88 Hz à 5,6 kHz, dans la bande mesurée
            double peak = 0.0;
            for (double hz = 650.0; hz < 750.0; hz += 0.5) {
                peak = Math.max(peak, fit.gain(i, hz * Math.pow(2.0, PITCHES_V[i])));
            }
            worstDb = Math.max(worstDb, Math.abs(VoiceProbe.decibels(peak / q)));
        }
        System.out.println("sommet d'une résonance de " + q + " : " + worstDb + " dB au plus");
        assertTrue(worstDb < 0.5, worstDb + " dB");
    }

    /** Le travail est compté en évaluations : même résultat, et même refus d'insister, sur toutes les machines. */
    @Test
    void theWorkOnAForgedSheetIsCapped() {
        int most = 0;
        for (int seed = 0; seed < 8; seed++) {
            Random random = new Random(seed);
            Kind kind = Kind.values()[seed % Kind.values().length];
            List<Filter.Point> points = new ArrayList<>();
            for (int command = 0; command < AudioModule.MAX_COMMANDS; command++) {
                double q = Math.pow(100.0, random.nextDouble());
                points.add(new Filter.Point(command, 20.0 * Math.pow(1.0e3, random.nextDouble()), 1.0, q, 12.0,
                        gains(hz -> Math.pow(10.0, 3.0 * random.nextDouble() - 2.0))));
            }
            Filter forged = new Filter(kind, Optional.of(JackSignal.PITCH), points,
                    List.of(new AudioModule.Harmonic(1.0, 0.0)), 0.0);
            ResponseFit.Budget budget = new ResponseFit.Budget();
            FilterFit fit = FilterFit.of(forged, budget);
            assertEquals(points.size(), fit.parameters().length);
            assertTrue(Double.isFinite(fit.worstDb()));
            most = Math.max(most, budget.spent());
        }
        System.out.println("évaluations pour la pire fiche forgée : " + most);
        assertTrue(most > 45_000, "ces fiches n'atteignent pas le plafond");
        assertTrue(most < 51_000, most + " évaluations");

        ResponseFit.Budget real = new ResponseFit.Budget();
        FilterFit.of(MeasuredFilters.filter(MeasuredFilters.otaWithJfet()), real);
        System.out.println("évaluations pour le VCF à JFET : " + real.spent());
        assertTrue(real.spent() < 25_000, real.spent() + " évaluations");
    }

    @Test
    void anAmplifierResponseIsAlmostFlat() {
        ResponseFilter flat = new ResponseFilter(
                MeasuredFilters.amplifier(MeasuredFilters.differentialVca()).response(), 1.0e3);
        assertEquals(1.0, flat.behind().gain(20), 1.0e-3); // 20 kHz

        DoubleUnaryOperator coupled = hz -> 3.0 * hz / Math.hypot(hz, 16.0) / Math.hypot(1.0, hz / 1.0e4);
        ResponseFilter filter = new ResponseFilter(gains(coupled), 1.0e3);
        // Joue une impulsion d'un volt à 96 kHz : la somme donne le gain numérique, et non celui du modèle.
        double[] response = new double[96_000];
        double[] block = new double[2 * ModuleVoice.MAX_BLOCK];
        for (int from = 0; from < response.length; from += block.length) {
            Arrays.fill(block, 0.0);
            block[0] = from == 0 ? 1.0 : 0.0;
            filter.process(block, ModuleVoice.MAX_BLOCK);
            System.arraycopy(block, 0, response, from, block.length);
        }
        for (double hz : new double[] {20.0, 100.0, 1.0e3, 1.0e4, 2.0e4}) {
            double re = 0.0;
            double im = 0.0;
            for (int i = 0; i < response.length; i++) {
                re += response[i] * Math.cos(2.0 * Math.PI * hz * i / CellTable.CELL_RATE_HZ);
                im += response[i] * Math.sin(2.0 * Math.PI * hz * i / CellTable.CELL_RATE_HZ);
            }
            double expected = coupled.applyAsDouble(hz) / coupled.applyAsDouble(1.0e3);
            assertEquals(0.0, VoiceProbe.decibels(Math.hypot(re, im) / expected), 0.05, hz + " Hz");
            if (hz >= 1.0e3) {
                assertEquals(0.0, VoiceProbe.decibels(filter.behind().gain((int) (hz / 1.0e3)) / expected), 0.02,
                        hz + " Hz, modèle");
            }
        }
    }

    @Test
    void theFrequencyFollowsTheLawOfTheCircuit() {
        // MOSFET : tant de hertz par volt. Exponentiel : tant d'octaves par volt.
        FilterFit linear = fit(Kind.LOW_PASS, (v, hz) -> firstLowPass(hz, 1.0e3 * (v + 5.5)));
        assertEquals(1.0e3 * 6.0, Math.exp(new CommandLaw(linear).parametersAt(0.5)[1]), 1.0);
        FilterFit exponential = fit(Kind.LOW_PASS, (v, hz) -> firstLowPass(hz, 600.0 * Math.pow(2.0, v)));
        assertEquals(600.0 * Math.sqrt(2.0), Math.exp(new CommandLaw(exponential).parametersAt(0.5)[1]), 1.0);
    }

    @Test
    void aDamagedSheetNeverFails() {
        Random random = new Random(1);
        List<List<Double>> damaged = List.of(Collections.nCopies(31, 0.0), Collections.nCopies(31, Double.NaN),
                Collections.nCopies(31, Double.POSITIVE_INFINITY), Collections.nCopies(31, -1.0),
                gains(hz -> random.nextDouble() * 1.0e3), gains(hz -> hz < 500.0 ? 1.0e-300 : 1.0e300));
        // Les commandes d'un module montent forcément : voici les suites les plus tordues qu'il accepte encore.
        double[][] commands = {{Double.NaN}, {Double.NEGATIVE_INFINITY, 1.0, Double.POSITIVE_INFINITY},
                {-1.0, 1.0, 2.0}, {0.0, 1.0, Math.nextUp(1.0)}, {-1.0e308, 1.0e308}};
        for (Kind kind : Kind.values()) {
            for (List<Double> gains : damaged) {
                for (double odd : new double[] {0.0, Double.NaN, Double.POSITIVE_INFINITY, -1.0}) {
                    for (double[] rising : commands) {
                        List<Filter.Point> points = new ArrayList<>();
                        for (double commandV : rising) {
                            points.add(points.size() < 2 ? new Filter.Point(commandV, odd, odd, odd, odd, gains)
                                    : new Filter.Point(commandV, 1.0e3, 1.0, 1.0, 1.0, gains));
                        }
                        // Un niveau d'harmonique ne peut être ni négatif ni NaN : le record les refuse.
                        Filter filter = new Filter(kind, Optional.of(JackSignal.CONTROL), points,
                                List.of(new AudioModule.Harmonic(odd >= 0.0 ? odd : 1.0e300, 3.0)), 0.0);
                        double[] output = VoiceProbe.play(new FilterVoice(filter), VoiceProbe.sine(440.0, 5.0),
                                i -> i * 1.0e-3, 4_800);
                        for (double volts : output) {
                            assertTrue(Math.abs(volts) <= ModuleVoice.RAIL_V, () -> filter + " : " + volts);
                        }
                    }
                }
            }
        }
    }

    @Test
    void tellsWhichPolynomialsItsCellsHave() {
        // u = f² = 100² : |H|² d'un passe-bas de coupure 100 Hz et Q = 2 vaut 4, celui d'un premier ordre 1/2.
        double logHz = Math.log(100.0);
        ResponseModel second = new ResponseModel(List.of(CellShape.LOW_2));
        ResponseModel first = new ResponseModel(List.of(CellShape.LOW_1));
        assertArrayEquals(new double[] {2.0, Math.sqrt(0.5)}, new double[] {
                second.gain(new double[] {0.0, logHz, Math.log(2.0)}, 100.0),
                first.gain(new double[] {0.0, logHz}, 100.0)}, 1.0e-12);
    }
}
