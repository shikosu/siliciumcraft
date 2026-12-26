package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le passe-haut d'une courbe, comparé aux réponses exactes. */
class CurveTest {

    /** Une coupure à 10 Hz, comme au banc. */
    private static final double TAU_S = 1.0 / (2.0 * Math.PI * 10.0);
    /** La formule est exacte pour une entrée en ligne droite : seul l'arrondi reste. */
    private static final double ROUNDING_V = 1.0e-9;

    @Test
    @DisplayName("Un échelon de 1 V passe en entier, puis s'efface en e^(−t/τ)")
    void highPassesAStep() {
        Curve heard = new Curve();
        heard.add(0.0, 0.0);
        double edgeS = 1.0e-9;
        heard.addHighPassed(edgeS, 1.0, TAU_S);
        assertEquals(1.0, heard.last(), 1.0e-6, "en volts, après un front de 1 ns");
        for (int i = 1; i <= 100; i++) {
            double timeS = edgeS + i * 1.0e-3;
            heard.addHighPassed(timeS, 0.0, TAU_S);
            assertEquals(Math.exp(-(timeS - edgeS) / TAU_S), heard.last(), 1.0e-6, "à " + timeS + " s");
        }
    }

    /** y(t) = s·τ·(1 − e^(−t/τ)), quelle que soit la longueur des pas. */
    @Test
    void highPassesARampToSlopeTimesTau() {
        double slopeVPerS = 100.0;
        Curve heard = new Curve();
        heard.add(0.0, 0.0);
        double timeS = 0.0;
        for (int i = 0; timeS < 20.0 * TAU_S; i++) {
            double stepS = i % 3 == 0 ? 2.0 * TAU_S : 1.0e-4; // un pas plus long que τ aussi
            timeS += stepS;
            heard.addHighPassed(timeS, slopeVPerS * stepS, TAU_S);
            assertEquals(-slopeVPerS * TAU_S * Math.expm1(-timeS / TAU_S), heard.last(), ROUNDING_V,
                    "à " + timeS + " s");
        }
        assertEquals(slopeVPerS * TAU_S, heard.last(), 1.0e-6, "limite s·τ, en volts");
    }
}
