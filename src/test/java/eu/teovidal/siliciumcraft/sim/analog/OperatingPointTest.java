package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Point de repos : amplificateurs, bascules, oscillateurs. Un circuit qui n'a pas de repos doit être refusé, jamais
 * analysé quand même.
 */
class OperatingPointTest {

    private static final BjtModel NPN = SmallSignalAnalysisTest.NPN;
    private static final MosfetModel NMOS = new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
    private static final MosfetModel PMOS = new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);

    private static SmallSignalAnalysisTest.Bench bench() {
        return new SmallSignalAnalysisTest.Bench();
    }

    private static RestPointException refused(SmallSignalAnalysisTest.Bench bench) {
        return assertThrows(RestPointException.class, () -> OperatingPoint.of(bench.circuit));
    }

    @Test
    @DisplayName("Un transitoire qui part du point de repos y reste")
    void transientStaysThere() {
        SmallSignalAnalysisTest.Bench bench = bench();
        Node out = SmallSignalAnalysisTest.commonEmitter(bench);
        OperatingPoint rest = OperatingPoint.of(bench.circuit);
        assertFalse(rest.severalStates());
        assertEquals(bench.circuit.components().size(), rest.components().size());
        AdaptiveSolver solver = new AdaptiveSolver(rest.nodeCount(), rest.components(), 0.05);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        while (solver.timeS() < 1.0) {
            solver.step(1.0 - solver.timeS(), result);
        }
        for (int i = 1; i < rest.nodeCount(); i++) {
            assertEquals(rest.solution().voltage(new Node(i)), result.solution().voltage(new Node(i)), 1.0e-5,
                    "nœud " + i);
        }
        assertEquals(0.0, rest.solution().voltage(out), 1.0e-6);
    }

    @Test
    @DisplayName("Pôles : RC, et RLC série avec son facteur de qualité")
    void modesMatchTheory() {
        SmallSignalAnalysisTest.Bench bench = bench();
        Node in = bench.input(0.0);
        Node a = bench.node();
        Node b = bench.node();
        Node c = bench.node();
        bench.resistor(in, a, 1.0e3).add(new Capacitor(a, Node.GROUND, 1.0e-6))
                .resistor(in, b, 10.0).add(new Inductor(b, c, 1.0e-3)).add(new Capacitor(c, Node.GROUND, 1.0e-7));
        List<Complex> modes = OperatingPoint.of(bench.circuit).modes();
        assertEquals(3, modes.size());
        assertTrue(modes.stream().anyMatch(mode -> mode.minus(new Complex(-1.0e3, 0.0)).magnitude() < 1.0e-6));
        double sigma = -10.0 / (2.0 * 1.0e-3);
        double omega = Math.sqrt(1.0 / (1.0e-3 * 1.0e-7) - sigma * sigma);
        for (double sign : new double[] {-1.0, 1.0}) {
            Complex expected = new Complex(sigma, sign * omega);
            assertTrue(modes.stream().anyMatch(mode -> mode.minus(expected).magnitude() < 1.0e-6 * omega),
                    modes.toString());
        }
    }

    /** Deux inverseurs CMOS tête-bêche, 5 pF sur chaque entrée. */
    private static Node[] latch(SmallSignalAnalysisTest.Bench bench, double firstV, double secondV) {
        Node vcc = bench.supply(5.0);
        Node q = bench.node();
        Node qBar = bench.node();
        bench.add(new Mosfet(q, qBar, vcc, PMOS)).add(new Mosfet(q, qBar, Node.GROUND, NMOS))
                .add(new Mosfet(qBar, q, vcc, PMOS)).add(new Mosfet(qBar, q, Node.GROUND, NMOS))
                .add(new Capacitor(q, Node.GROUND, 5.0e-12, firstV)).add(new Capacitor(qBar, Node.GROUND, 5.0e-12, secondV));
        return new Node[] {q, qBar};
    }

    @Test
    @DisplayName("Bascule : garde l'état reçu, quitte l'équilibre du milieu, et se déclare bistable")
    void latchKeepsItsState() {
        for (double[] start : new double[][] {{5.0, 0.0}, {0.0, 5.0}, {0.0, 0.0}, {2.0, 2.0}, {2.0, 2.001}}) {
            SmallSignalAnalysisTest.Bench bench = bench();
            Node[] nodes = latch(bench, start[0], start[1]);
            OperatingPoint rest = OperatingPoint.of(bench.circuit);
            double q = rest.solution().voltage(nodes[0]);
            double qBar = rest.solution().voltage(nodes[1]);
            assertTrue(rest.severalStates(), start[0] + ", " + start[1]);
            assertEquals(5.0, q + qBar, 1.0e-3);
            assertEquals(5.0, Math.abs(q - qBar), 1.0e-3, "un des deux états, pas le milieu");
            if (Math.abs(start[0] - start[1]) > 1.0) {
                assertEquals(start[0], q, 1.0e-3);
            }
        }
    }

    /** Multivibrateur astable : 47 kΩ, 10 µF, collecteurs de 1 kΩ, sous 5 V. */
    private static SmallSignalAnalysisTest.Bench astable() {
        SmallSignalAnalysisTest.Bench bench = bench();
        Node vcc = bench.supply(5.0);
        Node[] collector = {bench.node(), bench.node()};
        Node[] base = {bench.node(), bench.node()};
        for (int i = 0; i < 2; i++) {
            bench.resistor(vcc, collector[i], 1.0e3).resistor(vcc, base[i], 4.7e4)
                    .add(new Bjt(base[i], collector[i], Node.GROUND, NPN))
                    .add(new Capacitor(base[i], Node.GROUND, 5.0e-12))
                    .add(new Capacitor(collector[i], base[1 - i], 1.0e-5, i * 1.0e-3, 0.01));
        }
        return bench;
    }

    @Test
    @DisplayName("Multivibrateur astable : refusé, alors que le régime continu lui trouve un équilibre stable")
    void astableHasNoRest() {
        SmallSignalAnalysisTest.Bench bench = astable();
        Solution trap = new SteadyCircuit(bench.circuit.nodeCount(), bench.circuit.components())
                .solve(null, MnaSolver.UNWATCHED);
        assertTrue(trap.voltage(new Node(2)) < 0.2 && trap.voltage(new Node(3)) < 0.2, "deux transistors saturés");
        assertEquals(RestPointException.Kind.OSCILLATES, refused(bench).kind());
    }

    @Test
    @DisplayName("Oscillateur à relaxation à AOP, anneau de trois inverseurs, ronfleur à relais : refusés")
    void oscillatorsAreRefused() {
        SmallSignalAnalysisTest.Bench relaxation = bench();
        Node positive = relaxation.supply(12.0);
        Node negative = relaxation.supply(-12.0);
        Node plus = relaxation.node();
        Node minus = relaxation.node();
        Node out = relaxation.node();
        Node comp = relaxation.node();
        relaxation.add(new OpAmp(plus, minus, out, positive, negative, comp, OpAmpModel.TL072))
                .capacitor(comp, negative, OpAmp.COMPENSATION_F)
                .resistor(out, plus, 1.0e5).resistor(plus, Node.GROUND, 1.0e5)
                .resistor(out, minus, 1.5e4).capacitor(minus, Node.GROUND, 1.0e-7);
        assertEquals(RestPointException.Kind.OSCILLATES, refused(relaxation).kind());

        SmallSignalAnalysisTest.Bench ring = bench();
        Node vcc = ring.supply(5.0);
        Node[] stage = {ring.node(), ring.node(), ring.node()};
        for (int i = 0; i < 3; i++) {
            ring.add(new Mosfet(stage[i], stage[(i + 1) % 3], vcc, PMOS))
                    .add(new Mosfet(stage[i], stage[(i + 1) % 3], Node.GROUND, NMOS))
                    .add(new Capacitor(stage[i], Node.GROUND, 5.0e-12));
        }
        RestPointException ringing = refused(ring);
        assertEquals(RestPointException.Kind.OSCILLATES, ringing.kind());

        // Le contact NC alimente la bobine : il s'ouvre dès qu'elle colle. NO court-circuiterait l'alimentation.
        SmallSignalAnalysisTest.Bench buzzer = bench();
        Node supply = buzzer.supply(12.0);
        Node coil = buzzer.node();
        Node free = buzzer.node();
        buzzer.add(new Relay(coil, Node.GROUND, supply, coil, free, 12.0))
                .resistor(free, Node.GROUND, 1.0e3);
        assertEquals(RestPointException.Kind.OSCILLATES, refused(buzzer).kind());
    }

    @Test
    @DisplayName("Oscillateur à pont de Wien : refusé avec sa fréquence, 1/(2π·RC) ; accepté sous le gain de 3")
    void wienBridge() {
        for (double feedbackOhm : new double[] {2.2e4, 1.8e4}) {
            SmallSignalAnalysisTest.Bench bench = bench();
            Node positive = bench.supply(12.0);
            Node negative = bench.supply(-12.0);
            Node plus = bench.node();
            Node minus = bench.node();
            Node out = bench.node();
            Node comp = bench.node();
            Node middle = bench.node();
            bench.add(new OpAmp(plus, minus, out, positive, negative, comp, OpAmpModel.TL072))
                    .capacitor(comp, negative, OpAmp.COMPENSATION_F)
                    .resistor(out, minus, feedbackOhm).resistor(minus, Node.GROUND, 1.0e4)
                    .resistor(out, middle, 1.0e4).capacitor(middle, plus, 1.0e-8)
                    .resistor(plus, Node.GROUND, 1.0e4).capacitor(plus, Node.GROUND, 1.0e-8);
            if (feedbackOhm > 2.0e4) {
                double expected = 1.0 / (2.0 * Math.PI * 1.0e4 * 1.0e-8);
                RestPointException failure = refused(bench);
                assertEquals(RestPointException.Kind.OSCILLATES, failure.kind());
                assertEquals(expected, failure.hertz().orElseThrow(), 0.02 * expected);
            } else {
                assertFalse(OperatingPoint.of(bench.circuit).severalStates());
            }
        }
    }

    @Test
    @DisplayName("Résonance de facteur de qualité 10 000 devant une diode : posée en peu de pas, pas prise pour un oscillateur")
    void highQualityResonanceSettles() {
        SmallSignalAnalysisTest.Bench bench = bench();
        Node in = bench.input(5.0);
        Node tank = bench.node();
        Node out = bench.node();
        bench.resistor(in, tank, 1.0e6).add(new Inductor(tank, Node.GROUND, 1.0e-3)).add(
                new Capacitor(tank, Node.GROUND, 1.0e-7)).add(new Diode(tank, out, 2.52e-9, 1.752))
                .resistor(out, Node.GROUND, 1.0e6);
        int[] solves = {0};
        OperatingPoint rest = OperatingPoint.of(bench.circuit.nodeCount(), bench.circuit.components(),
                () -> solves[0]++);
        assertEquals(0.0, rest.solution().voltage(tank), 1.0e-6);
        assertTrue(solves[0] < 1_500, solves[0] + " résolutions");
    }

    @Test
    @DisplayName("Relais : l'armature va où sa bobine l'envoie, un relais déjà collé le reste entre les deux seuils")
    void relayArmature() {
        for (double[] scenario : new double[][] {{12.0, 0.0, 1.0}, {5.0, 0.0, 0.0}, {5.0, 1.0, 1.0}, {2.0, 1.0, 0.0}}) {
            SmallSignalAnalysisTest.Bench bench = bench();
            Node coil = bench.supply(scenario[0]);
            Node contactSupply = bench.supply(5.0);
            Node closed = bench.node();
            Node open = bench.node();
            Relay relay = new Relay(coil, Node.GROUND, contactSupply, closed, open, 12.0)
                    .withMemory(List.of(scenario[1], scenario[1])).withState(scenario[1] * 12.0e-3);
            bench.add(relay).resistor(closed, Node.GROUND, 1.0e3).resistor(open, Node.GROUND, 1.0e3);
            OperatingPoint rest = OperatingPoint.of(bench.circuit);
            assertEquals(5.0 * scenario[2], rest.solution().voltage(open), 1.0e-2, scenario[0] + " V");
            Relay at = (Relay) rest.components().get(2);
            assertEquals(scenario[2], at.position());
            assertEquals(scenario[0] / relay.coilOhm(), at.state(), 1.0e-9);
        }
    }

    @Test
    @DisplayName("Un nœud entre deux condensateurs a une tension ; un nœud flottant et une source en boucle sont signalés")
    void wiringFaults() {
        SmallSignalAnalysisTest.Bench series = bench();
        Node top = series.input(10.0);
        Node middle = series.node();
        series.capacitor(top, middle, 1.0e-6).capacitor(middle, Node.GROUND, 1.0e-6);
        assertEquals(5.0, OperatingPoint.of(series.circuit).solution().voltage(middle), 1.0e-6);
        assertEquals(0.5, series.analysis().transfer(1.0, new Probe.Voltage(middle), null).re(), 1.0e-9);

        SmallSignalAnalysisTest.Bench floating = bench();
        floating.resistor(floating.input(1.0), Node.GROUND, 1.0e3).resistor(floating.node(), floating.node(), 1.0e3);
        assertSame(SingularMatrixException.Kind.FLOATING_NODES, assertThrows(SingularMatrixException.class,
                () -> OperatingPoint.of(floating.circuit)).kind());
        SmallSignalAnalysisTest.Bench loop = bench();
        loop.add(new VoltageSource(loop.supply(5.0), Node.GROUND, 3.0));
        assertSame(SingularMatrixException.Kind.VOLTAGE_SOURCE_LOOP, assertThrows(SingularMatrixException.class,
                () -> OperatingPoint.of(loop.circuit)).kind());
    }

    @Test
    @DisplayName("La recherche s'interrompt, et un oscillateur ne coûte pas plus qu'un nombre borné de résolutions")
    void isBounded() {
        SmallSignalAnalysisTest.Bench bench = astable();
        int[] solves = {0};
        assertThrows(RestPointException.class, () -> OperatingPoint.of(bench.circuit.nodeCount(),
                bench.circuit.components(), () -> solves[0]++));
        assertTrue(solves[0] < 60_000, solves[0] + " résolutions");
        assertThrows(CancellationException.class, () -> OperatingPoint.of(bench.circuit.nodeCount(),
                bench.circuit.components(), () -> {
                    throw new CancellationException();
                }));
    }
}
