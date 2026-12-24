package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rail ±12 V d'une carte audio : I = I_max·x/√(1 + x²), x = e/(r·I_max). */
class RailSourceTest {

    private static final double SET_V = 12.0;
    private static final double LIMIT_A = 0.5;

    /** @return la tension d'un rail chargé par une résistance vers la masse, en volts */
    private static double loadedV(double setpointV, double ohms) {
        Circuit circuit = new Circuit();
        Node node = circuit.addNode();
        circuit.add(new RailSource(node, setpointV, LIMIT_A));
        circuit.add(new Resistor(node, Node.GROUND, ohms));
        return MnaSolver.solveDc(circuit).voltage(node);
    }

    @Test
    @DisplayName("À vide : la consigne, à 1 µV près")
    void noLoad() {
        Circuit circuit = new Circuit();
        Node node = circuit.addNode();
        circuit.add(new RailSource(node, SET_V, LIMIT_A));
        assertEquals(SET_V, MnaSolver.solveDc(circuit).voltage(node), 1.0e-6);
    }

    @Test
    @DisplayName("À mi-charge : x = 1/√3, soit 28,87 mV de chute sous 250 mA")
    void halfLoad() {
        // x/√(1+x²) = 1/2 ⇒ x = 1/√3 ; e = r·I_max·x, avec r = 0,1 Ω.
        double dropV = 0.1 * LIMIT_A / Math.sqrt(3.0);
        double expectedV = SET_V - dropV;
        assertEquals(11.971132, expectedV, 1.0e-6);
        double ohms = expectedV / (LIMIT_A / 2.0);
        assertEquals(expectedV, loadedV(SET_V, ohms), 1.0e-6);
        assertEquals(-expectedV, loadedV(-SET_V, ohms), 1.0e-6);
    }

    @Test
    @DisplayName("En court-circuit : jamais plus de 500 mA, des deux côtés")
    void shortCircuit() {
        for (double setpointV : new double[] {SET_V, -SET_V}) {
            double currentA = loadedV(setpointV, 1.0e-3) / 1.0e-3;
            assertTrue(Math.abs(currentA) <= LIMIT_A, currentA + " A");
            assertEquals(Math.copySign(LIMIT_A, setpointV), currentA, 1.0e-4);
        }
    }

    @Test
    @DisplayName("Charge entre les deux rails : les deux débitent le même courant, tensions symétriques")
    void betweenRails() {
        Circuit circuit = new Circuit();
        Node plus = circuit.addNode();
        Node minus = circuit.addNode();
        RailSource positive = new RailSource(plus, SET_V, LIMIT_A);
        RailSource negative = new RailSource(minus, -SET_V, LIMIT_A);
        circuit.add(positive);
        circuit.add(negative);
        circuit.add(new Resistor(plus, minus, 100.0));
        Solution solution = MnaSolver.solveDc(circuit);
        assertEquals(-solution.voltage(plus), solution.voltage(minus), 1.0e-9);
        double currentA = (solution.voltage(plus) - solution.voltage(minus)) / 100.0;
        assertEquals(currentA, positive.deliveredA(solution), 1.0e-7);
        assertEquals(-currentA, negative.deliveredA(solution), 1.0e-7);
    }

    /** nl8-rail-limit.asc (.op, LTspice 26.1.1), à 0,1 % de la valeur lue. */
    @Test
    @DisplayName("LTspice nl8 : rail en charge, à 0,1 %")
    void matchesLtspice() {
        double[][] single = {{12.0, 1.0e6, 11.9999988}, {12.0, 48.0, 11.97122467}, {12.0, 24.0, 11.75590427},
                {12.0, 22.0, 10.98663470}, {12.0, 10.0, 4.99987246}, {12.0, 1.0e-3, 4.999956594e-4},
                {-12.0, 48.0, -11.97122467}, {-12.0, 1.0e-3, -4.999956594e-4}};
        for (double[] point : single) {
            assertEquals(point[2], loadedV(point[0], point[1]), 1.0e-3 * Math.abs(point[2]),
                    point[0] + " V, " + point[1] + " Ω");
        }
        double[][] between = {{100.0, 11.97272308}, {40.0, 9.99688613}};
        for (double[] point : between) {
            Circuit circuit = new Circuit();
            Node plus = circuit.addNode();
            Node minus = circuit.addNode();
            circuit.add(new RailSource(plus, SET_V, LIMIT_A));
            circuit.add(new RailSource(minus, -SET_V, LIMIT_A));
            circuit.add(new Resistor(plus, minus, point[0]));
            Solution solution = MnaSolver.solveDc(circuit);
            assertEquals(point[1], solution.voltage(plus), 1.0e-3 * point[1], point[0] + " Ω");
            assertEquals(-point[1], solution.voltage(minus), 1.0e-3 * point[1], point[0] + " Ω");
        }
    }

    @Test
    @DisplayName("Stamp : pente égale à la différence finie, courant de la tangente égal à I(at)")
    void stampSlope() {
        Node node = new Node(1);
        for (double setpointV : new double[] {SET_V, -SET_V}) {
            for (double offsetV : new double[] {-0.5, -0.05, -0.01, 0.0, 0.02887, 0.1, 3.0}) {
                double at = setpointV - Math.copySign(1.0, setpointV) * offsetV;
                RailSource rail = new RailSource(node, setpointV, LIMIT_A, at);
                MnaSystem system = new MnaSystem(2, List.of(), 0.0, 0.0);
                rail.stamp(system);
                double d = 1.0e-7;
                double expectedS = -(rail.deliveredA(voltage(node, at + d)) - rail.deliveredA(voltage(node, at - d)))
                        / (2.0 * d);
                double slopeS = system.matrix()[0][0] - Junction.GMIN_S;
                assertEquals(expectedS, slopeS, 1.0e-7 + 1.0e-5 * expectedS, setpointV + " V, at " + at);
                assertEquals(rail.deliveredA(voltage(node, at)), system.rhs()[0] - slopeS * at,
                        1.0e-9, "courant au point " + at);
            }
        }
    }

    private static Solution voltage(Node node, double volts) {
        return new Solution(Map.of(node, volts), Map.of());
    }

    @Test
    @DisplayName("Court-circuit relâché : le calcul repart de 0 V et retrouve la consigne")
    void recoversFromShort() {
        for (double setpointV : new double[] {SET_V, -SET_V}) {
            Circuit circuit = new Circuit();
            Node node = circuit.addNode();
            circuit.add(new RailSource(node, setpointV, LIMIT_A, 0.0));
            circuit.add(new Resistor(node, Node.GROUND, 1.0e6));
            assertEquals(setpointV, MnaSolver.solveDc(circuit).voltage(node), 1.0e-5);

            AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), 0.01);
            AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
            solver.replace(1, new Resistor(node, Node.GROUND, 1.0e-3));
            solver.step(0.01, result);
            assertEquals(Math.copySign(5.0e-4, setpointV), result.solution().voltage(node), 1.0e-6);
            solver.replace(1, new Resistor(node, Node.GROUND, 1.0e6));
            solver.step(0.01, result);
            assertEquals(setpointV, result.solution().voltage(node), 1.0e-5);
        }
    }
}
