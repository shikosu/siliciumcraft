package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Régulation d'une source de 800 W sous 48 V. */
class PowerLimiterTest {

    private static final double EMF_V = 48.0;
    private static final double MAX_W = 800.0;
    /** Une seconde : au-delà, le joueur verrait la tension bouger. */
    private static final int MAX_TICKS = 20;

    /** Laisse la source se régler sur une charge résistive. @return la puissance E·I, en watts */
    private static double settle(PowerLimiter limiter, double loadOhm) {
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            limiter.update(EMF_V, EMF_V / (limiter.internalOhm(EMF_V) + loadOhm));
        }
        double amps = EMF_V / (limiter.internalOhm(EMF_V) + loadOhm);
        assertFalse(limiter.update(EMF_V, amps), "la source ne se stabilise pas");
        return EMF_V * amps;
    }

    @Test
    @DisplayName("Machine de 720 W : au moins 90 % de sa puissance")
    void feedsItsRatedLoad() {
        double loadOhm = EMF_V * EMF_V / 720;
        double amps = settle(new PowerLimiter(MAX_W), loadOhm) / EMF_V;
        assertTrue(amps * amps * loadOhm >= 0.9 * 720, amps * amps * loadOhm + " W");
    }

    @Test
    @DisplayName("Surcharge et court-circuit : puissance bornée, puis retour à la normale")
    void limitsAndRecovers() {
        PowerLimiter limiter = new PowerLimiter(MAX_W);
        assertEquals(MAX_W, settle(limiter, 1.0), 0.02 * MAX_W);
        assertEquals(MAX_W, settle(limiter, 0.001), 0.02 * MAX_W);
        double normalOhm = new PowerLimiter(MAX_W).internalOhm(EMF_V);
        settle(limiter, 100.0);
        assertEquals(normalOhm, limiter.internalOhm(EMF_V), 1.0e-9);
        assertTrue(settle(limiter, 0.5) > 0);
        limiter.update(EMF_V, 0.0); // plus aucune charge
        assertEquals(normalOhm, limiter.internalOhm(EMF_V), 1.0e-9);
    }

    @Test
    @DisplayName("Deux sources en parallèle, tensions égales ou non : ni oscillation, ni dépassement")
    void parallelSourcesSettle() {
        double[] voltages = {6, 12, 24, 48};
        double[] loadsOhm = {0.001, 0.1, 0.5, 1.6, 3.2, 20};
        for (double firstV : voltages) {
            for (double secondV : voltages) {
                for (double loadOhm : loadsOhm) {
                    settleTogether(firstV, secondV, loadOhm);
                }
            }
        }
    }

    /** Les deux sources sont à un bloc de câble l'une de l'autre, calculées par le vrai solveur du réseau. */
    private static void settleTogether(double firstV, double secondV, double loadOhm) {
        PowerLimiter first = new PowerLimiter(MAX_W);
        PowerLimiter second = new PowerLimiter(MAX_W);
        String context = firstV + " V et " + secondV + " V sur " + loadOhm + " Ω";
        boolean moving = true;
        for (int tick = 0; tick <= MAX_TICKS && moving; tick++) {
            GridNetlist netlist = new GridNetlist();
            int near = netlist.addNode();
            int far = netlist.addNode();
            netlist.addLink(near, far, 0.01);
            netlist.addSource(near, firstV, first.internalOhm(firstV));
            netlist.addSource(far, secondV, second.internalOhm(secondV));
            netlist.addLoad(far, loadOhm);
            GridSolution solution = GridSolver.solve(netlist);
            double firstA = solution.sourceCurrentA(0);
            double secondA = solution.sourceCurrentA(1);
            moving = first.update(firstV, firstA) | second.update(secondV, secondA); // les deux, toujours
            if (!moving) {
                assertTrue(firstV * firstA <= 1.03 * MAX_W, context);
                assertTrue(secondV * secondA <= 1.03 * MAX_W, context);
            }
        }
        assertFalse(moving, "oscille : " + context);
    }
}
