package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Courbe C de l'IEC 60898-1, pas à pas à la cadence du jeu. */
class BreakerCurveTest {

    private static final double TICK_S = 0.05;
    private static final double RATING_A = 16.0;

    /** @return temps de déclenchement à froid en secondes, ou l'infini s'il dépasse la durée */
    private static double tripTimeS(double ratio, double durationS) {
        double amps = ratio * RATING_A;
        double heat = 0.0;
        for (long tick = 1; tick * TICK_S <= durationS; tick++) {
            heat = BreakerCurve.heatAfter(heat, amps, RATING_A, TICK_S);
            if (BreakerCurve.trips(heat, amps, RATING_A)) {
                return tick * TICK_S;
            }
        }
        return Double.POSITIVE_INFINITY;
    }

    @Test
    @DisplayName("Jamais à 1,13 In, même en dix heures")
    void neverAtNonTrippingCurrent() {
        assertEquals(Double.POSITIVE_INFINITY, tripTimeS(1.13, 36_000));
    }

    @Test
    @DisplayName("À 1,45 In avant une heure ; à 2,55 In entre 1 et 60 s")
    void thermalPoints() {
        assertTrue(tripTimeS(1.45, 3_600) < 3_600);
        double fast = tripTimeS(2.55, 100);
        assertTrue(fast >= 1 && fast <= 60, "t = " + fast + " s");
        assertEquals(19.9, fast, 0.2);
    }

    @Test
    @DisplayName("Immédiat au-delà du seuil magnétique, pas en dessous")
    void magneticTrip() {
        assertEquals(TICK_S, tripTimeS(BreakerCurve.MAGNETIC_RATIO, 1));
        assertFalse(BreakerCurve.trips(0.0, 7.4 * RATING_A, RATING_A));
        assertTrue(BreakerCurve.trips(0.0, -8 * RATING_A, RATING_A));
    }

    @Test
    @DisplayName("Au repos, le bilame refroidit jusqu'à zéro ; réarmable en une minute")
    void coolsDown() {
        double heat = BreakerCurve.TRIP_HEAT;
        int ticks = 0;
        while (heat > BreakerCurve.REARM_HEAT) {
            heat = BreakerCurve.heatAfter(heat, 0.0, RATING_A, TICK_S);
            ticks++;
        }
        assertEquals(34.6, ticks * TICK_S, 0.2);
        for (int i = 0; i < 20_000 && heat > 0; i++) {
            heat = BreakerCurve.heatAfter(heat, 0.0, RATING_A, TICK_S);
        }
        assertEquals(0.0, heat);
    }

    @Test
    @DisplayName("Un calibre 16 A protège le câble de 1,5 mm² : il déclenche avant que le câble fonde")
    void tripsBeforeTheCableMelts() {
        CableSpec cable = CableSpec.COPPER_1_5_MM2;
        for (double ratio : new double[] {1.5, 2, 3, 5, 7.4}) {
            double amps = ratio * RATING_A;
            double jouleW = cable.blockResistanceOhm() * amps * amps;
            double meltS = cable.heatLimitJ() / (jouleW - cable.coolingW());
            assertTrue(tripTimeS(ratio, 1_000) < meltS, ratio + " In : câble fondu en " + meltS + " s");
        }
    }
}
