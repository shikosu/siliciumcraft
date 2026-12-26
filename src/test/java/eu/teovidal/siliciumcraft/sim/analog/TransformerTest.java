package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le biporte du transformateur, comparé au même circuit écrit avec ses trois inconnues. */
class TransformerTest {

    private static final double SOURCE_OHM = 1.0;
    private static final double LOAD_OHM = 15.0e3;
    private static final double STEP_S = 1.0e-4;

    @Test
    @DisplayName("12/250 V à 50 Hz : mêmes tensions qu'avec i1, i2 et e inconnus")
    void matchesTheThreeUnknownSystem() {
        Circuit circuit = new Circuit();
        Node source = circuit.addNode();
        Node primary = circuit.addNode();
        Node secondary = circuit.addNode();
        circuit.add(new VoltageSource(source, Node.GROUND, new Waveform.Sine(0.0, 17.0, 50.0)));
        circuit.add(new Resistor(source, primary, SOURCE_OHM));
        Transformer transformer = circuit.add(
                new Transformer(primary, Node.GROUND, secondary, Node.GROUND, 12.0, 250.0));
        circuit.add(new Resistor(secondary, Node.GROUND, LOAD_OHM));
        assertEquals(1.44, transformer.primaryOhm(), 1.0e-12);
        assertEquals(625.0, transformer.secondaryOhm(), 1.0e-9);
        assertEquals(0.458, transformer.magnetizingH(), 0.001);
        assertEquals(480.0, transformer.ironOhm(), 1.0e-9);

        double n = 250.0 / 12.0;
        double r1 = transformer.primaryOhm();
        double r2 = transformer.secondaryOhm();
        double lm = transformer.magnetizingH();
        double core = STEP_S / lm + 1.0 / transformer.ironOhm();
        double magnetizing = 0.0;
        TransientSolver solver = new TransientSolver(circuit, STEP_S);
        for (int step = 0; step < 400; step++) {
            Solution solution = solver.step();
            double sourceV = 17.0 * Math.sin(2.0 * Math.PI * 50.0 * solver.timeS());
            // Inconnues i1, i2, e : (Rs + r1)·i1 + e = vs ; (r2 + RL)·i2 + n·e = 0 ; i1 + n·i2 − g·e = iₘ.
            double a = SOURCE_OHM + r1;
            double b = r2 + LOAD_OHM;
            double e = (sourceV / a - magnetizing) / (1.0 / a + n * n / b + core);
            double i1 = (sourceV - e) / a;
            double i2 = -n * e / b;
            magnetizing += STEP_S / lm * e;

            assertEquals(sourceV - SOURCE_OHM * i1, solution.voltage(primary), 1.0e-9);
            assertEquals(-LOAD_OHM * i2, solution.voltage(secondary), 1.0e-7);
        }
        Transformer end = (Transformer) solver.components().get(2);
        assertEquals(magnetizing, end.state(), 1.0e-12);
    }

    @Test
    @DisplayName("Secondaire sans chemin vers la masse : nœuds flottants ; tensions nulles refusées")
    void refusesImpossibleWiring() {
        Circuit circuit = new Circuit();
        Node primary = circuit.addNode();
        circuit.add(new VoltageSource(primary, Node.GROUND, 12.0));
        circuit.add(new Transformer(primary, Node.GROUND, circuit.addNode(), circuit.addNode(), 12.0, 250.0));
        TransientSolver solver = new TransientSolver(circuit, STEP_S);
        assertThrows(SingularMatrixException.class, solver::step);
        assertThrows(IllegalArgumentException.class,
                () -> new Transformer(primary, Node.GROUND, primary, Node.GROUND, 0.0, 250.0));
    }
}
