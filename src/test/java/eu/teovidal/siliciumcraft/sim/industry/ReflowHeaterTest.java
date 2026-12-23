package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReflowHeaterTest {

    private static final double TICK_S = 0.05;
    private static final double NOMINAL_W = 600;
    /** Tolérance sur une température, en kelvins. */
    private static final double TOLERANCE_K = 1.0e-6;

    /** Un four réglé, ticks par ticks, comme en jeu. */
    private static void run(ReflowHeater heater, double powerW, double seconds) {
        for (int tick = 0; tick < Math.round(seconds / TICK_S); tick++) {
            heater.step(heater.isHeating() ? powerW : 0, TICK_S);
            heater.control(true);
        }
    }

    /** Réponse à un échelon : 63,2 % de l'écart final après une constante de temps C/G = 100 s. */
    @Test
    void heatsLikeAnRcCircuit() {
        ReflowHeater heater = new ReflowHeater();
        double tauS = ReflowHeater.CAPACITY_J_PER_K / ReflowHeater.LOSS_W_PER_K;
        assertEquals(100, tauS, 1.0e-9);
        for (int tick = 0; tick < 2_000; tick++) {
            heater.step(NOMINAL_W, TICK_S);
        }
        double finalK = NOMINAL_W / ReflowHeater.LOSS_W_PER_K;
        assertEquals(20 + finalK * (1 - Math.exp(-1)), heater.temperatureC(), TOLERANCE_K);
    }

    /** Le pas exact ne dépend pas de sa taille : un seul pas de 30 s vaut 600 ticks. */
    @Test
    void theStepIsExact() {
        ReflowHeater fine = new ReflowHeater();
        ReflowHeater coarse = new ReflowHeater();
        for (int tick = 0; tick < 600; tick++) {
            fine.step(NOMINAL_W, TICK_S);
        }
        coarse.step(NOMINAL_W, 30);
        assertEquals(coarse.temperatureC(), fine.temperatureC(), TOLERANCE_K);
    }

    @Test
    void isReadyInAboutOneMinute() {
        ReflowHeater heater = new ReflowHeater();
        heater.control(true);
        run(heater, NOMINAL_W, 45);
        assertFalse(heater.isReady(), "trop tôt : " + heater.temperatureC());
        run(heater, NOMINAL_W, 20);
        assertTrue(heater.isReady(), "trop lent : " + heater.temperatureC());
    }

    /** Le thermostat tient la température entre ses seuils, à la dérive d'un tick près. */
    @Test
    void theThermostatHoldsTheTemperature() {
        ReflowHeater heater = new ReflowHeater();
        heater.control(true);
        run(heater, NOMINAL_W, 120);
        int switches = 0;
        boolean before = heater.isHeating();
        for (int tick = 0; tick < 2_400; tick++) {
            run(heater, NOMINAL_W, TICK_S);
            assertEquals(245, heater.temperatureC(), 5.5);
            switches += heater.isHeating() == before ? 0 : 1;
            before = heater.isHeating();
        }
        assertTrue(switches >= 4 && switches < 60, switches + " commutations en 2 min");
    }

    /** Sous 24 V, une résistance de 48 V et 600 W n'en donne que le quart : 150 W, soit 145 °C au mieux. */
    @Test
    void aQuarterOfThePowerNeverMeltsSolder() {
        assertFalse(ReflowHeater.canMelt(NOMINAL_W / 4));
        assertTrue(ReflowHeater.canMelt(NOMINAL_W));
        ReflowHeater heater = new ReflowHeater();
        heater.control(true);
        run(heater, NOMINAL_W / 4, 1_000);
        assertFalse(heater.melts());
        assertEquals(145, heater.temperatureC(), 0.1);
    }

    @Test
    void restoresOnlyPossibleTemperatures() {
        ReflowHeater heater = new ReflowHeater();
        heater.restore(Double.NaN, true);
        assertEquals(ReflowHeater.AMBIENT_C, heater.temperatureC());
        heater.restore(-300, false);
        assertEquals(ReflowHeater.AMBIENT_C, heater.temperatureC());
        heater.restore(242, true);
        assertEquals(242, heater.temperatureC());
        assertTrue(heater.isHeating());
    }
}
