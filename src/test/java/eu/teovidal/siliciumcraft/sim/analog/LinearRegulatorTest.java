package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Régulateur 7805 : points de la fiche TI SLVS056P, §7.5. */
class LinearRegulatorTest {

    private static final double COLD_C = LinearRegulator.AMBIENT_C;

    private static final double LOAD_V = 5.0;

    /**
     * @return la sortie sous cette entrée, avec la résistance qui prend {@code loadA} sous 5 V. Une charge à
     *         courant constant peut vraiment bloquer un régulateur à repliement près de 0 V.
     */
    private static double outputV(double inputV, double loadA) {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, inputV));
        circuit.add(new LinearRegulator(in, out, Node.GROUND));
        circuit.add(new Resistor(out, Node.GROUND, LOAD_V / loadA));
        return MnaSolver.solveDc(circuit).voltage(out);
    }

    /** @return la solution avec une charge résistive */
    private static Solution loaded(double inputV, double ohms) {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, inputV));
        circuit.add(new LinearRegulator(in, out, Node.GROUND));
        circuit.add(new Resistor(out, Node.GROUND, ohms));
        return MnaSolver.solveDc(circuit);
    }

    private static final Node OUT = new Node(2);

    @Test
    @DisplayName("5 V à 0,5 A ; régulation de ligne et de charge dans les limites de la fiche")
    void regulates() {
        assertEquals(5.0, outputV(10.0, 0.5), 5.0e-3);
        double line = Math.abs(outputV(25.0, 0.5) - outputV(7.5, 0.5));
        assertTrue(line < 0.1, "7,5 à 25 V : " + line);
        double load = outputV(10.0, 0.005) - outputV(10.0, 1.5);
        assertTrue(load > 0.0 && load < 0.1, "5 mA à 1,5 A : " + load);
    }

    @Test
    @DisplayName("Tension de déchet : 2 V à 1 A ; sous cette marge, la sortie suit l'entrée")
    void drops() {
        // La fiche la mesure quand la sortie a perdu 100 mV (LM7805 et µA7805).
        assertEquals(4.9, outputV(7.0, 1.0), 0.1);
        assertEquals(4.0, outputV(6.0, 1.0), 0.2);
        assertTrue(outputV(6.0, 0.01) < 4.5);
    }

    @Test
    @DisplayName("Courant : 2,2 A en pointe, 0,75 A en court-circuit, 1 A encore disponible sous 20 V")
    void limitsCurrent() {
        assertEquals(2.2, LinearRegulator.passAt(10.0, 4.6, COLD_C).currentA(), 0.15);
        assertEquals(0.75, LinearRegulator.passAt(10.0, 0.0, COLD_C).currentA(), 0.03);
        assertTrue(outputV(20.0, 0.95) > 4.8);
        Solution shorted = loaded(10.0, 0.01);
        assertEquals(7.5e-3, shorted.voltage(OUT), 0.5e-3);
    }

    @Test
    @DisplayName("De 0 à 35 V et de 1 mΩ à 10 MΩ, le calcul converge et la sortie reste bornée")
    void convergesEverywhere() {
        for (double inputV : new double[] {-12.0, 0.0, 0.5, 1.7, 3.0, 5.0, 6.7, 7.0, 12.0, 24.0, 35.0}) {
            for (double ohms = 1.0e-3; ohms < 2.0e7; ohms *= 3.0) {
                double outV = loaded(inputV, ohms).voltage(OUT);
                assertTrue(outV > -0.2 && outV < 5.05, inputV + " V, " + ohms + " Ω : " + outV);
            }
        }
    }

    @Test
    @DisplayName("Pentes égales à la différence finie")
    void slopes() {
        double d = 1.0e-7;
        for (double vi : new double[] {2.0, 6.0, 6.9, 10.0, 24.0}) {
            for (double vo : new double[] {0.1, 2.0, 4.4, 4.9, 5.0, 5.006, 5.01}) {
                LinearRegulator.Slopes at = LinearRegulator.passAt(vi, vo, 149.0);
                double byInput = (LinearRegulator.passAt(vi + d, vo, 149.0).currentA()
                        - LinearRegulator.passAt(vi - d, vo, 149.0).currentA()) / (2.0 * d);
                double byOutput = (LinearRegulator.passAt(vi, vo + d, 149.0).currentA()
                        - LinearRegulator.passAt(vi, vo - d, 149.0).currentA()) / (2.0 * d);
                assertEquals(byInput, at.inputS(), 1.0e-5 * (1.0 + Math.abs(byInput)), vi + ", " + vo);
                assertEquals(byOutput, at.outputS(), 1.0e-5 * (1.0 + Math.abs(byOutput)), vi + ", " + vo);
            }
        }
    }

    @Test
    @DisplayName("10 Ω sous 24 V : la puce monte vers 150 °C, réduit son courant, puis refroidit")
    void thermalLimit() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 24.0));
        LinearRegulator part = circuit.add(new LinearRegulator(in, out, Node.GROUND));
        circuit.add(new Resistor(out, Node.GROUND, 10.0));
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), 0.05);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        while (solver.timeS() < 0.1) {
            solver.step(0.1 - solver.timeS(), result);
        }
        double coldV = result.solution().voltage(out);
        assertTrue(solver.lastChange() > 1.0, "la carte ne doit pas dormir pendant la montée");
        double highestC = 0.0;
        while (solver.timeS() < 60.0) {
            solver.step(60.0 - solver.timeS(), result);
            highestC = Math.max(highestC, ((LinearRegulator) solver.components().get(1)).celsius());
        }
        LinearRegulator hot = (LinearRegulator) solver.components().get(1);
        double hotV = result.solution().voltage(out);
        assertTrue(hotV < 0.7 * coldV, coldV + " V puis " + hotV + " V");
        assertEquals(LinearRegulator.SHUTDOWN_C, highestC, 5.0);
        assertEquals((LinearRegulator.SHUTDOWN_C - 25.0) / 19.0, hot.powerW(), 0.3); // équilibre : 6,6 W
        assertTrue(solver.lastChange() < 0.1);

        assertEquals(hot.celsius(), part.withMemory(hot.memory()).celsius());
        LinearRegulator cooled = part.withMemory(List.of(hot.celsius(), 0.0)).drift(100.0);
        assertEquals(COLD_C, cooled.celsius(), 0.1);
    }

    @Test
    @DisplayName("LTspice nl7 : 10, 5 et 0,1 Ω, de 3 à 35 V, à 0,1 %")
    void matchesLtspice() {
        double[] ohms = {10.0, 5.0, 0.1};
        double[][] reference = {{3.0, 1.2918, 1.23701, 0.1097875}, {6.0, 4.176609, 4.040685, 0.1023495},
                {7.0, 4.998025, 4.951357, 0.09549245}, {15.0, 5.000118, 4.986124, 0.05133853},
                {20.0, 5.000031, 4.940876, 0.03870779}, {30.0, 4.996632, 1.915145, 0.02584156},
                {35.0, 4.979353, 1.428925, 0.02215081}};
        for (double[] row : reference) {
            for (int k = 0; k < ohms.length; k++) {
                assertEquals(row[k + 1], loaded(row[0], ohms[k]).voltage(OUT), 1.0e-3 * row[k + 1],
                        row[0] + " V, " + ohms[k] + " Ω");
            }
        }
    }
}
