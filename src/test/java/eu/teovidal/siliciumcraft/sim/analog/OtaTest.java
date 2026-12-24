package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** OTA de type LM13700 : fiche TI SNOSBW2F (§6.4 et figures), équations, montages et références LTspice. */
class OtaTest {

    private static final double RAIL_V = 12.0;
    private static final double V_T = 25.85e-3;

    /** Montage à OTA sous deux rails. */
    private static final class Bench {
        final Circuit circuit = new Circuit();
        final Node positive = circuit.addNode();
        final Node negative = circuit.addNode();
        final VoltageSource supply;
        AdaptiveSolver solver;
        final AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();

        Bench(double railV) {
            supply = new VoltageSource(positive, Node.GROUND, railV);
            circuit.add(supply);
            circuit.add(new VoltageSource(negative, Node.GROUND, -railV));
        }

        Node node() {
            return circuit.addNode();
        }

        /** @return un nœud à cette tension */
        Node source(Waveform waveform) {
            Node node = node();
            circuit.add(new VoltageSource(node, Node.GROUND, waveform));
            return node;
        }

        Node source(double volts) {
            return source(new Waveform.Constant(volts));
        }

        Bench resistor(Node a, Node b, double ohms) {
            circuit.add(new Resistor(a, b, ohms));
            return this;
        }

        Bench capacitor(Node a, Node b, double farads, double volts) {
            circuit.add(new Capacitor(a, b, farads, volts, 0.01));
            return this;
        }

        /** @return une commande réglée par une source de courant idéale */
        Node biasedAt(double amperes) {
            Node bias = node();
            circuit.add(new CurrentSource(Node.GROUND, bias, amperes));
            return bias;
        }

        /** @return une commande reliée à la masse par une résistance */
        Node biasedBy(double ohms) {
            Node bias = node();
            resistor(Node.GROUND, bias, ohms);
            return bias;
        }

        Bench ota(Node plus, Node minus, Node bias, Node out) {
            circuit.add(new Ota(plus, minus, bias, out, positive, negative));
            return this;
        }

        /** L'OTA et sa capacité de sortie, comme dans l'éditeur ; la sortie part de {@code outV}. */
        Bench otaWithOutput(Node plus, Node minus, Node bias, Node out, double outV) {
            return ota(plus, minus, bias, out).capacitor(out, negative, Ota.OUTPUT_F, outV + RAIL_V);
        }

        Bench opAmp(Node plus, Node minus, Node out) {
            Node comp = node();
            circuit.add(new OpAmp(plus, minus, out, positive, negative, comp, OpAmpModel.TL072));
            return capacitor(comp, negative, OpAmp.COMPENSATION_F, RAIL_V);
        }

        Solution dc() {
            return MnaSolver.solveDc(circuit);
        }

        Solution at(double timeS, double maxStepS) {
            if (solver == null) {
                solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), maxStepS);
            }
            while (timeS - solver.timeS() > timeS * 1.0e-12) {
                solver.step(timeS - solver.timeS(), result);
            }
            return result.solution();
        }
    }

    // ---- Fiche technique --------------------------------------------------------------

    /** Courant de sortie dans un court-circuit à la masse. */
    private static double shortedA(double railV, double biasA, double inputV) {
        Bench bench = new Bench(railV);
        Node out = bench.node();
        VoltageSource meter = new VoltageSource(out, Node.GROUND, 0.0);
        bench.circuit.add(meter);
        bench.ota(bench.source(inputV), Node.GROUND, bench.biasedAt(biasA), out);
        return bench.dc().current(meter);
    }

    @Test
    @DisplayName("Loi à grand signal : I_out = I_ABC · tanh(v / 2·V_T) à 0,1 %, de 1 µA à 2 mA")
    void largeSignalLaw() {
        for (double biasA : new double[] {1.0e-6, 1.0e-5, 5.0e-4, 2.0e-3}) {
            for (double inputV : new double[] {-1.0, -0.1, -0.03, -1.0e-3, 1.0e-3, 0.03, 0.1, 1.0}) {
                double expected = biasA * Math.tanh(inputV / (2.0 * V_T));
                assertEquals(expected, shortedA(15.0, biasA, inputV), 1.0e-3 * Math.abs(expected),
                        biasA + " A, " + inputV + " V");
            }
        }
    }

    @Test
    @DisplayName("Fiche §6.4 : gm de 9,6 mS et 500 µA de crête à I_ABC = 500 µA")
    void transconductance() {
        assertEquals(9.6e-3, shortedA(15.0, 500.0e-6, 1.0e-4) / 1.0e-4, 0.1e-3);
        assertEquals(500.0e-6, shortedA(15.0, 500.0e-6, 0.5), 1.0e-6);
        assertEquals(5.0e-6, shortedA(15.0, 5.0e-6, 0.5), 1.0e-8);
    }

    @Test
    @DisplayName("Fiche fig. 10 : tension de commande de 0,98 V à 0,1 µA, 1,23 V à 10 µA, 1,49 V à 1 mA")
    void biasVoltage() {
        double[][] datasheet = {{1.0e-7, 0.98}, {1.0e-6, 1.11}, {1.0e-5, 1.23}, {1.0e-4, 1.36}, {1.0e-3, 1.49}};
        for (double[] point : datasheet) {
            Bench bench = new Bench(15.0);
            Node bias = bench.biasedAt(point[0]);
            Node out = bench.node();
            bench.ota(Node.GROUND, Node.GROUND, bias, out).resistor(out, Node.GROUND, 1.0e4);
            assertEquals(point[1], bench.dc().voltage(bias) + 15.0, 0.02, point[0] + " A");
        }
    }

    @Test
    @DisplayName("Fiche §6.4 : sortie à vide de −14,4 à +14,2 V sous ±15 V, 1,3 mA consommés à 500 µA")
    void outputRangeAndSupply() {
        for (double sign : new double[] {1.0, -1.0}) {
            Bench bench = new Bench(15.0);
            Node out = bench.node();
            bench.ota(bench.source(sign), Node.GROUND, bench.biasedAt(500.0e-6), out);
            assertEquals(sign > 0.0 ? 14.2 : -14.4, bench.dc().voltage(out), 0.02);
        }
        Bench idle = new Bench(15.0);
        Node out = idle.node();
        idle.ota(Node.GROUND, Node.GROUND, idle.biasedAt(500.0e-6), out).resistor(out, Node.GROUND, 1.0e3);
        assertEquals(1.3e-3, -idle.dc().current(idle.supply), 0.01e-3);
    }

    @Test
    @DisplayName("Fiche §6.4 et fig. 12 : 26 kΩ entre les entrées à 500 µA, 1,6 MΩ en sortie à 1 mA")
    void inputAndOutputResistance() {
        double[] inputA = new double[2];
        double[] outputA = new double[2];
        for (int i = 0; i < 2; i++) {
            Bench bench = new Bench(15.0);
            VoltageSource input = new VoltageSource(bench.node(), Node.GROUND, i * 1.0e-3);
            bench.circuit.add(input);
            Node out = bench.source(0.0);
            bench.ota(input.plus(), Node.GROUND, bench.biasedAt(500.0e-6), out);
            inputA[i] = bench.dc().current(input);

            Bench loaded = new Bench(15.0);
            VoltageSource output = new VoltageSource(loaded.node(), Node.GROUND, i * 5.0);
            loaded.circuit.add(output);
            loaded.ota(Node.GROUND, Node.GROUND, loaded.biasedAt(1.0e-3), output.plus());
            outputA[i] = loaded.dc().current(output);
        }
        assertEquals(26.0e3, 1.0e-3 / Math.abs(inputA[1] - inputA[0]), 0.5e3);
        assertEquals(1.6e6, 5.0 / Math.abs(outputA[1] - outputA[0]), 0.05e6);
    }

    @Test
    @DisplayName("Mode commun : hors de −10,35 à +11 V sous ±12 V, la sortie s'éteint")
    void commonMode() {
        for (double[] point : new double[][] {{-10.0, 1.0}, {10.5, 1.0}, {-11.0, 0.0}, {11.6, 0.0}}) {
            Bench bench = new Bench(RAIL_V);
            Node out = bench.node();
            VoltageSource meter = new VoltageSource(out, Node.GROUND, 0.0);
            bench.circuit.add(meter);
            bench.ota(bench.source(point[0]), bench.source(point[0] - 0.5), bench.biasedAt(1.0e-4), out);
            assertEquals(point[1] * 1.0e-4, bench.dc().current(meter), 1.0e-6, point[0] + " V");
        }
    }

    // ---- Linéarisation -----------------------------------------------------------------

    /** Points {p, n, b, o, s} : milieu, limites de mode commun, sortie en butée, commande au-delà du coude. */
    private static final double[][] POINTS = {{12.0, 12.01, 1.4, 12.0, 24.0}, {12.03, 12.0, 1.3, 23.15, 24.0},
            {12.0, 12.05, 1.45, 0.65, 24.0}, {1.6, 1.65, 1.35, 5.0, 24.0}, {23.02, 22.98, 1.35, 9.0, 24.0},
            {12.0, 12.0, 1.9, 12.0, 24.0}, {2.0, 2.02, 1.2, 1.0, 3.1}, {12.0, 12.02, 1.4, 23.6, 24.0}};

    private static final List<Function<Ota.Branches, Ota.Slopes>> BRANCHES = List.of(Ota.Branches::control,
            Ota.Branches::plusBase, Ota.Branches::minusBase, Ota.Branches::source, Ota.Branches::sink,
            Ota.Branches::supply);

    @Test
    @DisplayName("Pentes des six branches égales à la différence finie")
    void slopes() {
        double d = 1.0e-7;
        for (double[] at : POINTS) {
            for (int branch = 0; branch < BRANCHES.size(); branch++) {
                Function<Ota.Branches, Ota.Slopes> of = BRANCHES.get(branch);
                Ota.Slopes slopes = of.apply(Ota.branches(point(at, 0, 0.0)));
                double[] actual = {slopes.p(), slopes.n(), slopes.b(), slopes.o(), slopes.s()};
                for (int k = 0; k < actual.length; k++) {
                    double expected = (of.apply(Ota.branches(point(at, k, d))).currentA()
                            - of.apply(Ota.branches(point(at, k, -d))).currentA()) / (2.0 * d);
                    assertEquals(expected, actual[k], 1.0e-9 + 1.0e-5 * Math.abs(expected),
                            "branche " + branch + ", tension " + k + ", " + Arrays.toString(at));
                }
            }
        }
    }

    private static Ota.Point point(double[] at, int moved, double by) {
        double[] v = at.clone();
        v[moved] += by;
        return new Ota.Point(v[0], v[1], v[2], v[3], v[4]);
    }

    @Test
    @DisplayName("Les courants des six broches s'annulent, et la puissance dissipée est celle qu'elles apportent")
    void currentsBalance() {
        for (double[] at : POINTS) {
            Circuit circuit = new Circuit();
            VoltageSource[] pins = new VoltageSource[6];
            double[] volts = {at[0], at[1], at[2], at[3], at[4], 0.0};
            for (int i = 0; i < pins.length; i++) {
                pins[i] = new VoltageSource(circuit.addNode(), Node.GROUND, volts[i] - 12.0);
                circuit.add(pins[i]);
            }
            Ota ota = new Ota(pins[0].plus(), pins[1].plus(), pins[2].plus(), pins[3].plus(), pins[4].plus(),
                    pins[5].plus());
            circuit.add(ota);
            Solution solution = MnaSolver.solveDc(circuit);
            double sumA = 0.0;
            double largestA = 0.0;
            double powerW = 0.0;
            for (VoltageSource pin : pins) {
                double enteringA = -solution.current(pin);
                sumA += enteringA;
                largestA = Math.max(largestA, Math.abs(enteringA));
                powerW += enteringA * solution.voltage(pin.plus());
            }
            assertEquals(0.0, sumA, 1.0e-9 * largestA, Arrays.toString(at));
            assertTrue(powerW > 0.0);
            assertEquals(powerW, ota.stress(solution).powerW(), 1.0e-6 * powerW, Arrays.toString(at));
        }
    }

    @Test
    @DisplayName("Sans alimentation ou hors limites : le calcul aboutit, la sortie reste entre les rails")
    void staysBounded() {
        for (double railV : new double[] {0.0, 1.0, 2.0, 5.0, 12.0, 18.0}) {
            for (double inputV : new double[] {-30.0, -12.0, -5.0, 0.0, 5.0, 11.5, 30.0}) {
                for (double biasV : new double[] {-30.0, -12.0, 0.0, 12.0}) {
                    for (double loadOhm : new double[] {1.0, 1.0e3, 1.0e12}) {
                        Bench bench = new Bench(railV);
                        Node bias = bench.node();
                        Node out = bench.node();
                        bench.resistor(bench.source(biasV), bias, 1.0e4)
                                .ota(bench.source(inputV), Node.GROUND, bias, out)
                                .resistor(out, Node.GROUND, loadOhm);
                        double outV = bench.dc().voltage(out);
                        assertTrue(outV > -railV - 0.7 && outV < railV + 0.1, "±" + railV + " V, entrée " + inputV
                                + " V, commande " + biasV + " V, " + loadOhm + " Ω : " + outV);
                    }
                }
            }
        }
    }

    // ---- Montages ------------------------------------------------------------------------

    /** Amplitude d'un sinus après {@code settle} périodes : moitié de l'écart entre maximum et minimum. */
    private static double amplitude(Bench bench, Node out, double hertz, int settle) {
        bench.at(settle / hertz, 0.02 / hertz);
        double high = Double.NEGATIVE_INFINITY;
        double low = Double.POSITIVE_INFINITY;
        while (bench.solver.timeS() < (settle + 1.0) / hertz) {
            bench.solver.step(0.02 / hertz, bench.result);
            double volts = bench.result.solution().voltage(out);
            high = Math.max(high, volts);
            low = Math.min(low, volts);
        }
        return (high - low) / 2.0;
    }

    /** Ampli commandé : 1 V ramené à 10 mV à l'entrée, courant de sortie converti par un TL072 et 10 kΩ. */
    private static double amplifierV(double biasA) {
        Bench bench = new Bench(RAIL_V);
        Node plus = bench.node();
        Node sum = bench.node();
        Node out = bench.node();
        bench.resistor(bench.source(new Waveform.Sine(0.0, 1.0, 1.0e3)), plus, 9.9e4)
                .resistor(plus, Node.GROUND, 1.0e3)
                .otaWithOutput(plus, Node.GROUND, bench.biasedAt(biasA), sum, 0.0)
                .opAmp(Node.GROUND, sum, out).resistor(out, sum, 1.0e4);
        return amplitude(bench, out, 1.0e3, 2);
    }

    @Test
    @DisplayName("Ampli commandé : gain proportionnel à I_ABC sur 60 dB, à 1 %")
    void voltageControlledAmplifier() {
        for (double biasA : new double[] {5.0e-7, 5.0e-6, 5.0e-5, 5.0e-4}) {
            // La résistance d'entrée de l'OTA, 4·β·V_T / I_ABC, charge un peu le pont de 990 Ω.
            double inputV = 0.01 / (1.0 + 990.0 * biasA / (4.0 * 125.0 * V_T));
            // Première harmonique et crête d'une tangente hyperbolique : la crête est celle de la loi.
            double expected = biasA * Math.tanh(inputV / (2.0 * V_T)) * 1.0e4;
            assertEquals(expected, amplifierV(biasA), 0.01 * expected, biasA + " A");
        }
    }

    /** Filtre passe-bas OTA-C : entrée et retour divisés par 455, 1 nF, suiveur TL072. */
    private static double filterV(double biasA, double hertz) {
        Bench bench = new Bench(RAIL_V);
        Node plus = bench.node();
        Node minus = bench.node();
        Node cap = bench.node();
        Node out = bench.node();
        bench.resistor(bench.source(new Waveform.Sine(0.0, 1.0, hertz)), plus, 1.0e5)
                .resistor(plus, Node.GROUND, 220.0).resistor(minus, Node.GROUND, 220.0)
                .otaWithOutput(plus, minus, bench.biasedAt(biasA), cap, 0.0)
                .capacitor(cap, Node.GROUND, 1.0e-9, 0.0).opAmp(cap, out, out).resistor(out, minus, 1.0e5);
        return amplitude(bench, out, hertz, 5);
    }

    @Test
    @DisplayName("Filtre OTA-C : coupure à g_m·k / (2π·C), qui suit I_ABC sur une décade, à 1 %")
    void voltageControlledFilter() {
        for (double biasA : new double[] {4.0e-5, 4.0e-4}) {
            // Pont de 100 kΩ et 220 Ω, chargé par la moitié de la résistance d'entrée de l'OTA.
            double lowerOhm = 1.0 / (1.0 / 220.0 + biasA / (2.0 * 125.0 * V_T));
            double loopS = biasA / (2.0 * V_T) * lowerOhm / (1.0e5 + lowerOhm);
            double cutoffHz = loopS / (2.0 * Math.PI * (1.0e-9 + Ota.OUTPUT_F));
            for (double octave : new double[] {0.25, 1.0, 4.0}) {
                // La résistance de sortie, 1,6 kV / I_ABC, coûte 1,5 % de gain dans la bande passante.
                double expected = loopS / Math.hypot(loopS + biasA / 1.6e3, loopS * octave);
                assertEquals(expected, filterV(biasA, octave * cutoffHz), 0.01 * expected,
                        biasA + " A, " + octave + " × la coupure");
            }
        }
    }

    // ---- LTspice 26.1.1 --------------------------------------------------------------------

    /**
     * nl9-ota-transfer.asc : mêmes équations, écrites en sources comportementales. Cette référence prouve le code et
     * le solveur, pas la ressemblance avec la puce. {entrée, sortie sur 10 kΩ, sur 100 kΩ, sur 1 MΩ à faible I_ABC}
     */
    private static final double[][] TRANSFER_V = {{-1.0, -4.9157355, -11.3763309, -4.8974304},
            {-0.1, -4.6838138, -11.3731294, -4.6967137}, {-0.05, -3.5496584, -11.3536414, -3.6592831},
            {-0.02, -1.6990391, -11.2793601, -1.8041988}, {-0.005, -0.4406058, -4.2875040, -0.4718128},
            {0.005, 0.4406058, 4.2875040, 0.4718128}, {0.02, 1.6990391, 11.0813719, 1.8041988},
            {0.05, 3.5496584, 11.1542312, 3.6592831}, {0.1, 4.6838138, 11.1735810, 4.6967137},
            {1.0, 4.9157355, 11.1767644, 4.8974304}};

    @Test
    @DisplayName("LTspice nl9 : caractéristique de transfert sur trois charges, à 0,1 %")
    void transferMatchesLtspice() {
        double[][] loads = {{2.14e4, 1.0e4}, {2.14e4, 1.0e5}, {2.2e6, 1.0e6}};
        for (double[] point : TRANSFER_V) {
            for (int i = 0; i < loads.length; i++) {
                Bench bench = new Bench(RAIL_V);
                Node plus = bench.node();
                Node minus = bench.node();
                Node out = bench.node();
                Node bias = bench.biasedBy(loads[i][0]);
                bench.resistor(bench.source(point[0]), plus, 1.0e3).resistor(minus, Node.GROUND, 1.0e3)
                        .ota(plus, minus, bias, out).resistor(out, Node.GROUND, loads[i][1]);
                Solution solution = bench.dc();
                assertEquals(point[i + 1], solution.voltage(out), 1.0e-3 * Math.abs(point[i + 1]),
                        point[0] + " V, charge " + loads[i][1]);
                if (i == 0) {
                    assertEquals(-10.5520935, solution.voltage(bias), 1.0e-3);
                }
            }
        }
    }

    /**
     * nl10-ota-transistors.asc : le schéma interne de la fiche (fig. 16), transistor par transistor, avec des
     * bipolaires génériques. Cette référence est indépendante du macromodèle : elle prouve sa loi et le partage du
     * courant entre les rails, à 1,5 % (gain fini des miroirs). La tolérance est de 3 % sur 100 kΩ : ces bipolaires
     * n'ont pas d'effet Early, et le macromodèle a la résistance de sortie de la figure 12 (3,3 MΩ ici). Les butées
     * de la sortie dépendent des transistors de la puce : 0,25 V.
     * {entrée, sortie sur 10 kΩ, sur 100 kΩ, courant de V+ sur 100 kΩ}
     */
    private static final double[][] TRANSISTORS = {{-1.0, -4.887988, -11.225804, 9.779837e-4},
            {-0.1, -4.687948, -11.225215, 9.779837e-4}, {-0.05, -3.653421, -11.221051, 9.779837e-4},
            {-0.02, -1.801744, -11.198250, 9.779837e-4}, {-0.005, -0.470990, -4.709895, 9.779837e-4},
            {0.005, 0.471606, 4.716057, 9.779837e-4}, {0.02, 1.802360, 11.198199, 9.097296e-4},
            {0.05, 3.654037, 11.221166, 7.247916e-4}, {0.1, 4.688564, 11.225386, 6.213811e-4},
            {1.0, 4.888604, 11.225983, 6.013831e-4}};

    @Test
    @DisplayName("LTspice nl10 : même loi que le schéma à transistors de la fiche, à 1,5 % (3 % sur 100 kΩ)")
    void lawMatchesTransistorSchematic() {
        for (double[] point : TRANSISTORS) {
            for (int i = 0; i < 2; i++) {
                Bench bench = new Bench(RAIL_V);
                Node out = bench.node();
                bench.ota(bench.source(point[0]), Node.GROUND, bench.biasedBy(2.14e4), out)
                        .resistor(out, Node.GROUND, i == 0 ? 1.0e4 : 1.0e5);
                Solution solution = bench.dc();
                double expectedV = point[i + 1];
                double toleranceV = Math.abs(expectedV) > 11.0 ? 0.25 : (i == 0 ? 0.015 : 0.03) * Math.abs(expectedV);
                assertEquals(expectedV, solution.voltage(out), toleranceV, point[0] + " V, charge " + i);
                if (i == 1) {
                    // Le modèle ajoute 0,3 mA de repos, que le schéma simplifié n'explique pas.
                    assertEquals(point[3], -solution.current(bench.supply) - 0.3e-3, 0.015 * 9.8e-4, point[0] + " V");
                }
            }
        }
    }

    /** tr11-ota-follower.asc : mêmes équations que le code. Montée limitée à I_ABC / C, puis τ = C / g_m = 2,3 µs. */
    @Test
    @DisplayName("LTspice tr11 : filtre OTA-C à gain unité sur un créneau de ±1 V, à 1 %")
    void followerMatchesLtspice() {
        Bench bench = new Bench(RAIL_V);
        Node plus = bench.node();
        Node out = bench.node();
        bench.resistor(bench.source(new Waveform.Pulse(-1.0, 1.0, 100.0e-6, 1.0e-6, 1.0e-6, 300.0e-6, 600.0e-6)),
                plus, 1.0e3).otaWithOutput(plus, out, bench.biasedBy(2.14e5), out, -1.0)
                .capacitor(out, Node.GROUND, 2.2e-9, -1.0);
        double[][] reference = {{99e-6, -1.000374}, {120e-6, -0.547964}, {140e-6, -0.095248}, {170e-6, 0.583585},
                {190e-6, 0.986895}, {200e-6, 0.999401}, {210e-6, 0.999559}, {390e-6, 0.999561}, {420e-6, 0.566360},
                {450e-6, -0.118103}, {480e-6, -0.802251}, {500e-6, -1.000191}, {510e-6, -1.000372}};
        for (double[] point : reference) {
            // Pas de 0,5 µs : au repos, un pas plus long enjamberait le front. Tolérance : 1 % du créneau de 1 V.
            assertEquals(point[1], bench.at(point[0], 5.0e-7).voltage(out), 0.01, "t = " + point[0]);
        }
    }

    /**
     * tr12-ota-vco.asc : mêmes équations que le code. Deux OTA, triangle et carré ; instants en fraction de période
     * depuis le troisième front montant.
     */
    @Test
    @DisplayName("LTspice tr12 : oscillateur triangle à deux OTA, 1 133,4 Hz et forme d'onde à 1 %")
    void oscillatorMatchesLtspice() {
        Bench probe = oscillator(1.06e5, false);
        double[] rises = risingEdges(probe, 6);
        double referenceHz = 1133.406435;
        assertEquals(referenceHz, 4.0 / (rises[5] - rises[1]), 0.01 * referenceHz);

        double[][] reference = {{0.10, 2.376368, -1.361495}, {0.25, 2.376368, -0.033108}, {0.40, 2.376368, 1.294177},
                {0.60, -2.403615, 1.360066}, {0.75, -2.403615, 0.006217}, {0.90, -2.403615, -1.346509}};
        Bench bench = oscillator(1.06e5, false);
        for (double[] point : reference) {
            Solution solution = bench.at(rises[2] + point[0] / referenceHz, 1.0e-4);
            assertEquals(point[1], solution.voltage(SQUARE), 0.01 * Math.abs(point[1]), "carré " + point[0]);
            assertEquals(point[2], solution.voltage(TRIANGLE), 0.01 * 2.25, "triangle " + point[0]);
        }
    }

    @Test
    @DisplayName("Oscillateur à deux OTA et suiveur : fréquence proportionnelle à I_ABC, à 1 % sur une décade")
    void oscillatorFollowsBias() {
        double[] frequencyHz = new double[2];
        for (int i = 0; i < 2; i++) {
            double[] rises = risingEdges(oscillator(i == 0 ? 1.06e5 : 1.06e6, true), 4);
            frequencyHz[i] = 2.0 / (rises[3] - rises[1]);
        }
        // I = (12 V − V_commande) / R ; la commande passe de 1,36 V à 1,23 V.
        double expected = 0.1 * (12.0 - 1.233) / (12.0 - 1.359);
        assertEquals(expected, frequencyHz[1] / frequencyHz[0], 0.01 * expected);
    }

    private static final Node SQUARE = new Node(3);
    private static final Node TRIANGLE = new Node(4);

    /**
     * U1 charge 10 nF à courant constant ; U2 et 10 kΩ forment la bascule.
     *
     * @param buffered un TL072 en suiveur lit le condensateur : sans lui, le courant de base de U2 (2 µA) s'ajoute à
     *                 celui de U1 et fausse les notes graves
     */
    private static Bench oscillator(double biasOhm, boolean buffered) {
        Bench bench = new Bench(RAIL_V);
        assertEquals(SQUARE, bench.node());
        assertEquals(TRIANGLE, bench.node());
        Node read = buffered ? bench.node() : TRIANGLE;
        if (buffered) {
            bench.opAmp(TRIANGLE, read, read);
        }
        return bench.otaWithOutput(SQUARE, Node.GROUND, bench.biasedBy(biasOhm), TRIANGLE, -1.0)
                .capacitor(TRIANGLE, Node.GROUND, 1.0e-8, -1.0)
                .otaWithOutput(SQUARE, read, bench.biasedBy(4.4e4), SQUARE, 0.0)
                .resistor(SQUARE, Node.GROUND, 1.0e4);
    }

    private static double[] risingEdges(Bench bench, int count) {
        double[] edges = new double[count];
        int found = 0;
        double beforeV = bench.at(1.0e-6, 1.0e-4).voltage(SQUARE);
        while (found < count) {
            assertTrue(bench.solver.timeS() < 0.1, "l'oscillateur ne démarre pas");
            bench.solver.step(1.0, bench.result);
            double nowV = bench.result.solution().voltage(SQUARE);
            if (beforeV < 0.0 && nowV >= 0.0) {
                edges[found++] = bench.solver.timeS(); // un front dure moins d'une microseconde
            }
            beforeV = nowV;
        }
        return edges;
    }
}
