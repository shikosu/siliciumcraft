package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Montages à tubes en régime variable, contre LTspice (à 1 %). */
class TubeCircuitsTest {

    private static final double MAX_STEP_S = 1.0e-5;

    /** Avance jusqu'à la date voulue et @return la dernière solution. */
    private static Solution runTo(AdaptiveSolver solver, AdaptiveSolver.StepResult result, double timeS) {
        while (timeS - solver.timeS() > 1.0e-12) {
            solver.step(timeS - solver.timeS(), result);
        }
        return result.solution();
    }

    @Test
    @DisplayName("LTspice tr6 : transformateur 12/250 V, 6X4, 10 µF, 100 kΩ")
    void halfWaveRectifier() {
        Circuit circuit = new Circuit();
        Node primary = circuit.addNode();
        Node secondary = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(primary, Node.GROUND,
                new Waveform.Sine(0.0, 12.0 * Math.sqrt(2.0), 50.0)));
        circuit.add(new Transformer(primary, Node.GROUND, secondary, Node.GROUND, 12.0, 250.0));
        VacuumDiode tube = circuit.add(new VacuumDiode(secondary, out, 1.0));
        circuit.add(new Capacitor(out, Node.GROUND, 10.0e-6, 0.0, 0.01));
        circuit.add(new Resistor(out, Node.GROUND, 100.0e3));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), 1.0e-4);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();

        double[][] reference = {{0.005, 66.419}, {0.025, 146.734}, {0.105, 262.046}, {0.205, 294.830},
                {0.5, 305.109}, {0.9999, 305.322}};
        for (double[] point : reference) {
            assertEquals(point[1], runTo(solver, result, point[0]).voltage(out), point[1] * 1.0e-2,
                    "t = " + point[0]);
        }
        // Dernière période d'une seconde suivante : extrêmes de la sortie et pointe de courant.
        double max = 0.0;
        double min = Double.MAX_VALUE;
        double peakA = 0.0;
        while (solver.timeS() < 1.02) {
            solver.step(1.02 - solver.timeS(), result);
            double outV = result.solution().voltage(out);
            max = Math.max(max, outV);
            min = Math.min(min, outV);
            peakA = Math.max(peakA, tube.anodeAt(result.solution().voltage(secondary) - outV).currentA());
        }
        assertEquals(309.432, max, 3.1);
        assertEquals(304.286, min, 3.0);
        assertEquals(28.43e-3, peakA, 0.6e-3); // la pointe est brève : à 2 %
    }

    @Test
    @DisplayName("LTspice tr7 : triode à cathode commune, 0,799 mA et gain 60,6")
    void triodeStage() {
        Circuit dc = new Circuit();
        Node supply = dc.addNode();
        Node anode = dc.addNode();
        Node grid = dc.addNode();
        Node cathode = dc.addNode();
        dc.add(new VoltageSource(supply, Node.GROUND, 250.0));
        dc.add(new VoltageSource(grid, Node.GROUND, 0.0));
        dc.add(new Resistor(supply, anode, 100.0e3));
        dc.add(new Resistor(cathode, Node.GROUND, 1.5e3));
        dc.add(new Triode(anode, grid, cathode, 1.0));
        Solution rest = MnaSolver.solveDc(dc);
        double restAnodeV = rest.voltage(anode);
        double restCathodeV = rest.voltage(cathode);
        assertEquals(170.102, restAnodeV, 0.17);
        assertEquals(0.799e-3, restCathodeV / 1.5e3, 0.001e-3);

        Circuit circuit = new Circuit();
        for (int i = 0; i < 4; i++) {
            circuit.addNode();
        }
        circuit.add(new VoltageSource(supply, Node.GROUND, 250.0));
        circuit.add(new VoltageSource(grid, Node.GROUND, new Waveform.Sine(0.0, 0.1, 1.0e3)));
        circuit.add(new Resistor(supply, anode, 100.0e3));
        circuit.add(new Resistor(cathode, Node.GROUND, 1.5e3));
        circuit.add(new Capacitor(cathode, Node.GROUND, 47.0e-6, restCathodeV, 0.01));
        circuit.add(new Triode(anode, grid, cathode, 1.0));
        circuit.add(new Capacitor(grid, cathode, 2.3e-12, -restCathodeV, 0.01));
        circuit.add(new Capacitor(grid, anode, 2.4e-12, -restAnodeV, 0.01));
        circuit.add(new Capacitor(anode, cathode, 0.9e-12, restAnodeV - restCathodeV, 0.01));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), MAX_STEP_S);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();

        double lowV = runTo(solver, result, 0.01925).voltage(anode);
        double highV = runTo(solver, result, 0.01975).voltage(anode);
        assertEquals(163.982, lowV, 1.64);
        assertEquals(176.104, highV, 1.76);
        assertEquals(60.6, (highV - lowV) / 0.2, 0.6);
    }
}
