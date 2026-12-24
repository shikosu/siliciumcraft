package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Filtres très résonants : stables mais lents à se taire, ils ne sont pas des siffleurs. */
class ResonanceTest {

    private static final double CENTER_HZ = 1.0e3;
    private static final double HENRYS = 0.1;

    /** Passe-bas R-L-C entre deux suiveurs : Q = √(L/C) / R. */
    private static AudioSheet rlc(double q) {
        double pulsation = 2.0 * Math.PI * CENTER_HZ;
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN")
                .resistor("R1", pulsation * HENRYS / q, "BUF", "A").add("inductor", "L1", Map.of("henrys", HENRYS), "A", "C")
                .capacitor("C1", 1.0 / (pulsation * pulsation * HENRYS), "C", "0");
        Modules.opAmp(sheet, "U1", "IN", "BUF", "BUF");
        return Modules.out(Modules.opAmp(sheet, "U2", "C", "OUT", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    /**
     * Le calcul s'arrête après quelques dizaines de périodes, la résonance dure des centaines. Le premier suiveur a
     * environ 0,02 Ω de sortie : à Q = 300, R1 ne vaut que 2,1 Ω, et il en manque 1 %.
     */
    @Test
    void measuresAResonanceOfThreeHundred() {
        for (double q : new double[] {50.0, 300.0}) {
            Filter filter = Reports.accepted(Filter.class, rlc(q));
            assertEquals(Filter.Kind.LOW_PASS, filter.kind());
            double followerOhm = 0.021;
            double expected = 2.0 * Math.PI * CENTER_HZ * HENRYS / (2.0 * Math.PI * CENTER_HZ * HENRYS / q + followerOhm);
            Reports.assertClose(expected, filter.points().getFirst().resonance(), 1.0e-3, "résonance à Q = " + q);
            // Le circuit est linéaire : une distorsion serait la résonance réveillée par la mise en route du sinus.
            assertTrue(AudioModule.distortion(filter.harmonics()) < 1.0e-4, () -> "distorsion : " + filter.harmonics());
        }
    }

    /** Le prolongement seul, sur une courbe exacte : aucun solveur, donc aucune autre erreur. */
    @Test
    void theContinuedTailGivesTheExactGain() {
        double q = 300.0;
        double pulsation = 2.0 * Math.PI * CENTER_HZ;
        double damping = pulsation / (2.0 * q);
        double beta = Math.sqrt(pulsation * pulsation - damping * damping);
        Curve curve = new Curve();
        for (int i = 0; i <= 40 * 900; i++) { // 40 périodes, au pas du solveur
            double t = i / (900.0 * CENTER_HZ);
            curve.add(t, 1.0 - Math.exp(-damping * t) * (Math.cos(beta * t) + damping / beta * Math.sin(beta * t)));
        }
        Ringing tail = Ringing.find(curve).orElseThrow();
        assertTrue(tail.isFading());
        assertFalse(tail.isSustained());
        Reports.assertClose(damping, tail.dampingPerS(), 1.0e-4, "amortissement");
        StepResponse response = new StepResponse(curve, 1.0, Optional.of(tail));
        for (double ratio : new double[] {0.1, 0.9, 0.99, 1.0, 1.01, 1.1, 5.0}) {
            double expected = 1.0 / Math.hypot(1.0 - ratio * ratio, ratio / q);
            Reports.assertClose(expected, response.gain(ratio * CENTER_HZ), 1.0e-3, "gain à " + ratio + " f0");
        }
    }

    /** Une sinusoïde qui ne faiblit pas n'est pas une résonance. */
    @Test
    void aSteadySineIsAWhistle() {
        Curve curve = new Curve();
        for (int i = 0; i <= 40 * 200; i++) {
            curve.add(i / (200.0 * CENTER_HZ), Math.sin(2.0 * Math.PI * i / 200.0));
        }
        assertTrue(Ringing.find(curve).orElseThrow().isSustained());
    }

    /**
     * Le filtre à MOSFET, auquel se mélange un oscillateur que la même commande arrête à 2 V, en court-circuitant son
     * condensateur. Il siffle aux quatre premiers réglages, et ne doit pas être refusé pour cela.
     */
    @Test
    void aFilterThatWhistlesAtSomeSettingsIsMeasuredAtTheOthers() {
        AudioSheet sheet = Modules.in(new AudioSheet().oscillator(), "JA", JackSignal.AUDIO, "IN")
                .add("diode", "D2", Map.of(), "N", "STOP").add("nmos", "M2", Map.of(), "G", "STOP", "0").add("nmos", "M1", Map.of(), "G", "BUF", "C")
                .capacitor("C2", Modules.MOS_FILTER_F, "C", "0").resistor("R8", 1.0e3, "LP", "OUT").resistor("R9", 1.0e5, "OSC", "OUT");
        Modules.in(sheet, "JC", JackSignal.CONTROL, "G");
        Modules.opAmp(sheet, "U2", "IN", "BUF", "BUF");
        Modules.opAmp(sheet, "U3", "C", "LP", "LP");
        Filter filter = Reports.accepted(Filter.class, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
        List<Double> commands = filter.points().stream().map(Filter.Point::commandV).toList();
        assertEquals(List.of(2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0), commands);
    }
}
