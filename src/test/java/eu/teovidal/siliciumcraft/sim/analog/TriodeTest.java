package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tubes : dérivées contre différences finies, et référence LTspice {@code nl4-triode-ecc83.asc}. */
class TriodeTest {

    private static final double STEP_V = 1.0e-5;
    /** Écart admis entre la pente calculée et la différence finie (relatif, plus 1 nS). */
    private static final double SLOPE_TOLERANCE = 1.0e-5;

    private static void assertSlope(double expected, double actual, String where) {
        assertEquals(expected, actual, Math.abs(expected) * SLOPE_TOLERANCE + 1.0e-9, where);
    }

    @Test
    @DisplayName("Triode : g_m, g_p et pente de grille égales aux différences finies, chaude ou tiède")
    void triodeSlopesMatchFiniteDifferences() {
        Random random = new Random(7);
        for (int i = 0; i < 2_000; i++) {
            double ep = 1.0 + 299.0 * random.nextDouble();
            double eg = -5.0 + 6.0 * random.nextDouble();
            Triode tube = new Triode(new Node(1), new Node(2), Node.GROUND, i % 2 == 0 ? 1.0 : 0.4);
            Filament.Anode slopes = tube.anodeAt(ep, eg);
            String where = "Ep = " + ep + ", Eg = " + eg;
            assertSlope((tube.anodeAt(ep + STEP_V, eg).currentA() - tube.anodeAt(ep - STEP_V, eg).currentA())
                    / (2 * STEP_V), slopes.gpS(), where);
            assertSlope((tube.anodeAt(ep, eg + STEP_V).currentA() - tube.anodeAt(ep, eg - STEP_V).currentA())
                    / (2 * STEP_V), slopes.gmS(), where);
            assertSlope((Triode.gridCurrentA(eg + STEP_V) - Triode.gridCurrentA(eg - STEP_V)) / (2 * STEP_V),
                    Triode.gridConductanceS(eg), where);
        }
    }

    @Test
    @DisplayName("Point de fiche à 250 V et -2 V : 0,952 mA, 1,67 mA/V, 53,7 kΩ")
    void korenOperatingPoint() {
        Filament.Anode point = Triode.koren(250.0, -2.0);
        assertEquals(0.952e-3, point.currentA(), 0.001e-3);
        assertEquals(1.67e-3, point.gmS(), 0.01e-3);
        assertEquals(53.7e3, 1.0 / point.gpS(), 0.1e3);
        assertEquals(0.0, Triode.koren(-10.0, 0.0).currentA());
        assertEquals(0.0, new Triode(new Node(1), new Node(2), Node.GROUND, 0.0).anodeAt(250.0, 0.0).currentA());
    }

    @Test
    @DisplayName("LTspice nl4 : cathode commune, 250 V et 100 kΩ (à 0,1 %)")
    void commonCathodeStageMatchesLtspice() {
        double[][] reference = {{-4, 249.644}, {-3, 243.389}, {-2, 212.344}, {-1, 156.998}};
        for (double[] point : reference) {
            Circuit circuit = new Circuit();
            Node supply = circuit.addNode();
            Node anode = circuit.addNode();
            Node grid = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, 250.0));
            circuit.add(new VoltageSource(grid, Node.GROUND, point[0]));
            circuit.add(new Resistor(supply, anode, 100.0e3));
            circuit.add(new Triode(anode, grid, Node.GROUND, 1.0));
            assertEquals(point[1], MnaSolver.solveDc(circuit).voltage(anode), point[1] * 1.0e-3,
                    "Vgk = " + point[0]);
        }
    }

    @Test
    @DisplayName("Diode à vide : 70 mA sous 22 V, pente exacte, rien en inverse ni à froid")
    void vacuumDiode() {
        VacuumDiode tube = new VacuumDiode(new Node(1), Node.GROUND, 1.0);
        assertEquals(70.0e-3, tube.anodeAt(22.0).currentA(), 1.0e-3);
        assertEquals(210.0e-3, tube.anodeAt(46.0).currentA(), 5.0e-3);
        for (double v : new double[] {0.5, 10.0, 46.0, 200.0}) {
            assertSlope((tube.anodeAt(v + STEP_V).currentA() - tube.anodeAt(v - STEP_V).currentA())
                    / (2 * STEP_V), tube.anodeAt(v).gpS(), "V = " + v);
        }
        assertEquals(0.0, tube.anodeAt(-100.0).currentA());

        Circuit circuit = new Circuit();
        Node supply = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, 250.0));
        circuit.add(new VacuumDiode(supply, out, 1.0));
        circuit.add(new Resistor(out, Node.GROUND, 10.0e3));
        double outV = MnaSolver.solveDc(circuit).voltage(out);
        assertEquals(outV / 10.0e3, tube.anodeAt(250.0 - outV).currentA(), 1.0e-6);
        assertTrue(outV > 200.0 && outV < 250.0, "V = " + outV);
    }

    @Test
    @DisplayName("État d'un tube : {x}, relu tel quel, valeurs impossibles refusées")
    void memory() {
        Triode tube = new Triode(new Node(1), new Node(2), Node.GROUND, 0.0);
        assertEquals(List.of(0.25), tube.withMemory(List.of(0.25)).memory());
        assertThrows(IllegalArgumentException.class, () -> tube.withMemory(List.of(-1.0)));
        assertThrows(IllegalArgumentException.class, () -> tube.withMemory(List.of(Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> tube.withMemory(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new VacuumDiode(new Node(1), Node.GROUND, 1.0).withMemory(List.of(1.0, 1.0)));
    }
}
