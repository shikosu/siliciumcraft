package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests des sources variables, dont le redresseur à diode de la phase 0. */
class WaveformTest {

    private static final double TOLERANCE_V = 1.0e-9;
    private static final double TOLERANCE_S = 1.0e-9;

    @Test
    @DisplayName("Sinus 50 Hz : 0, crête, 0, -crête à chaque quart de période")
    void sineQuarterPeriods() {
        Waveform sine = new Waveform.Sine(1.0, 10.0, 50.0); // période 20 ms

        assertEquals(1.0, sine.voltsAt(0.0), TOLERANCE_V);
        assertEquals(11.0, sine.voltsAt(5.0e-3), TOLERANCE_V);
        assertEquals(1.0, sine.voltsAt(10.0e-3), TOLERANCE_V);
        assertEquals(-9.0, sine.voltsAt(15.0e-3), TOLERANCE_V);
    }

    @Test
    @DisplayName("Impulsion : retard, milieu des fronts, paliers, puis répétition")
    void pulseShape() {
        // Bas 1 V, haut 5 V, retard 2 s, montée 2 s, descente 4 s, palier 3 s, période 10 s.
        Waveform pulse = new Waveform.Pulse(1.0, 5.0, 2.0, 2.0, 4.0, 3.0, 10.0);

        assertEquals(1.0, pulse.voltsAt(0.0), TOLERANCE_V, "pendant le retard");
        assertEquals(3.0, pulse.voltsAt(3.0), TOLERANCE_V, "milieu de la montée");
        assertEquals(5.0, pulse.voltsAt(5.0), TOLERANCE_V, "palier haut");
        assertEquals(3.0, pulse.voltsAt(9.0), TOLERANCE_V, "milieu de la descente");
        assertEquals(1.0, pulse.voltsAt(11.5), TOLERANCE_V, "palier bas");
        assertEquals(3.0, pulse.voltsAt(13.0), TOLERANCE_V, "2e période, milieu de la montée");
    }

    @Test
    @DisplayName("Prochain coin d'une impulsion : retard, montée, palier, descente, période suivante")
    void pulseCorners() {
        Waveform pulse = new Waveform.Pulse(1.0, 5.0, 2.0, 2.0, 4.0, 3.0, 10.0); // coins à 2, 4, 7, 11, 12, 14…

        assertEquals(2.0, pulse.nextCornerS(0.0), TOLERANCE_S);
        assertEquals(2.0, pulse.nextCornerS(2.0), TOLERANCE_S, "un coin atteint n'est plus à venir");
        assertEquals(1.0, pulse.nextCornerS(6.0), TOLERANCE_S);
        assertEquals(4.0, pulse.nextCornerS(7.0), TOLERANCE_S);
        assertEquals(1.0, pulse.nextCornerS(11.0), TOLERANCE_S);
        assertEquals(2.0, pulse.nextCornerS(12.0), TOLERANCE_S, "2e période");
        assertEquals(2.0, pulse.nextCornerS(Math.nextDown(12.0)), TOLERANCE_S, "à un arrondi près, il est atteint");
        assertEquals(Double.POSITIVE_INFINITY, new Waveform.Sine(0.0, 1.0, 50.0).nextCornerS(0.0));
    }

    @Test
    @DisplayName("Paramètres invalides : IllegalArgumentException")
    void invalidParametersAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Waveform.Constant(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new Waveform.Sine(0.0, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new Waveform.Pulse(0.0, 5.0, 0.0, 1.0, 1.0, 1.0, 2.0)); // période trop courte
    }

    @Test
    @DisplayName("Redresseur simple alternance 12 V crête, 50 Hz, 1 kΩ")
    void halfWaveRectifier() {
        final double DT_S = 10.0e-6;
        final int STEPS = 2_000; // une période de 20 ms

        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, new Waveform.Sine(0.0, 12.0, 50.0)));
        circuit.add(new Diode(in, out, 2.52e-9, 1.752));
        circuit.add(new Resistor(out, Node.GROUND, 1_000.0));
        TransientSolver solver = new TransientSolver(circuit, DT_S);

        double peakV = Double.NEGATIVE_INFINITY;
        double lowestV = Double.POSITIVE_INFINITY;
        for (int n = 0; n < STEPS; n++) {
            double outV = solver.step().voltage(out);
            peakV = Math.max(peakV, outV);
            lowestV = Math.min(lowestV, outV);
        }

        // Crête : 12 V moins V_D. À 11,3 mA, V_D = 45,29 mV × ln(11,3 mA / 2,52 nA) ≈ 0,694 V.
        assertEquals(12.0 - 0.694, peakV, 0.005, "crête redressée");
        // Alternance négative bloquée : fuite de quelques nA dans 1 kΩ, soit quelques µV.
        assertTrue(lowestV > -20.0e-6, "minimum = " + lowestV + " V");
    }

    @Test
    @DisplayName("Impulsion : la période peut valoir exactement la somme des durées")
    void pulseMayFillItsWholePeriod() {
        // En double, 0,1 + 0,1 + 0,1 vaut 0,30000000000000004.
        Waveform pulse = new Waveform.Pulse(0.0, 5.0, 0.0, 0.1, 0.1, 0.1, 0.3);

        assertEquals(5.0, pulse.voltsAt(0.15), 1.0e-12);
        assertThrows(IllegalArgumentException.class,
                () -> new Waveform.Pulse(0.0, 5.0, 0.0, 0.1, 0.1, 0.1, 0.299));
    }
}
