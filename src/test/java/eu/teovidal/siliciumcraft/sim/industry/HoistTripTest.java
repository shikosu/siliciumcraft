package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HoistTripTest {

    private static final double TOLERANCE = 1e-9;

    /** 12 m à 4 m/s et 4 m/s² : 1 s pour accélérer, 2 s en croisière, 1 s pour freiner. */
    @Test
    void longTripReachesFullSpeed() {
        HoistTrip trip = new HoistTrip(12, 0);
        assertEquals(4.0, trip.travelS(), TOLERANCE);
        assertEquals(2.0, trip.travelledM(1), TOLERANCE);
        assertEquals(6.0, trip.travelledM(2), TOLERANCE);
        assertEquals(10.0, trip.travelledM(3), TOLERANCE);
        assertEquals(trip.travelS(), trip.durationS(), TOLERANCE);
    }

    /** 1 m : il freine à mi-chemin, après 0,5 s. */
    @Test
    void shortTripNeverReachesFullSpeed() {
        HoistTrip trip = new HoistTrip(1, 0);
        assertEquals(1.0, trip.travelS(), TOLERANCE);
        assertEquals(0.5, trip.travelledM(0.5), TOLERANCE);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, 0.3, 1, 3.99, 4, 4.01, 60})
    void theProfileIsContinuousAndNeverTooFast(double distanceM) {
        HoistTrip trip = new HoistTrip(distanceM, 2);
        double stepS = 0.01;
        double before = trip.travelledM(0);
        assertEquals(0, before, TOLERANCE);
        for (double time = stepS; time <= trip.durationS() + stepS; time += stepS) {
            double now = trip.travelledM(time);
            assertTrue(now >= before - TOLERANCE, "recul");
            assertTrue(now - before <= HoistTrip.SPEED_M_PER_S * stepS + TOLERANCE, "saut à " + time + " s");
            before = now;
        }
        assertEquals(distanceM, before, TOLERANCE);
    }

    /** La pince ne descend qu'une fois arrivée, touche le fond au moment de saisir, et finit remontée. */
    @Test
    void theHoistMovesOnlyWhenStopped() {
        HoistTrip trip = new HoistTrip(6, 1.5);
        assertEquals(0, trip.loweredM(trip.travelS()), TOLERANCE);
        assertEquals(1.5, trip.loweredM(trip.gripS()), TOLERANCE);
        assertEquals(6, trip.travelledM(trip.gripS()), TOLERANCE);
        assertEquals(0, trip.loweredM(trip.durationS()), TOLERANCE);
    }

    @Test
    void refusesNonsense() {
        assertThrows(IllegalArgumentException.class, () -> new HoistTrip(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new HoistTrip(1, Double.NaN));
    }
}
