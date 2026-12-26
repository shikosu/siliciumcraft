package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests du transistor bipolaire (Ebers-Moll simplifié), comparés à LTspice 26.1.1. */
class BjtTest {

    private static final double VCC_V = 5.0;
    private static final double REL_TOLERANCE_LTSPICE = 1.0e-2;

    private static final BjtModel NPN = new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0);
    private static final BjtModel PNP = new BjtModel(BjtModel.Polarity.PNP, 1.0e-14, 100.0, 2.0);

    /**
     * Inverseur RTL : 1 kΩ au collecteur, 10 kΩ à la base. Avec {@code sign} = −1, toutes les
     * tensions sont inversées, ce qui donne le montage symétrique à PNP.
     */
    private static double rtlOutput(BjtModel model, double sign, double inputV) {
        Circuit circuit = new Circuit();
        Node supply = circuit.addNode();
        Node in = circuit.addNode();
        Node base = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, sign * VCC_V));
        circuit.add(new VoltageSource(in, Node.GROUND, sign * inputV));
        circuit.add(new Resistor(supply, out, 1_000.0));
        circuit.add(new Resistor(in, base, 10_000.0));
        circuit.add(new Bjt(base, out, Node.GROUND, model));
        return MnaSolver.solveDc(circuit).voltage(out);
    }

    // Référence : src/test/resources/ltspice/nl3-rtl-inverter.asc (.dc V2 0 5 0.25).
    private static final double[][] LTSPICE_TRANSFER_V = {
            {0.00, 5.0}, {0.50, 4.997538}, {0.75, 4.040496}, {1.00, 1.848118}, {1.25, 0.1524107},
            {1.50, 0.1138053}, {2.00, 0.0901677}, {3.00, 0.07095739}, {5.00, 0.0544103}};

    @Test
    @DisplayName("NL-3 : inverseur RTL à NPN, bloqué, linéaire puis saturé, vs LTspice (à 1 %)")
    void rtlInverterMatchesLtspice() {
        for (double[] point : LTSPICE_TRANSFER_V) {
            assertEquals(point[1], rtlOutput(NPN, 1.0, point[0]), point[1] * REL_TOLERANCE_LTSPICE,
                    "V_out à V_in = " + point[0]);
        }
    }

    @Test
    @DisplayName("PNP : montage symétrique, tensions opposées à celles du NPN")
    void pnpMirrorsNpn() {
        for (double[] point : LTSPICE_TRANSFER_V) {
            assertEquals(-rtlOutput(NPN, 1.0, point[0]), rtlOutput(PNP, -1.0, point[0]), 1.0e-6,
                    "V_out à V_in = " + point[0]);
        }
    }

    @Test
    @DisplayName("Porte NOR RTL à 2 entrées : table de vérité")
    void rtlNorTruthTable() {
        for (int inputs = 0; inputs < 4; inputs++) {
            Circuit circuit = new Circuit();
            Node supply = circuit.addNode();
            Node out = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, VCC_V));
            circuit.add(new Resistor(supply, out, 1_000.0));
            for (int bit = 0; bit < 2; bit++) {
                Node in = circuit.addNode();
                Node base = circuit.addNode();
                circuit.add(new VoltageSource(in, Node.GROUND, (inputs >> bit & 1) * VCC_V));
                circuit.add(new Resistor(in, base, 10_000.0));
                circuit.add(new Bjt(base, out, Node.GROUND, NPN));
            }

            double outV = MnaSolver.solveDc(circuit).voltage(out);

            assertEquals(inputs == 0 ? VCC_V : 0.0, outV, 0.1, "entrées = " + inputs);
        }
    }

    @Test
    @DisplayName("Paramètres invalides : IllegalArgumentException")
    void invalidParametersAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new BjtModel(BjtModel.Polarity.NPN, 0.0, 100.0, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, Double.NaN, 1.0));
    }
}
