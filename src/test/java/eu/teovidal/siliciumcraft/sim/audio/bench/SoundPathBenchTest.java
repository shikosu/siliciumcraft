package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class SoundPathBenchTest {

    // ---- Filtres ----------------------------------------------------------------------------------------

    @Test
    void measuresAFixedSallenKey() {
        Filter filter = Reports.accepted(Filter.class, Modules.sallenKey());
        assertEquals(Filter.Kind.LOW_PASS, filter.kind());
        assertEquals(Optional.empty(), filter.command());
        Filter.Point point = filter.points().getFirst();
        // f₀ = 1/(2π·R·√(C₁·C₂)) = 1591,5 Hz et Q = √(C₁/C₂)/2 = 1.
        double f0 = 1.0 / (2.0 * Math.PI * Modules.SK_OHM
                * Math.sqrt(Modules.SK_FEEDBACK_F * Modules.SK_GROUND_F));
        // Pour Q = 1, la coupure à −3 dB est à f₀·√((1 + √5)/2) et le sommet vaut 2/√3.
        Reports.assertClose(f0 * Math.sqrt((1.0 + Math.sqrt(5.0)) / 2.0), point.cutoffHz(), 2.0e-3, "coupure");
        Reports.assertClose(2.0 / Math.sqrt(3.0), point.resonance(), 1.0e-3, "résonance");
        assertEquals(12.0, point.slopeDbPerOctave(), 0.3);
        assertEquals(1.0, point.passGain(), 1.0e-3);
        assertTrue(AudioModule.distortion(filter.harmonics()) < 1.0e-5, "AOP loin de ses butées : aucun défaut");
    }

    @Test
    void measuresAFilterWhoseCutoffFollowsTheCommand() {
        Filter filter = Reports.accepted(Filter.class, Modules.mosfetFilter());
        assertEquals(Filter.Kind.LOW_PASS, filter.kind());
        assertEquals(Optional.of(JackSignal.CONTROL), filter.command());
        assertEquals(11, filter.points().size());
        for (Filter.Point point : filter.points()) {
            if (point.commandV() >= 1.5) {
                // NMOS en régime ohmique : f_c = K·(V_G − V_th)/(2π·C), avec K = 2 mA/V² et V_th = 1 V. L'échelon de
                // 10 mV entame de 2 % la tension de grille utile quand elle ne vaut que 0,5 V.
                double expectedHz = 2.0e-3 * (point.commandV() - 1.0) / (2.0 * Math.PI * Modules.MOS_FILTER_F);
                Reports.assertClose(expectedHz, point.cutoffHz(), 2.0e-2, "coupure à " + point.commandV() + " V");
                assertEquals(1.0, point.passGain(), 1.0e-3);
            } else {
                assertEquals(Filter.Point.LOWEST_CUTOFF_HZ, point.cutoffHz(), "transistor bloqué");
            }
        }
        // ±5 V sur le canal d'un MOSFET commandé par 5 V : il se bloque à chaque crête. Un défaut, pas un refus.
        assertTrue(AudioModule.distortion(filter.harmonics()) > 0.05);
    }

    // ---- Ampli commandé -------------------------------------------------------------------------------------

    @Test
    void measuresADifferentialPairAmplifier() {
        ControlledAmplifier amplifier = Reports.accepted(ControlledAmplifier.class, Modules.differentialVca(true));
        assertEquals(ControlledAmplifier.Law.LINEAR, amplifier.law());
        double divider = Modules.VCA_BASE_OHM / (Modules.JACK_OHM + Modules.VCA_TOP_OHM + Modules.VCA_BASE_OHM);
        double loadOhm = Modules.VCA_LOAD_OHM * Modules.VCA_RF_OHM / (Modules.VCA_RA_OHM + Modules.VCA_LOAD_OHM);
        for (ControlledAmplifier.Point point : amplifier.points()) {
            // Gain = diviseur · I/(2·V_T) · charge. Tolérance de 3 % : les courants de base (β = 100) en prennent
            // un pour cent dans la paire et deux dans le miroir.
            double tailA = point.controlV() / (Modules.JACK_OHM + Modules.VCA_CONTROL_OHM);
            double expected = divider * tailA / (2.0 * Modules.THERMAL_V) * loadOhm;
            assertEquals(expected, point.gain(), Math.max(0.03 * expected, 1.0e-4), "gain à " + point.controlV() + " V");
        }
        // Paire différentielle : courant ∝ tanh(x), avec x = v_b/(2·V_T). Premiers termes en cos θ et cos 3θ :
        // h₃/h₁ = −(x²/12)·(1 − x²/2)/(1 − x²/4).
        double x = Distortion.LEVEL_V * divider / (2.0 * Modules.THERMAL_V);
        double third = -x * x / 12.0 * (1.0 - x * x / 2.0) / (1.0 - x * x / 4.0);
        AudioModule.Harmonic measured = amplifier.harmonics().get(2);
        Reports.assertClose(third, Math.cos(measured.phaseRad()) * measured.level()
                / amplifier.harmonics().getFirst().level(), 0.03, "h₃");
        assertTrue(amplifier.leak() < 1.0e-3, "fermé, il laisse passer moins de −60 dB");
    }

    @Test
    void anAmplifierThatAlsoCutsTheHighsIsStillAnAmplifier() {
        // 240 pF en contre-réaction : tout baisse au-dessus de 2 kHz, mais la commande ne déplace pas cette coupure.
        ControlledAmplifier amplifier = Reports.accepted(ControlledAmplifier.class, Modules.differentialVca(true)
                .capacitor("C8", 2.4e-10, "OUT", "M").capacitor("C9", 2.4e-10, "P", "0"));
        double hz = AudioModule.HIGHEST_HZ;
        double expected = 1.0 / Math.hypot(1.0, 2.0 * Math.PI * hz * Modules.VCA_RF_OHM * 2.4e-10);
        Reports.assertClose(expected, amplifier.response().getLast() / amplifier.response().getFirst(), 0.02, "à 20 kHz");
    }

    @Test
    void recognisesTheLawOfAnAmplifier() {
        List<ControlledAmplifier.Point> linear = new ArrayList<>();
        List<ControlledAmplifier.Point> exponential = new ArrayList<>();
        for (int i = 0; i <= 10; i++) {
            double controlV = 0.5 * i;
            linear.add(new ControlledAmplifier.Point(controlV, 1.0e-3 + 0.2 * controlV, 0.0));
            exponential.add(new ControlledAmplifier.Point(controlV, 1.0e-4 * Math.pow(10.0, 0.8 * controlV), 0.0));
        }
        assertEquals(ControlledAmplifier.Law.LINEAR, SoundPathBench.lawOf(linear));
        assertEquals(ControlledAmplifier.Law.EXPONENTIAL, SoundPathBench.lawOf(exponential));
    }

    /** Fermé jusqu'à 1,5 V, il monte ensuite tout droit : les réglages muets ne disent rien de sa loi. */
    @Test
    void anAmplifierWithAThresholdIsStillLinear() {
        List<ControlledAmplifier.Point> points = new ArrayList<>();
        for (int i = 0; i <= 10; i++) {
            double controlV = 0.5 * i;
            points.add(new ControlledAmplifier.Point(controlV, Math.max(1.0e-6, 0.3 * (controlV - 1.5)), 0.0));
        }
        assertEquals(ControlledAmplifier.Law.LINEAR, SoundPathBench.lawOf(points));
    }

    /**
     * 47 kΩ, puis 100 nF et un MOSFET en parallèle : en s'ouvrant, il baisse le gain autant qu'il relève la coupure.
     * Aucune paire de réglages n'a le même gain, et pourtant c'est la coupure que la commande déplace.
     */
    @Test
    void aFilterWhoseGainFollowsItsCutoffIsStillAFilter() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R1", 4.7e4, "IN", "C")
                .capacitor("C1", 1.0e-7, "C", "0").add("nmos", "M1", Map.of(), "G", "C", "0");
        Modules.opAmp(Modules.in(sheet, "JC", JackSignal.CONTROL, "G"), "U1", "C", "OUT", "OUT");
        Filter filter = Reports.accepted(Filter.class, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
        assertEquals(Filter.Kind.LOW_PASS, filter.kind());
        // MOSFET bloqué : 1 / (2π · 48 kΩ · 100 nF), avec le 1 kΩ du jack.
        Reports.assertClose(1.0 / (2.0 * Math.PI * 4.8e4 * 1.0e-7), filter.points().getFirst().cutoffHz(), 0.01, "coupure");
        // Gain et coupure varient en sens inverse : leur produit reste celui de l'intégrateur R1·C1.
        for (Filter.Point point : filter.points()) {
            Reports.assertClose(1.0 / (2.0 * Math.PI * 4.8e4 * 1.0e-7), point.passGain() * point.cutoffHz(), 0.02,
                    "produit gain-bande à " + point.commandV() + " V");
        }
    }

    // ---- Refus -----------------------------------------------------------------------------------------------

    @Test
    void refusesAMuteCircuit() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R1", 1.0e4, "IN", "0")
                .resistor("R2", 1.0e4, "OUT", "0");
        Reports.refused(Reason.SILENT, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
    }

    @Test
    void refusesAWire() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R1", 1.0e3, "IN", "OUT");
        List<String> values = Reports.refused(Reason.NOT_A_FILTER, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
        assertEquals("12", values.get(1));
    }

    @Test
    void refusesACommandWithoutEffect() {
        AudioSheet sheet = Modules.in(Modules.sallenKey(), "JC", JackSignal.CONTROL, "CV")
                .resistor("R9", 1.0e5, "CV", "0");
        Reports.refused(Reason.COMMAND_WITHOUT_EFFECT, sheet);
    }

    @Test
    void refusesACommandThatBarelyActs() {
        // La conductance du MOSFET s'ajoute à 1/300 Ω : le gain passe de 0,75 à 0,56, environ 3 dB.
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        Modules.in(sheet, "JC", JackSignal.CONTROL, "G").resistor("R1", 3.0e3, "OUT", "0")
                .resistor("R2", 1.0e3, "OUT", "D").add("nmos", "M1", Map.of(), "G", "D", "0")
                .resistor("R3", 1.0, "IN", "OUT");
        List<String> values = Reports.refused(Reason.COMMAND_TOO_WEAK,
                Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
        assertEquals("20", values.get(1));
    }

    @Test
    void refusesAnAmplifierThatWhistles() {
        // L'oscillateur couvre le son : l'entrée audio n'y change rien.
        AudioSheet sheet = Modules.in(new AudioSheet().oscillator(), "JA", JackSignal.AUDIO, "IN")
                .resistor("R9", 1.0e4, "IN", "0");
        Reports.refused(Reason.OSCILLATES, Modules.out(sheet, "JO", JackSignal.AUDIO, "OSC"));
    }

    @Test
    void refusesAMirrorWhoseTransistorBreaksDown() {
        // À commande nulle, l'AOP du miroir part en butée haute : 11 V en inverse sur des jonctions qui tiennent 6 V.
        List<String> values = Reports.refused(Reason.COMPONENT_BURNT, Modules.differentialVca(false));
        assertEquals("V", values.get(2));
        assertTrue(List.of("Q3", "Q4").contains(values.get(3)), values::toString);
    }
}
