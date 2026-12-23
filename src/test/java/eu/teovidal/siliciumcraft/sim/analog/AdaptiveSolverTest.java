package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Pas adaptatif : précision contre la solution exacte ou un pas fixe très fin, et nombre de pas. */
class AdaptiveSolverTest {

    private static final double TICK_S = 0.05;

    /** Avance jusqu'à {@code durationS}. */
    private static void run(AdaptiveSolver solver, AdaptiveSolver.StepResult result, double durationS) {
        double doneS = 0.0;
        while (durationS - doneS > durationS * 1.0e-9) {
            doneS += solver.step(durationS - doneS, result);
        }
    }

    @Test
    @DisplayName("RC : à moins de 1 % de la solution exacte pendant toute la charge, en moins de 300 résolutions")
    void chargesACapacitor() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0));
        circuit.add(new Resistor(in, out, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6)); // τ = 1 ms
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        for (int i = 1; i <= 40; i++) {
            run(solver, result, 2.5e-4); // un point tous les τ/4
            double exactV = 5.0 * -Math.expm1(-i * 0.25);
            assertEquals(exactV, result.solution().voltage(out), 0.01 * 5.0, "à " + i + " × τ/4");
        }
        assertTrue(result.attempts() < 300, result.attempts() + " résolutions");
    }

    @Test
    @DisplayName("Au repos, un tick entier ne coûte qu'une résolution")
    void restsInOneStep() {
        Circuit circuit = new Circuit();
        Node out = circuit.addNode();
        circuit.add(new Resistor(out, Node.GROUND, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, TICK_S);
        assertEquals(1, result.attempts());
        assertEquals(0.0, solver.lastChange());
    }

    @Test
    @DisplayName("RL : courant d'une bobine à moins de 1 % de la solution exacte")
    void energizesAnInductor() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node mid = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0));
        circuit.add(new Resistor(in, mid, 100.0));
        circuit.add(new Inductor(mid, Node.GROUND, 0.1)); // τ = 1 ms, I finale = 50 mA
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, 1.0e-3);
        double currentA = ((Inductor) solver.components().get(2)).currentA();
        assertEquals(0.05 * -Math.expm1(-1.0), currentA, 0.05 * 0.01);
    }

    @Test
    @DisplayName("Inverseur CMOS chargé : même descente qu'un pas fixe 100 fois plus fin que τ, à 1 %")
    void matchesAFineFixedStepOnACmosEdge() {
        MosfetModel n = new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
        MosfetModel p = new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);
        double loadF = 1.0e-10;
        Circuit circuit = new Circuit();
        Node vcc = circuit.addNode();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(vcc, Node.GROUND, 5.0));
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0)); // l'entrée vient de passer à 1
        circuit.add(new Mosfet(in, out, vcc, p));
        circuit.add(new Mosfet(in, out, Node.GROUND, n));
        circuit.add(new Capacitor(out, Node.GROUND, loadF, 5.0));

        double sampleS = 1.0e-8;
        TransientSolver reference = new TransientSolver(circuit, sampleS / 1_000.0);
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        for (int sample = 1; sample <= 20; sample++) {
            Solution expected = null;
            for (int i = 0; i < 1_000; i++) {
                expected = reference.step();
            }
            run(solver, result, sampleS);
            assertEquals(expected.voltage(out), result.solution().voltage(out), 0.01 * 5.0,
                    "à " + sample + " × 10 ns");
        }
        // Puis un tick entier : le pas repart de quelques nanosecondes et s'allonge jusqu'à 50 ms.
        long before = result.attempts();
        run(solver, result, TICK_S);
        assertTrue(result.attempts() - before < 200, (result.attempts() - before) + " résolutions");
        assertEquals(0.0, result.solution().voltage(out), 1.0e-3);
    }

    @Test
    @DisplayName("Changer une source en cours de route est suivi avec la même précision")
    void followsAReplacedSource() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 0.0));
        circuit.add(new Resistor(in, out, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, TICK_S); // au repos : le pas est devenu long
        solver.replace(0, new VoltageSource(in, Node.GROUND, 5.0));
        run(solver, result, 1.0e-3);
        assertEquals(5.0 * -Math.expm1(-1.0), result.solution().voltage(out), 0.05);
        assertEquals(List.of(VoltageSource.class, Resistor.class, Capacitor.class),
                solver.components().stream().map(Object::getClass).toList());
    }
}
