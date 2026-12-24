package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** AOP de type LM358 : points de la fiche TI SLOS068AB, §5.5. */
class OpAmpTest {

    /** Un amplificateur alimenté, avec son condensateur interne. */
    private static final class Bench {
        final Circuit circuit = new Circuit();
        final Node positive = circuit.addNode();
        final Node plus = circuit.addNode();
        final Node minus = circuit.addNode();
        final Node out = circuit.addNode();
        final Node comp = circuit.addNode();
        AdaptiveSolver solver;
        final AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();

        Bench(double supplyV) {
            circuit.add(new VoltageSource(positive, Node.GROUND, supplyV));
            circuit.add(new OpAmp(plus, minus, out, positive, Node.GROUND, comp));
            circuit.add(new Capacitor(comp, Node.GROUND, OpAmp.COMPENSATION_F, 0.0, 0.01));
        }

        Bench input(Waveform waveform) {
            circuit.add(new VoltageSource(plus, Node.GROUND, waveform));
            return this;
        }

        Bench input(double volts) {
            circuit.add(new VoltageSource(plus, Node.GROUND, volts));
            return this;
        }

        Bench resistor(Node a, Node b, double ohms) {
            circuit.add(new Resistor(a, b, ohms));
            return this;
        }

        Bench load(double amperes) {
            circuit.add(new CurrentSource(out, Node.GROUND, amperes));
            return this;
        }

        Solution at(double timeS) {
            if (solver == null) {
                solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), 0.05);
            }
            while (timeS - solver.timeS() > timeS * 1.0e-12) {
                solver.step(timeS - solver.timeS(), result);
            }
            return result.solution();
        }

        double outputV(double timeS) {
            return at(timeS).voltage(out);
        }
    }

    private static Bench follower(double supplyV) {
        Bench bench = new Bench(supplyV);
        return bench.resistor(bench.out, bench.minus, 1.0);
    }

    @Test
    @DisplayName("Suiveur : la sortie recopie l'entrée ; gain de 11 exact à 0,1 %")
    void closedLoop() {
        assertEquals(2.0, follower(5.0).input(2.0).outputV(0.1), 1.0e-3);
        Bench gain = new Bench(12.0);
        gain.input(0.5).resistor(gain.out, gain.minus, 1.0e5).resistor(gain.minus, Node.GROUND, 1.0e4);
        assertEquals(5.5, gain.outputV(0.1), 5.5e-3);
    }

    @Test
    @DisplayName("Gain continu de 140 000")
    void openLoopGain() {
        double low = differentialV(2.0);
        double high = differentialV(8.0);
        assertEquals(1.4e5, 6.0 / (high - low), 1.4e4);
    }

    /** @return l'écart d'entrée d'un suiveur dont la sortie vaut {@code volts} */
    private static double differentialV(double volts) {
        Bench bench = follower(15.0).input(volts);
        Solution solution = bench.at(1.0);
        return solution.voltage(bench.plus) - solution.voltage(bench.minus);
    }

    @Test
    @DisplayName("Excursion haute : V+ − 1,35 V à 50 µA, − 1,4 V à 1 mA, − 1,5 V à 5 mA")
    void highSwing() {
        double[][] datasheet = {{50.0e-6, 1.35}, {1.0e-3, 1.4}, {5.0e-3, 1.5}};
        for (double[] point : datasheet) {
            Bench bench = new Bench(5.0);
            bench.input(3.0).resistor(bench.minus, Node.GROUND, 1.0e3).load(point[0]);
            assertEquals(5.0 - point[1], bench.outputV(0.01), 0.05, point[0] + " A");
        }
    }

    @Test
    @DisplayName("Excursion basse : 0,1 V à 50 µA absorbés, 0,75 V à 1 mA, quelques millivolts sur une charge à V−")
    void lowSwing() {
        double[][] datasheet = {{50.0e-6, 0.1, 0.03}, {1.0e-3, 0.75, 0.05}};
        for (double[] point : datasheet) {
            Bench bench = new Bench(5.0);
            bench.input(0.0).resistor(bench.minus, bench.positive, 1.0e5)
                    .resistor(bench.minus, Node.GROUND, 1.0e5).load(-point[0]);
            assertEquals(point[1], bench.outputV(0.01), point[2], point[0] + " A");
        }
        Bench loaded = new Bench(5.0);
        loaded.input(0.0).resistor(loaded.minus, loaded.positive, 1.0e5)
                .resistor(loaded.minus, Node.GROUND, 1.0e5).resistor(loaded.out, Node.GROUND, 1.0e4);
        assertTrue(Math.abs(loaded.outputV(0.01)) < 0.02);
    }

    @Test
    @DisplayName("Vitesse de balayage : 0,5 V/µs")
    void slewRate() {
        Bench bench = follower(15.0).input(new Waveform.Pulse(1.0, 11.0, 10.0e-6, 1.0e-9, 1.0e-9, 1.0, 2.0));
        double early = bench.outputV(14.0e-6);
        assertEquals(0.5e6, (bench.outputV(24.0e-6) - early) / 10.0e-6, 0.03e6);
        assertEquals(11.0, bench.outputV(60.0e-6), 0.01);
    }

    @Test
    @DisplayName("Produit gain-bande de 1,2 MHz : constante de temps de 1,46 µs pour un gain de 11")
    void bandwidth() {
        Bench bench = new Bench(15.0);
        // Échelon de 1 mV : loin de la saturation de l'étage d'entrée.
        bench.input(new Waveform.Pulse(0.5, 0.501, 200.0e-6, 1.0e-9, 1.0e-9, 1.0, 2.0))
                .resistor(bench.out, bench.minus, 1.0e4).resistor(bench.minus, Node.GROUND, 1.0e3);
        double before = bench.outputV(200.0e-6);
        double tauS = 11.0 / (2.0 * Math.PI * 1.2e6);
        double after = bench.outputV(200.0e-6 + tauS);
        assertEquals(1.0 - Math.exp(-1.0), (after - before) / 11.0e-3, 0.02);
    }

    @Test
    @DisplayName("Court-circuit : 30 mA fournis, 20 mA absorbés ; consommation propre de 0,3 mA")
    void currentLimits() {
        Bench shorted = new Bench(15.0);
        shorted.input(5.0).resistor(shorted.minus, Node.GROUND, 1.0e3).resistor(shorted.out, Node.GROUND, 1.0);
        assertEquals(30.0e-3, shorted.outputV(0.01), 2.0e-3);

        Bench pulled = new Bench(15.0);
        pulled.input(0.0).resistor(pulled.minus, pulled.positive, 1.0e5)
                .resistor(pulled.minus, Node.GROUND, 1.0e5).resistor(pulled.out, pulled.positive, 1.0);
        assertEquals(20.0e-3, 15.0 - pulled.outputV(0.01), 2.0e-3);

        Bench idle = follower(5.0).input(2.5);
        assertEquals(0.3e-3, Math.abs(idle.at(0.01).current(idle.circuit.voltageSources().getFirst())), 0.05e-3);
    }

    @Test
    @DisplayName("Sans alimentation, sous 2 V, entrées hors limites : le calcul aboutit et la sortie reste entre les rails")
    void staysBounded() {
        for (double supplyV : new double[] {0.0, 1.0, 2.0, 5.0, 36.0}) {
            for (double inputV : new double[] {-5.0, -0.2, 0.0, 1.0, 4.9, 40.0}) {
                double outV = follower(supplyV).input(inputV).outputV(0.02);
                assertTrue(outV > -0.7 && outV < supplyV + 0.1, supplyV + " V, " + inputV + " V : " + outV);
            }
        }
    }

    @Test
    @DisplayName("Pentes des cinq courants égales à la différence finie")
    void slopes() {
        double[][] points = {{2.0, 2.01, 5.0, 2.0, 2.0}, {3.7, 3.72, 5.0, 3.69, 3.66}, {0.0, 0.3, 5.0, -0.01, 0.12},
                {1.0, 0.5, 12.0, 10.7, 0.72}, {1.0, 0.9, 1.4, 0.1, 0.099}};
        for (double[] at : points) {
            check("entrée", OpAmp::input, at);
            check("butées", OpAmp::stops, at);
            check("source", OpAmp::source, at);
            check("puits", OpAmp::sink, at);
            check("repos", OpAmp::quiescent, at);
        }
    }

    private static void check(String name, Function<OpAmp.Point, OpAmp.Slopes> stage, double[] at) {
        OpAmp.Slopes slopes = stage.apply(point(at, 0, 0.0));
        double[] actual = {slopes.p(), slopes.n(), slopes.s(), slopes.c(), slopes.o()};
        double d = 1.0e-7;
        for (int k = 0; k < actual.length; k++) {
            double expected = (stage.apply(point(at, k, d)).currentA()
                    - stage.apply(point(at, k, -d)).currentA()) / (2.0 * d);
            assertEquals(expected, actual[k], 1.0e-8 + 1.0e-5 * Math.abs(expected),
                    name + ", tension " + k + ", " + java.util.Arrays.toString(at));
        }
    }

    private static OpAmp.Point point(double[] at, int moved, double by) {
        double[] v = at.clone();
        v[moved] += by;
        return new OpAmp.Point(v[0], v[1], v[2], v[3], v[4]);
    }

    @Test
    @DisplayName("Oscillateur à relaxation : période 2·R·C·ln 3, et un coût raisonnable")
    void relaxationOscillator() {
        // Alimentation simple de 12 V, seuils pris sur un point milieu de 6 V.
        Bench bench = new Bench(12.0);
        Node middle = bench.circuit.addNode();
        bench.circuit.add(new VoltageSource(middle, Node.GROUND, 6.0));
        bench.resistor(bench.out, bench.plus, 1.0e5).resistor(bench.plus, middle, 1.0e5)
                .resistor(bench.out, bench.minus, 1.0e5);
        bench.circuit.add(new Capacitor(bench.minus, Node.GROUND, 1.0e-7, 0.0, 0.01));
        bench.at(0.05);
        int rises = 0;
        double first = 0.0;
        double last = 0.0;
        double before = bench.result.solution().voltage(bench.out);
        int steps = 0;
        while (bench.solver.timeS() < 0.45) {
            bench.solver.step(0.45 - bench.solver.timeS(), bench.result);
            steps++;
            double now = bench.result.solution().voltage(bench.out);
            if (before < 6.0 && now >= 6.0) {
                last = bench.solver.timeS();
                if (rises++ == 0) {
                    first = last;
                }
            }
            before = now;
        }
        double periodS = (last - first) / (rises - 1);
        // Sortie dissymétrique (0,0 à 10,6 V autour de 6 V) : période calculée avec ces deux niveaux.
        double high = 10.65;
        double low = 0.08;
        double up = (6.0 + high) / 2.0;
        double down = (6.0 + low) / 2.0;
        double expected = 1.0e-2 * (Math.log((high - down) / (high - up)) + Math.log((up - low) / (down - low)));
        assertEquals(expected, periodS, 0.03 * expected);
        assertTrue(steps / (double) rises < 400, steps + " pas pour " + rises + " périodes");
    }

    @Test
    @DisplayName("LTspice tr8 : gain de 3 en balayage, 2 kΩ et 1 nF, à 1 %")
    void matchesLtspice() {
        Bench bench = new Bench(12.0);
        bench.input(new Waveform.Pulse(0.5, 3.0, 10.0e-6, 1.0e-9, 1.0e-9, 60.0e-6, 1.0))
                .resistor(bench.out, bench.minus, 1.0e4).resistor(bench.minus, Node.GROUND, 5.0e3)
                .resistor(bench.out, Node.GROUND, 2.0e3);
        bench.circuit.add(new Capacitor(bench.out, Node.GROUND, 1.0e-9, 0.0, 0.01));
        double[][] reference = {{9.0e-6, 1.499867}, {12.0e-6, 2.467706}, {20.0e-6, 6.393359},
                {26.0e-6, 8.978209}, {40.0e-6, 8.999704}, {69.0e-6, 8.999704}, {72.0e-6, 8.032246},
                {80.0e-6, 4.102049}, {90.0e-6, 1.499868}, {109.0e-6, 1.499867}};
        bench.at(1.0e-6);
        for (double[] point : reference) {
            assertEquals(point[1], bench.outputV(point[0]), 1.0e-2 * point[1], "t = " + point[0]);
        }
    }
}
