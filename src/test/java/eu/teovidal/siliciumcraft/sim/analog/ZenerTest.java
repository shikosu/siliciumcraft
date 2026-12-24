package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Zener BZX55 : points de la fiche et comportement en direct. */
class ZenerTest {

    private static Zener zener(double volts) {
        return new Zener(new Node(1), Node.GROUND, volts);
    }

    @Test
    @DisplayName("5,1 V à 5 mA ; résistance dynamique de 35 Ω (5,1 V) et 7 Ω (7,5 V) ; rien à 0 V")
    void datasheetPoints() {
        // 5 mA injectés en inverse : la cathode est à la masse, l'anode à -V_z.
        Circuit circuit = new Circuit();
        Node anode = circuit.addNode();
        circuit.add(new CurrentSource(anode, Node.GROUND, 5.0e-3));
        circuit.add(new Zener(anode, Node.GROUND, 5.1));
        assertEquals(-5.1, MnaSolver.solveDc(circuit).voltage(anode), 1.0e-5);

        assertEquals(35.0, 1.0 / zener(5.1).conductanceS(-5.1), 0.01);
        assertEquals(7.0, 1.0 / zener(7.5).conductanceS(-7.5), 0.01);
        assertEquals(0.0, zener(5.1).currentA(0.0));
    }

    @Test
    @DisplayName("En direct : une diode silicium")
    void forwardLikeASiliconDiode() {
        double diodeV = forwardVoltage(true);
        assertEquals(diodeV, forwardVoltage(false), 1.0e-6);
    }

    /** @return la tension directe sous 5 V et 470 Ω */
    private static double forwardVoltage(boolean diode) {
        Circuit circuit = new Circuit();
        Node supply = circuit.addNode();
        Node anode = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, 5.0));
        circuit.add(new Resistor(supply, anode, 470.0));
        circuit.add(diode ? new Diode(anode, Node.GROUND, 2.52e-9, 1.752)
                : new Zener(anode, Node.GROUND, 12.0));
        return MnaSolver.solveDc(circuit).voltage(anode);
    }

    @Test
    @DisplayName("Régulation : le calcul converge de 2,4 à 47 V ; V_K suit la table")
    void regulatesOverTheWholeRange() {
        for (double volts : new double[] {2.4, 3.3, 5.1, 6.8, 12.0, 24.0, 47.0}) {
            Circuit circuit = new Circuit();
            Node supply = circuit.addNode();
            Node out = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, volts + 5.0));
            circuit.add(new Resistor(supply, out, 1.0e3));
            circuit.add(new Zener(Node.GROUND, out, volts));
            Solution solution = MnaSolver.solveDc(circuit);
            double outV = solution.voltage(out);
            assertEquals((volts + 5.0 - outV) / 1.0e3, -zener(volts).currentA(-outV), 1.0e-8, volts + " V");
            assertEquals(volts, outV, 0.5, volts + " V");
        }
        assertEquals(0.425, Zener.kneeV(2.4));
        assertEquals(0.150, Zener.kneeV(5.35), 1.0e-12);
        assertEquals(0.275, Zener.kneeV(47.0));
        assertThrows(IllegalArgumentException.class, () -> zener(2.0));
        assertThrows(IllegalArgumentException.class, () -> zener(Double.NaN));
    }

    @Test
    @DisplayName("LTspice nl5 : 5,1 V et 7,5 V sous 470 Ω, en inverse et en direct (à 0,1 %)")
    void transferMatchesLtspice() {
        double[][] reference = {{-5, -0.684254, -0.684254}, {-1, -0.579022, -0.579022}, {4, 3.99573, 4.0},
                {5, 4.72473, 5.0}, {8, 5.1347, 7.44926}, {12, 5.28378, 7.52258}, {15, 5.34725, 7.54043}};
        double[] zenerV = {5.1, 7.5};
        for (double[] point : reference) {
            for (int i = 0; i < zenerV.length; i++) {
                Circuit circuit = new Circuit();
                Node supply = circuit.addNode();
                Node out = circuit.addNode();
                circuit.add(new VoltageSource(supply, Node.GROUND, point[0]));
                circuit.add(new Resistor(supply, out, 470.0));
                circuit.add(new Zener(Node.GROUND, out, zenerV[i]));
                double expected = point[i + 1];
                assertEquals(expected, MnaSolver.solveDc(circuit).voltage(out),
                        Math.abs(expected) * 1.0e-3, zenerV[i] + " V, entrée " + point[0]);
            }
        }
    }
}
