package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Réponse en fréquence tirée d'un seul échelon, comparée à des formules. Pas de feuille LTspice : les fonctions de
 * transfert se calculent à la main.
 */
class ResponseTest {

    private static final double RC_OHM = 1.0e4;
    private static final double RC_F = 1.0e-8;
    /** L'AOP réel a un produit gain-bande de 5,25 MHz ; la formule suppose qu'il est infini. */
    private static final double IDEAL_OP_AMP_DB = 0.03;
    /** Erreur du calcul : 0,014 dB mesurés à 20 kHz, où le gain n'est que de −44 dB ; 0,002 dB ailleurs. */
    private static final double SOLVER_DB = 0.02;

    /** @return la réponse d'un module passif ou actif à l'échelon {@code stepV}, au repos à {@code biasV} */
    private static StepResponse response(AudioSheet sheet, double biasV, double stepV, double toleranceScale) {
        TestBoard board = TestBoard.mount(sheet.design());
        List<Component> start = board.powerUp();
        board.setInput(start, JackSignal.AUDIO, new Waveform.Constant(biasV));
        Trial rest = new Trial(board, start, 0.0, 1.0);
        assertTrue(rest.settle(1.0e-6, 1.0e6));
        List<Component> stepped = new ArrayList<>(rest.components());
        board.setInput(stepped, JackSignal.AUDIO, new Waveform.Constant(biasV + stepV));
        Trial trial = new Trial(board, stepped, rest.output().last(), toleranceScale);
        assertTrue(trial.settle(1.0e-6, 1.0e6));
        return new StepResponse(trial.output(), stepV);
    }

    private static double worstErrorDb(StepResponse measured, DoubleUnaryOperator expected) {
        double worst = 0.0;
        for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
            double hz = AudioModule.responseHz(i);
            worst = Math.max(worst, Math.abs(StepResponse.decibels(measured.gain(hz) / expected.applyAsDouble(hz))));
        }
        return worst;
    }

    private static AudioSheet rc() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN")
                .resistor("R1", RC_OHM, "IN", "OUT").capacitor("C1", RC_F, "OUT", "0");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT");
    }

    /**
     * RC entre deux jacks : la source a 1 kΩ, la charge 100 kΩ.
     * H = k / √(1 + (2π·f·(R_s ∥ R_L)·C)²), avec k = R_L / (R_s + R_L).
     */
    private static double rcGain(double hz) {
        double sourceOhm = Modules.JACK_OHM + RC_OHM;
        double loadOhm = 1.0e5;
        double x = 2.0 * Math.PI * hz * sourceOhm * loadOhm / (sourceOhm + loadOhm) * RC_F;
        return loadOhm / (sourceOhm + loadOhm) / Math.sqrt(1.0 + x * x);
    }

    /** Sallen-Key à gain unité : H = 1 / (1 − ω²·R²·C₁·C₂ + jω·2R·C₂). */
    private static double sallenKeyGain(double hz) {
        double w = 2.0 * Math.PI * hz;
        double real = 1.0 - w * w * Modules.SK_OHM * Modules.SK_OHM * Modules.SK_FEEDBACK_F * Modules.SK_GROUND_F;
        double imaginary = w * 2.0 * Modules.SK_OHM * Modules.SK_GROUND_F;
        return 1.0 / Math.hypot(real, imaginary);
    }

    @Test
    void aPassiveRcMatchesTheFormulaOverTheWholeBand() {
        // Les 1 GΩ d'isolement de la carte changent le gain de 1e-5 ; le reste est l'erreur du calcul.
        double errorDb = worstErrorDb(response(rc(), 0.0, SoundPathBench.STEP_V, SoundPathBench.STEP_TOLERANCE_SCALE),
                ResponseTest::rcGain);
        assertTrue(errorDb < 0.005, "erreur " + errorDb + " dB");
    }

    @Test
    void aSallenKeyMatchesTheFormulaDownToMinus44Decibels() {
        double errorDb = worstErrorDb(response(Modules.sallenKey(), 0.0, SoundPathBench.STEP_V,
                SoundPathBench.STEP_TOLERANCE_SCALE), ResponseTest::sallenKeyGain);
        assertTrue(errorDb < IDEAL_OP_AMP_DB, "erreur " + errorDb + " dB");
    }

    @Test
    void theSolverErrorIsConverged() {
        StepResponse used = response(Modules.sallenKey(), 0.0, SoundPathBench.STEP_V,
                SoundPathBench.STEP_TOLERANCE_SCALE);
        StepResponse finer = response(Modules.sallenKey(), 0.0, SoundPathBench.STEP_V,
                SoundPathBench.STEP_TOLERANCE_SCALE / 10.0);
        double errorDb = worstErrorDb(used, finer::gain);
        assertTrue(errorDb < SOLVER_DB, "erreur " + errorDb + " dB");
    }

    @Test
    void theStepIsBigEnoughForTheSolverAndSmallEnoughToStayLinear() {
        // Circuit linéaire : un échelon cent fois plus grand donne la même réponse.
        StepResponse small = response(Modules.sallenKey(), 0.0, SoundPathBench.STEP_V,
                SoundPathBench.STEP_TOLERANCE_SCALE);
        StepResponse big = response(Modules.sallenKey(), 0.0, 1.0, SoundPathBench.STEP_TOLERANCE_SCALE);
        assertTrue(worstErrorDb(small, big::gain) < SOLVER_DB);

        // Diode polarisée par 1 V : elle courbe, mais des échelons opposés s'accordent à 1 % (0,09 dB).
        AudioSheet diode = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN")
                .add("diode", "D1", Map.of(), "IN", "OUT").resistor("R1", 1.0e4, "OUT", "0");
        Modules.out(diode, "JO", JackSignal.AUDIO, "OUT");
        StepResponse up = response(diode, 1.0, SoundPathBench.STEP_V, SoundPathBench.STEP_TOLERANCE_SCALE);
        StepResponse down = response(diode, 1.0, -SoundPathBench.STEP_V, SoundPathBench.STEP_TOLERANCE_SCALE);
        assertTrue(worstErrorDb(up, down::gain) < 0.09);
    }

    // ---- Lecture d'une réponse, sur des formules -------------------------------------------------------------

    private static AudioModule.Filter.Point measure(Kind expected, DoubleUnaryOperator gain) {
        List<Double> gains = new ArrayList<>();
        for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
            gains.add(gain.applyAsDouble(AudioModule.responseHz(i)));
        }
        assertEquals(expected, FilterShape.kindOf(List.of(gains)));
        return FilterShape.measure(expected, 0.0, gain, gains);
    }

    @Test
    void readsAFirstOrderLowPass() {
        AudioModule.Filter.Point point = measure(Kind.LOW_PASS, hz -> 2.0 / Math.hypot(1.0, hz / 1.0e3));
        // À 5 Hz, le gain vaut déjà 1,25e-5 de moins que 2 : la coupure lue s'en ressent à peine.
        Reports.assertClose(1.0e3, point.cutoffHz(), 1.0e-4, "coupure");
        Reports.assertClose(2.0, point.passGain(), 1.0e-4, "gain");
        assertEquals(1.0, point.resonance(), 1.0e-4);
        // Entre 4 et 8 fois la coupure : 10·log(65/17) = 5,82 dB, bientôt 6.
        assertEquals(10.0 * Math.log10(65.0 / 17.0), point.slopeDbPerOctave(), 0.01);
    }

    @Test
    void readsAFirstOrderHighPass() {
        AudioModule.Filter.Point point = measure(Kind.HIGH_PASS, hz -> 1.0 / Math.hypot(1.0, 1.0e3 / hz));
        Reports.assertClose(1.0e3, point.cutoffHz(), 1.0e-3, "coupure");
        assertEquals(10.0 * Math.log10(65.0 / 17.0), point.slopeDbPerOctave(), 0.01);
    }

    @Test
    void readsTheResonanceOfASecondOrderLowPass() {
        double q = 10.0;
        AudioModule.Filter.Point point = measure(Kind.LOW_PASS,
                hz -> 1.0 / Math.hypot(1.0 - Math.pow(hz / 500.0, 2.0), hz / 500.0 / q));
        // Sommet d'un second ordre : Q / √(1 − 1/(4Q²)). Le gain de référence, lu à 20 Hz, est déjà (20/500)² = 0,16 %
        // au-dessus du continu.
        Reports.assertClose(q / Math.sqrt(1.0 - 1.0 / (4.0 * q * q)), point.resonance(), 2.0e-3, "résonance");
    }

    @Test
    void readsTheQualityFactorOfBandFilters() {
        double q = 5.0;
        DoubleUnaryOperator detuning = hz -> q * (hz / 1.0e3 - 1.0e3 / hz);
        AudioModule.Filter.Point pass = measure(Kind.BAND_PASS, hz -> 1.0 / Math.hypot(1.0, detuning.applyAsDouble(hz)));
        Reports.assertClose(1.0e3, pass.cutoffHz(), 1.0e-3, "centre");
        Reports.assertClose(q, pass.resonance(), 1.0e-3, "Q");

        double wide = 0.5; // assez large pour que le creux touche deux points d'un tiers d'octave
        DoubleUnaryOperator far = hz -> wide * (hz / 1.0e3 - 1.0e3 / hz);
        AudioModule.Filter.Point stop = measure(Kind.BAND_STOP,
                hz -> Math.max(1.0e-3, Math.abs(far.applyAsDouble(hz)) / Math.hypot(1.0, far.applyAsDouble(hz))));
        Reports.assertClose(1.0e3, stop.cutoffHz(), 1.0e-2, "centre");
        Reports.assertClose(wide, stop.resonance(), 2.0e-2, "Q");
    }
}
