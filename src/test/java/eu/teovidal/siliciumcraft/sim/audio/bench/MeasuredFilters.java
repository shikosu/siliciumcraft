package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Ouvre aux tests des autres paquetages les schémas et les mesures du banc. */
public final class MeasuredFilters {

    private static final double REST_TOLERANCE_V = 1.0e-6;
    private static final double MAX_REST_S = 1.0e6;

    private MeasuredFilters() {
    }

    // ---- Schémas ------------------------------------------------------------------------------------------

    public static AudioSheet sallenKey() {
        return Modules.sallenKey();
    }

    public static AudioSheet mosfet() {
        return Modules.mosfetFilter();
    }

    /** VCF à deux cellules OTA-C et suiveurs à AOP. */
    public static AudioSheet ota() {
        return OtaModulesTest.vcf();
    }

    public static AudioSheet otaWithJfet() {
        return OtaModulesTest.jfetVcf();
    }

    /** VCF à OTA dont la résonance vaut 4,5 environ. */
    public static AudioSheet otaResonant() {
        return OtaModulesTest.resonantVcf();
    }

    /** VCO à OTA et comparateur, sortie triangle, commandé en 1 V/octave. */
    public static AudioSheet otaVco() {
        return OtaModulesTest.vco();
    }

    /** VCA à OTA, source de courant commandée et suiveur. */
    public static AudioSheet otaVca() {
        return OtaModulesTest.vca();
    }

    public static AudioSheet differentialVca() {
        return Modules.differentialVca(true);
    }

    // ---- Mesures ------------------------------------------------------------------------------------------

    public static Filter filter(AudioSheet sheet) {
        return Reports.accepted(Filter.class, sheet);
    }

    public static ControlledAmplifier amplifier(AudioSheet sheet) {
        return Reports.accepted(ControlledAmplifier.class, sheet);
    }

    public static AudioModule.Oscillator oscillator(AudioSheet sheet) {
        return Reports.accepted(AudioModule.Oscillator.class, sheet);
    }

    /**
     * Calcul exact d'un montage sous ±12 V, entrées constantes, depuis la mise sous tension.
     *
     * @param inputsV  tension de chaque jack d'entrée
     * @param maxStepS pas le plus long, en secondes
     * @param rateHz   cadence des échantillons rendus
     * @return la sortie, en volts
     */
    public static double[] solve(AudioSheet sheet, Map<JackSignal, Double> inputsV, double durationS,
            double maxStepS, double rateHz) {
        TestBoard board = TestBoard.mount(sheet.design());
        List<Component> components = new ArrayList<>(board.powerUp());
        inputsV.forEach((signal, volts) -> board.setInput(components, signal, new Waveform.Constant(volts)));
        Trial trial = new Trial(board, components, 0.0, 1.0);
        while (durationS - trial.timeS() > 1.0e-9) {
            trial.step(Math.min(maxStepS, durationS - trial.timeS()));
        }
        System.out.printf("Calcul exact : %d nœuds, %d pas%n", board.nodeCount(), board.budget().steps());
        double[] samples = new double[(int) (durationS * rateHz)];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = trial.output().valueAt(i / rateHz);
        }
        return samples;
    }

    /** @return les gains du circuit à une commande que le banc n'essaie pas, mesurés comme il le fait */
    public static List<Double> gainsAt(AudioSheet sheet, JackSignal command, double commandV) {
        TestBoard board = TestBoard.mount(sheet.design());
        List<Component> components = new ArrayList<>(board.powerUp());
        board.setInput(components, command, new Waveform.Constant(commandV));
        Trial rest = new Trial(board, components, 0.0, 1.0);
        if (!rest.settle(REST_TOLERANCE_V, MAX_REST_S)) {
            throw new AssertionError("pas de repos à " + commandV + " V");
        }
        List<Component> stepped = new ArrayList<>(rest.state().components());
        board.setInput(stepped, JackSignal.AUDIO, new Waveform.Constant(SoundPathBench.STEP_V));
        Trial trial = new Trial(board, stepped, rest.state().outputV(), SoundPathBench.STEP_TOLERANCE_SCALE);
        if (!trial.settle(REST_TOLERANCE_V, MAX_REST_S)) {
            throw new AssertionError("pas de repos après l'échelon à " + commandV + " V");
        }
        return new StepResponse(trial.output(), SoundPathBench.STEP_V).gains();
    }

    /** @return la fréquence à laquelle le banc mesure la distorsion d'un filtre */
    public static double testHz(Filter.Kind kind, double cutoffHz) {
        return Distortion.testHz(kind, cutoffHz);
    }

    // ---- Filtres faits d'une formule ----------------------------------------------------------------------

    /** Nombre complexe : la réponse d'un filtre a un gain et une phase. */
    public record Complex(double re, double im) {

        public Complex times(Complex other) {
            return new Complex(re * other.re - im * other.im, re * other.im + im * other.re);
        }

        public Complex times(double factor) {
            return new Complex(factor * re, factor * im);
        }

        public Complex inverse() {
            double square = re * re + im * im;
            return new Complex(re / square, -im / square);
        }

        public double magnitude() {
            return Math.hypot(re, im);
        }

        public double angle() {
            return Math.atan2(im, re);
        }
    }

    /** @return 1 / (1 + jx), avec x = f / f_c */
    public static Complex firstLowPass(double hz, double cutoffHz) {
        return new Complex(1.0, hz / cutoffHz).inverse();
    }

    /** @return jx / (1 + jx) */
    public static Complex firstHighPass(double hz, double cutoffHz) {
        return firstLowPass(hz, cutoffHz).times(new Complex(0.0, hz / cutoffHz));
    }

    /** @return 1 / (1 + jx/Q − x²) */
    public static Complex lowPass(double hz, double cutoffHz, double q) {
        double x = hz / cutoffHz;
        return new Complex(1.0 - x * x, x / q).inverse();
    }

    /** @return (jx/Q) / (1 + jx/Q − x²) */
    public static Complex bandPass(double hz, double cutoffHz, double q) {
        return lowPass(hz, cutoffHz, q).times(new Complex(0.0, hz / cutoffHz / q));
    }

    /** @return (jx)² / (1 + jx/Q − x²) */
    public static Complex highPass(double hz, double cutoffHz, double q) {
        return lowPass(hz, cutoffHz, q).times(-Math.pow(hz / cutoffHz, 2.0));
    }

    /** Réponse d'un filtre selon la commande (V) et la fréquence (Hz). */
    @FunctionalInterface
    public interface Response {
        Complex at(double commandV, double hz);
    }

    /**
     * Le filtre que le banc aurait enregistré pour un circuit fait d'un étage qui déforme, puis d'un filtre parfait.
     *
     * @param command   vide pour un filtre fixe : {@code commandsV} n'a alors qu'une valeur
     * @param filter    réponse du filtre
     * @param stage     sortie de l'étage selon son entrée, en volts
     */
    public static Filter formula(Filter.Kind kind, Optional<JackSignal> command, double[] commandsV,
            Response filter, DoubleUnaryOperator stage) {
        double smallGain = Math.abs(stage.applyAsDouble(SoundPathBench.STEP_V) / SoundPathBench.STEP_V);
        List<Filter.Point> points = new ArrayList<>();
        Filter.Point widest = null;
        for (double commandV : commandsV) {
            DoubleUnaryOperator response = hz -> Math.max(StepResponse.FLOOR,
                    smallGain * filter.at(commandV, hz).magnitude());
            List<Double> gains = new ArrayList<>();
            for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
                gains.add(response.applyAsDouble(AudioModule.responseHz(i)));
            }
            Filter.Point point = FilterShape.measure(kind, commandV, response, gains);
            points.add(point);
            if (widest == null || (kind == Filter.Kind.HIGH_PASS ? point.cutoffHz() < widest.cutoffHz()
                    : point.cutoffHz() > widest.cutoffHz())) {
                widest = point;
            }
        }
        double testHz = Distortion.testHz(kind, widest.cutoffHz());
        double commandV = widest.commandV();
        return new Filter(kind, command, points, harmonics(stage, hz -> filter.at(commandV, hz), testHz), 0.1);
    }

    /** @return les harmoniques que le banc lirait derrière un étage sans mémoire, puis un filtre */
    public static List<AudioModule.Harmonic> harmonics(DoubleUnaryOperator stage, DoubleFunction<Complex> filter,
            double testHz) {
        List<AudioModule.Harmonic> harmonics = new ArrayList<>();
        double fundamentalRad = 0.0;
        for (int k = 1; k <= AudioModule.MAX_HARMONICS; k++) {
            Complex output = new Complex(harmonic(stage, k), 0.0).times(filter.apply(k * testHz));
            fundamentalRad = k == 1 ? output.angle() : fundamentalRad;
            harmonics.add(new AudioModule.Harmonic(output.magnitude(), AudioModule.Harmonic.wrapped(
                    k == 1 ? fundamentalRad : output.angle() - k * fundamentalRad)));
        }
        return harmonics;
    }

    /**
     * Harmonique signé d'une courbe pour l'entrée 5 V·cos θ, rapporté à 5 V.
     *
     * <pre>
     *   c_k = (2/π) · ∫ f(5·cos θ)·cos kθ dθ          de 0 à π
     * </pre>
     */
    public static double harmonic(DoubleUnaryOperator stage, int rank) {
        int steps = 20_000;
        double sum = 0.0;
        for (int i = 0; i < steps; i++) {
            double angle = Math.PI * (i + 0.5) / steps;
            sum += stage.applyAsDouble(Distortion.LEVEL_V * Math.cos(angle)) * Math.cos(rank * angle);
        }
        return 2.0 * sum / steps / Distortion.LEVEL_V;
    }
}
