package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Balayage en régime continu, comparé à LTspice 26.1.1 ({@code dc1} à {@code dc3} et {@code nl2}) et à la main. */
class DcSweepTest {

    private static final double REL_TOLERANCE = 1.0e-3;

    /** Valeur relevée au point d'abscisse {@code x}. */
    private static double at(DcSweep.Curve curve, double[][] values, int probe, double x) {
        for (int i = 0; i < curve.x().length; i++) {
            if (Math.abs(curve.x()[i] - x) < 1.0e-9) {
                return values[probe][i];
            }
        }
        throw new AssertionError("Pas de point à " + x);
    }

    @Test
    @DisplayName("LTspice dc1 : réseau I_C(V_CE) d'un NPN pour trois courants de base, à 0,1 %")
    void bjtOutputCurves() {
        Circuit circuit = new Circuit();
        Node collector = circuit.addNode();
        Node base = circuit.addNode();
        Node supply = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, 0.0));
        circuit.add(new CurrentSource(Node.GROUND, base, 0.0));
        circuit.add(new VoltageSource(supply, collector, 0.0)); // ampèremètre du collecteur
        circuit.add(new Bjt(base, collector, Node.GROUND, SmallSignalAnalysisTest.NPN));
        DcSweep.Result result = DcSweep.run(circuit,
                new DcSweep.Request(SweepVariable.source(0), new SweepAxis(0.0, 10.0, 201), new Probe.Current(2))
                        .withFamily(SweepVariable.source(1), 10.0e-6, 30.0e-6, 50.0e-6));
        assertEquals(0, result.missing());
        assertFalse(result.truncated());
        assertEquals(3, result.curves().size());
        double[] volts = {0.0, 0.05, 0.1, 0.15, 0.2, 0.3, 0.5, 1.0, 5.0, 10.0};
        double[][] amps = {
                {-9.8039216e-06, 9.5206183e-05, 0.00047380888, 0.00086491332, 0.00097800876, 0.00099953083,
                        0.0009999998, 0.001, 0.001, 0.001},
                {-2.9411765e-05, 0.00028561855, 0.0014214266, 0.00259474, 0.0029340263, 0.0029985925,
                        0.0029999994, 0.003, 0.003, 0.003},
                {-4.9019608e-05, 0.00047603091, 0.0023690444, 0.0043245666, 0.0048900438, 0.0049976541,
                        0.004999999, 0.005, 0.005, 0.005}};
        for (int k = 0; k < amps.length; k++) {
            DcSweep.Curve curve = result.curves().get(k);
            assertEquals(new double[] {10.0e-6, 30.0e-6, 50.0e-6}[k], curve.familyValue());
            assertEquals(0, curve.back().length);
            for (int i = 0; i < volts.length; i++) {
                assertEquals(amps[k][i], at(curve, curve.forward(), 0, volts[i]),
                        REL_TOLERANCE * Math.abs(amps[k][i]), "V_CE = " + volts[i] + ", courbe " + k);
            }
        }
    }

    @Test
    @DisplayName("LTspice dc2 : zener de 5,1 V sous 470 Ω, de la conduction directe au claquage, à 0,1 %")
    void zenerCurve() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 0.0));
        circuit.add(new Resistor(in, out, 470.0));
        circuit.add(new Zener(Node.GROUND, out, 5.1));
        DcSweep.Result result = DcSweep.run(circuit, new DcSweep.Request(SweepVariable.source(0),
                new SweepAxis(-10.0, 15.0, 101), new Probe.Voltage(out), new Probe.Current(0)));
        DcSweep.Curve curve = result.curves().getFirst();
        assertTrue(Double.isNaN(curve.familyValue()));
        for (double[] point : new double[][] {{-10.0, -0.71893213, -0.019746953}, {-6.0, -0.69361251, -0.011290186},
                {-2.0, -0.63221318, -0.0029101847}, {2.0, 1.9999978, 4.6213291e-09}, {4.0, 3.9957252, 9.095392e-06},
                {6.0, 4.9577231, 0.0022176105}, {10.0, 5.224104, 0.010161481}, {14.0, 5.3284849, 0.018450032}}) {
            assertEquals(point[1], at(curve, curve.forward(), 0, point[0]), REL_TOLERANCE * Math.abs(point[1]),
                    point[0] + " V");
            assertEquals(point[2], -at(curve, curve.forward(), 1, point[0]), REL_TOLERANCE * Math.abs(point[2]),
                    point[0] + " V");
        }
    }

    @Test
    @DisplayName("LTspice nl2 : inverseur CMOS, à 0,1 %, identique à l'aller et au retour")
    void cmosInverter() {
        Circuit circuit = new Circuit();
        Node vcc = circuit.addNode();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(vcc, Node.GROUND, 5.0));
        circuit.add(new VoltageSource(in, Node.GROUND, 0.0));
        circuit.add(new Mosfet(in, out, vcc, new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02)));
        circuit.add(new Mosfet(in, out, Node.GROUND, new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02)));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-10)); // ouvert en continu
        DcSweep.Curve curve = DcSweep.run(circuit, new DcSweep.Request(SweepVariable.source(1),
                new SweepAxis(0.0, 5.0, 101), new Probe.Voltage(out)).withRoundTrip()).curves().getFirst();
        for (double[] point : new double[][] {{0.00, 5.0}, {1.25, 4.975011}, {1.50, 4.888667}, {2.00, 4.361268},
                {2.25, 1.969697}, {2.50, 0.4824622}, {3.00, 0.1417821}, {3.50, 0.02762362}, {5.00, 0.0}}) {
            double tolerance = Math.max(REL_TOLERANCE * point[1], 1.0e-5);
            assertEquals(point[1], at(curve, curve.forward(), 0, point[0]), tolerance, point[0] + " V, aller");
            assertEquals(point[1], at(curve, curve.back(), 0, point[0]), tolerance, point[0] + " V, retour");
        }
    }

    /** Trigger de Schmitt non inverseur : TL072 sous ±12 V, 10 kΩ à l'entrée et 47 kΩ de retour. */
    private static Circuit schmitt() {
        Circuit circuit = new Circuit();
        Node positive = circuit.addNode();
        Node negative = circuit.addNode();
        Node in = circuit.addNode();
        Node plus = circuit.addNode();
        Node out = circuit.addNode();
        Node comp = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 0.0));
        circuit.add(new VoltageSource(positive, Node.GROUND, 12.0));
        circuit.add(new VoltageSource(negative, Node.GROUND, -12.0));
        circuit.add(new Resistor(in, plus, 1.0e4));
        circuit.add(new Resistor(out, plus, 4.7e4));
        circuit.add(new Resistor(out, Node.GROUND, 1.0e4));
        circuit.add(new OpAmp(plus, Node.GROUND, out, positive, negative, comp, OpAmpModel.TL072));
        circuit.add(new Capacitor(comp, negative, OpAmp.COMPENSATION_F, 0.0, 0.01));
        return circuit;
    }

    @Test
    @DisplayName("LTspice dc3 : trigger de Schmitt, bascule à +2,23 V à l'aller et −2,23 V au retour")
    void schmittHysteresis() {
        Probe out = new Probe.Voltage(new Node(5));
        DcSweep.Result result = DcSweep.run(schmitt(), new DcSweep.Request(SweepVariable.source(0),
                new SweepAxis(-4.0, 4.0, 401), out).withRoundTrip());
        assertEquals(0, result.missing());
        DcSweep.Curve curve = result.curves().getFirst();
        // LTspice bascule entre 2,22 et 2,24 V. À la main : 10,52 V × 10/47 = 2,238 V.
        for (double[] point : new double[][] {{-4, -10.55814, -10.55814}, {-3, -10.55594, -10.55594},
                {-2.24, -10.554257, -10.554257}, {-2.22, -10.5542, 10.493981}, {-2, -10.55372, 10.5101},
                {0, -10.54898, 10.52389}, {1, -10.54576, 10.52634}, {2, -10.53537, 10.52863}, {2.22, -10.520995, 10.5291},
                {2.24, 10.529166, 10.529166}, {3, 10.53085, 10.53085}, {4, 10.53305, 10.53305}}) {
            assertEquals(point[1], at(curve, curve.forward(), 0, point[0]), 1.0e-3 * 10.5, point[0] + " V, aller");
            assertEquals(point[2], at(curve, curve.back(), 0, point[0]), 1.0e-3 * 10.5, point[0] + " V, retour");
        }
    }

    @Test
    @DisplayName("Trigger de Schmitt : même seuil à un pas près, quel que soit le pas")
    void thresholdDoesNotDependOnTheStep() {
        for (int points : new int[] {21, 81, 801}) {
            DcSweep.Curve curve = DcSweep.run(schmitt(), new DcSweep.Request(SweepVariable.source(0),
                    new SweepAxis(-4.0, 4.0, points), new Probe.Voltage(new Node(5))).withRoundTrip()).curves().getFirst();
            double stepV = 8.0 / (points - 1);
            int up = 0;
            while (curve.forward()[0][up] < 0.0) {
                up++;
            }
            int down = points - 1;
            while (curve.back()[0][down] > 0.0) {
                down--;
            }
            // LTspice au pas de 1 mV : ±2,228 V. La sortie fléchit juste avant de basculer, d'où moins que 2,238 V.
            assertTrue(curve.x()[up] >= 2.228 && curve.x()[up] <= 2.238 + stepV, points + " : " + curve.x()[up]);
            assertTrue(curve.x()[down] <= -2.228 && curve.x()[down] >= -2.238 - stepV, points + " : " + curve.x()[down]);
        }
    }

    @Test
    @DisplayName("Relais : colle à 62 % et décolle à 30 % de sa tension")
    void relayHysteresis() {
        Circuit circuit = new Circuit();
        Node coil = circuit.addNode();
        Node supply = circuit.addNode();
        Node open = circuit.addNode();
        Node closed = circuit.addNode();
        circuit.add(new VoltageSource(coil, Node.GROUND, 0.0));
        circuit.add(new VoltageSource(supply, Node.GROUND, 5.0));
        circuit.add(new Relay(coil, Node.GROUND, supply, closed, open, 12.0));
        circuit.add(new Resistor(open, Node.GROUND, 1.0e3));
        circuit.add(new Resistor(closed, Node.GROUND, 1.0e3));
        DcSweep.Curve curve = DcSweep.run(circuit, new DcSweep.Request(SweepVariable.source(0),
                new SweepAxis(0.0, 12.0, 121), new Probe.Voltage(open)).withRoundTrip()).curves().getFirst();
        assertEquals(0.0, at(curve, curve.forward(), 0, 7.4), 1.0e-3);
        assertEquals(5.0, at(curve, curve.forward(), 0, 7.5), 1.0e-3);
        assertEquals(5.0, at(curve, curve.back(), 0, 3.7), 1.0e-3);
        assertEquals(0.0, at(curve, curve.back(), 0, 3.5), 1.0e-3);
    }

    @Test
    @DisplayName("Résistance en abscisse, échelle logarithmique : maximum de puissance quand la charge égale la source")
    void resistanceSweep() {
        Circuit circuit = new Circuit();
        Node in = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, 10.0));
        circuit.add(new Resistor(in, out, 1.0e3));
        circuit.add(new Resistor(out, Node.GROUND, 1.0e3));
        DcSweep.Curve curve = DcSweep.run(circuit, new DcSweep.Request(SweepVariable.resistance(2),
                new SweepAxis(10.0, 1.0e5, 41, true), new Probe.Voltage(out))).curves().getFirst();
        assertEquals(1.0e3, curve.x()[20], 1.0e-9);
        for (int i = 0; i < curve.x().length; i++) {
            double expectedV = 10.0 * curve.x()[i] / (curve.x()[i] + 1.0e3);
            assertEquals(expectedV, curve.forward()[0][i], 1.0e-12);
        }
    }

    @Test
    @DisplayName("Un point sans solution vaut NaN, et le balayage continue ; un ronfleur n'a pas de point")
    void missingPoints() {
        Circuit circuit = new Circuit();
        Node supply = circuit.addNode();
        Node coil = circuit.addNode();
        Node free = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, 0.0));
        circuit.add(new Relay(coil, Node.GROUND, supply, coil, free, 12.0)); // se coupe lui-même
        circuit.add(new Resistor(free, Node.GROUND, 1.0e3));
        DcSweep.Result result = DcSweep.run(circuit, new DcSweep.Request(SweepVariable.source(0),
                new SweepAxis(0.0, 12.0, 13), new Probe.Voltage(coil)));
        double[] values = result.curves().getFirst().forward()[0];
        assertEquals(7.0, values[7], 1.0e-2);
        for (int i = 8; i < values.length; i++) { // au-dessus de 7,44 V, il vibre
            assertTrue(Double.isNaN(values[i]));
        }
        assertEquals(5, result.missing());
        assertFalse(result.truncated());
    }

    @Test
    @DisplayName("Plafond d'itérations : la suite vaut NaN et le résultat le dit ; interruption ; demandes invalides")
    void isBounded() {
        Circuit circuit = schmitt();
        Probe out = new Probe.Voltage(new Node(5));
        SweepVariable source = SweepVariable.source(0);
        Double[] families = new Double[DcSweep.MAX_CURVES];
        for (int i = 0; i < families.length; i++) {
            families[i] = 1.0e4 + i;
        }
        // Le pire cas : l'entrée change de signe à chaque point, et chaque point est un basculement à refaire.
        int[] calls = {0};
        SweepVariable flipping = (components, value) -> source.set(components, calls[0]++ / 2 % 2 == 0 ? 4.0 : -4.0);
        int[] iterations = {0};
        DcSweep.Result huge = DcSweep.run(circuit.nodeCount(), circuit.components(), new DcSweep.Request(flipping,
                new SweepAxis(-4.0, 4.0, SweepAxis.MAX_POINTS), out).withRoundTrip()
                .withFamily(SweepVariable.resistance(3), families), () -> iterations[0]++);
        assertTrue(huge.truncated());
        assertEquals(DcSweep.MAX_ITERATIONS + 1, iterations[0]);
        assertEquals(DcSweep.MAX_CURVES, huge.curves().size());
        int blanks = 0;
        for (DcSweep.Curve curve : huge.curves()) {
            for (int i = 0; i < SweepAxis.MAX_POINTS; i++) {
                blanks += (Double.isNaN(curve.forward()[0][i]) ? 1 : 0) + (Double.isNaN(curve.back()[0][i]) ? 1 : 0);
            }
        }
        assertEquals(huge.missing(), blanks);
        assertFalse(Double.isNaN(huge.curves().getFirst().forward()[0][0]));
        assertTrue(Double.isNaN(huge.curves().getLast().back()[0][0]));

        SweepAxis axis = new SweepAxis(-4.0, 4.0, 11);
        assertThrows(CancellationException.class, () -> DcSweep.run(circuit.nodeCount(), circuit.components(),
                new DcSweep.Request(source, axis, out), () -> {
                    throw new CancellationException();
                }));
        assertThrows(IllegalArgumentException.class, () -> DcSweep.run(circuit,
                new DcSweep.Request(SweepVariable.source(3), axis, out)));
        assertThrows(IllegalArgumentException.class, () -> DcSweep.run(circuit,
                new DcSweep.Request(SweepVariable.resistance(7), axis, out)), "un condensateur");
        assertThrows(IllegalArgumentException.class, () -> DcSweep.run(circuit,
                new DcSweep.Request(source, axis, new Probe.Current(3))));
        assertThrows(IllegalArgumentException.class, () -> new DcSweep.Request(source, axis));
        assertThrows(IllegalArgumentException.class,
                () -> new DcSweep.Request(source, axis, false, null, List.of(1.0), List.of(out)));
        assertThrows(IllegalArgumentException.class, () -> new SweepAxis(0.0, 1.0, 1_001));
        assertThrows(IllegalArgumentException.class, () -> new SweepAxis(1.0, 1.0, 10));
        assertThrows(IllegalArgumentException.class, () -> new SweepAxis(0.0, 1.0, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new SweepAxis(0.0, Double.NaN, 10));
    }
}
