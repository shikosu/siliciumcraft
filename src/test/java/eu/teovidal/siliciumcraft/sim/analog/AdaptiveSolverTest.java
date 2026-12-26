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
    @DisplayName("Impulsion de 10 µs après 5 ms de repos : le pas s'arrête sur ses fronts au lieu de l'enjamber")
    void doesNotJumpOverAShortPulse() {
        double widthS = 1.0e-5;
        double edgeS = 1.0e-7;
        double delayS = 5.0e-3;
        double tauS = 1.0e-4;
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND,
                new Waveform.Pulse(0.0, 5.0, delayS, edgeS, edgeS, widthS, 1.0)));
        circuit.add(new Resistor(in, out, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, tauS / 1.0e3));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, delayS + 2.0 * edgeS + widthS);
        // Les deux fronts de 0,1 µs comptent ensemble pour un front : la charge dure 10,1 µs.
        double exactV = 5.0 * -Math.expm1(-(widthS + edgeS) / tauS);
        assertEquals(exactV, result.solution().voltage(out), 0.01 * exactV);
        assertTrue(result.attempts() < 100, result.attempts() + " résolutions");
    }

    @Test
    @DisplayName("Impulsions répétées, sans condensateur : le pas tombe sur chaque front de chaque période")
    void meetsEveryEdgeOfAPeriodicPulse() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND,
                new Waveform.Pulse(0.0, 5.0, 0.0, 1.0e-6, 1.0e-6, 1.0e-5, 1.0e-3)));
        circuit.add(new Resistor(in, Node.GROUND, 1.0e3));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        int highs = 0;
        boolean wasHigh = false;
        while (TICK_S - solver.timeS() > TICK_S * 1.0e-9) {
            solver.step(TICK_S - solver.timeS(), result);
            boolean high = result.solution().voltage(in) > 4.9;
            highs += high && !wasHigh ? 1 : 0;
            wasHigh = high;
        }
        assertEquals(50, highs);
        assertTrue(result.attempts() <= 2 * 5 * 50, result.attempts() + " résolutions"); // 4 fronts, plus la marge
    }

    @Test
    @DisplayName("Au repos, un tick entier ne coûte qu'un pas, soit deux résolutions")
    void restsInOneStep() {
        Circuit circuit = new Circuit();
        Node out = circuit.addNode();
        circuit.add(new Resistor(out, Node.GROUND, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, TICK_S);
        assertEquals(2, result.attempts());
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

    @Test
    @DisplayName("LC sans perte : amplitude et période gardées à 1 % pendant 100 périodes")
    void keepsAnLcOscillating() {
        double henrys = 0.1;
        double farads = 1.0e-3;
        double periodS = 2.0 * Math.PI * Math.sqrt(henrys * farads); // 62,8 ms
        Circuit circuit = new Circuit();
        Node top = circuit.addNode();
        circuit.add(new Inductor(top, Node.GROUND, henrys));
        circuit.add(new Capacitor(top, Node.GROUND, farads, 5.0));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, 100.0 * periodS);
        double volts = ((Capacitor) solver.components().get(1)).voltageV();
        double amps = ((Inductor) solver.components().get(0)).currentA();
        // L'énergie ½CV² + ½LI² donne l'amplitude sans dépendre de la phase.
        double amplitudeV = Math.sqrt(volts * volts + henrys / farads * amps * amps);
        assertEquals(5.0, amplitudeV, 5.0 * 0.01);
        double phasePeriods = Math.atan2(amps * Math.sqrt(henrys / farads), volts) / (2.0 * Math.PI);
        assertEquals(0.0, phasePeriods, 0.2, "100 périodes, à 0,2 % près chacune");
        assertTrue(result.attempts() < 100 * 150, result.attempts() + " résolutions");
    }

    @Test
    @DisplayName("Résistances série : condensateur et bobine suivent la solution exacte à 1 %")
    void followsSeriesResistances() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node mid = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 5.0));
        circuit.add(new Resistor(in, mid, 90.0));
        circuit.add(new Capacitor(mid, Node.GROUND, 1.0e-5, 0.0, 10.0)); // τ = 100 Ω × 10 µF = 1 ms
        circuit.add(new Inductor(in, Node.GROUND, 0.1, 0.0, 100.0));     // τ = 0,1 H / 100 Ω = 1 ms
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        run(solver, result, 1.0e-3);
        double rise = -Math.expm1(-1.0);
        assertEquals(5.0 * rise, ((Capacitor) solver.components().get(2)).voltageV(), 0.05);
        assertEquals(0.05 * rise, ((Inductor) solver.components().get(3)).currentA(), 5.0e-4);
        // Aux bornes s'ajoute la chute dans l'ESR : i = (5 V − v_C) / 100 Ω.
        assertEquals(5.0 * rise + 10.0 * 0.05 * (1.0 - rise), result.solution().voltage(mid), 0.05);
        TransientSolver fixed = new TransientSolver(circuit, 1.0e-6);
        Solution last = null;
        for (int i = 0; i < 1_000; i++) {
            last = fixed.step();
        }
        assertEquals(last.voltage(mid), result.solution().voltage(mid), 0.01);
    }

    @Test
    @DisplayName("Poids des deux étapes : la charge fournie par la source est celle du condensateur")
    void stageWeightsConserveCharge() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        VoltageSource source = new VoltageSource(in, Node.GROUND, 5.0);
        circuit.add(source);
        circuit.add(new Resistor(in, out, 1.0e3));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-6));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), TICK_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        double doneS = 0.0;
        double chargeC = 0.0;
        while (doneS < 3.0e-3) {
            double stepS = solver.step(3.0e-3 - doneS + 1.0e-12, result);
            doneS += stepS;
            chargeC -= stepS * (AdaptiveSolver.StepResult.MIDDLE_WEIGHT * result.middle().current(source)
                    + AdaptiveSolver.StepResult.END_WEIGHT * result.solution().current(source));
        }
        double volts = ((Capacitor) solver.components().get(2)).voltageV();
        assertEquals(1.0e-6 * volts, chargeC, 1.0e-12);
    }
}
