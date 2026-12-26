package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** JFET 2N5457 (canal N) et 2N5460 (canal P) : fiches onsemi, équations, montages et références LTspice. */
class JfetTest {

    private static final JfetModel N = JfetModel.N_2N5457;
    private static final JfetModel P = JfetModel.P_2N5460;

    /** Courants des trois broches d'un JFET dont chaque broche est tenue par une source. */
    private record PinCurrents(double gateA, double drainA, double sourceA, Stress stress) {
    }

    private static PinCurrents measure(JfetModel model, double gateV, double drainV, double sourceV) {
        Circuit circuit = new Circuit();
        VoltageSource gate = new VoltageSource(circuit.addNode(), Node.GROUND, gateV);
        VoltageSource drain = new VoltageSource(circuit.addNode(), Node.GROUND, drainV);
        VoltageSource source = new VoltageSource(circuit.addNode(), Node.GROUND, sourceV);
        Jfet jfet = new Jfet(gate.plus(), drain.plus(), source.plus(), model);
        circuit.add(gate);
        circuit.add(drain);
        circuit.add(source);
        circuit.add(jfet);
        Solution solution = MnaSolver.solveDc(circuit);
        return new PinCurrents(-solution.current(gate), -solution.current(drain), -solution.current(source),
                jfet.stress(solution));
    }

    @Test
    @DisplayName("Fiche 2N5457 : I_DSS = 3 mA, |Yfs| = 3 mS, |Yos| = 10 µS à V_DS = 15 V ; bloqué à −2 V")
    void datasheetN() {
        MosfetModel.Tangent on = N.tangentAt(0.0, 15.0);
        assertEquals(3.0e-3, on.drainCurrentA(), 1.0e-8);
        assertEquals(3.0e-3, on.transconductanceS(), 1.0e-8);
        assertEquals(10.0e-6, on.outputConductanceS(), 1.0e-10);
        assertEquals(3.0e-3, measure(N, 0.0, 15.0, 0.0).drainA(), 1.0e-8);
        assertTrue(measure(N, -2.0, 15.0, 0.0).drainA() < 1.0e-8, "V_GS(off) se mesure à 10 nA");
    }

    @Test
    @DisplayName("Fiche 2N5460 : I_DSS = −2,2 mA à V_DS = −15 V, bloqué à +2 V")
    void datasheetP() {
        assertEquals(-2.2e-3, measure(P, 0.0, -15.0, 0.0).drainA(), 1.0e-8);
        assertEquals(2.2e-3, P.tangentAt(0.0, 15.0).transconductanceS(), 1.0e-8);
        assertTrue(measure(P, 2.0, -15.0, 0.0).drainA() > -1.0e-6, "V_GS(off) se mesure à 1 µA");
    }

    @Test
    @DisplayName("Loi quadratique dans les trois régimes, canal N")
    void squareLaw() {
        double beta = N.betaAPerV2();
        double lambda = N.channelLengthModulationPerV();
        assertEquals(beta * 1.0 * (1.0 + 10.0 * lambda), measure(N, -1.0, 10.0, 0.0).drainA(), 1.0e-9); // saturé
        assertEquals(beta * 0.5 * (2.0 * 1.0 - 0.5) * (1.0 + 0.5 * lambda),
                measure(N, -1.0, 0.5, 0.0).drainA(), 1.0e-9); // linéaire
        assertEquals(0.0, measure(N, -3.0, 10.0, 0.0).drainA(), 1.0e-10); // bloqué
    }

    @Test
    @DisplayName("g_m, g_ds et pente de la grille égaux à la différence finie")
    void slopes() {
        double d = 1.0e-6;
        for (JfetModel model : new JfetModel[] {N, P}) {
            for (double vgs : new double[] {-3.0, -1.5, -0.5, 0.0, 0.4}) {
                for (double vds : new double[] {0.01, 0.3, 1.0, 5.0, 15.0}) {
                    MosfetModel.Tangent at = model.tangentAt(vgs, vds);
                    double gm = (model.tangentAt(vgs + d, vds).drainCurrentA()
                            - model.tangentAt(vgs - d, vds).drainCurrentA()) / (2.0 * d);
                    double gds = (model.tangentAt(vgs, vds + d).drainCurrentA()
                            - model.tangentAt(vgs, vds - d).drainCurrentA()) / (2.0 * d);
                    assertEquals(gm, at.transconductanceS(), 1.0e-9, "g_m, " + vgs + " V, " + vds + " V");
                    assertEquals(gds, at.outputConductanceS(), 1.0e-9, "g_ds, " + vgs + " V, " + vds + " V");
                }
            }
        }
        for (double v : new double[] {-15.0, 0.0, 0.5, 0.65}) {
            double slope = (Jfet.gateA(v + d) - Jfet.gateA(v - d)) / (2.0 * d);
            assertEquals(slope, Jfet.gateSlopeS(v), 1.0e-15 + 1.0e-6 * slope, v + " V");
        }
    }

    @Test
    @DisplayName("Les courants des trois broches s'annulent, et la puissance dissipée est celle qu'elles apportent")
    void currentsBalance() {
        double[][] volts = {{0.0, 10.0, 0.0}, {0.6, 5.0, 0.0}, {-1.0, 0.2, 0.0}, {-1.0, -4.0, 0.0},
                {0.62, 0.0, 0.0}, {-5.0, 5.0, 0.0}, {0.3, -0.35, 0.0}}; // canal N ; opposées pour un canal P
        for (JfetModel model : new JfetModel[] {N, P}) {
            double sign = model.channel().sign();
            for (double[] point : volts) {
                double[] v = {sign * point[0], sign * point[1], sign * point[2]};
                PinCurrents pins = measure(model, v[0], v[1], v[2]);
                double largestA = Math.max(Math.abs(pins.drainA), Math.max(Math.abs(pins.gateA),
                        Math.abs(pins.sourceA)));
                assertEquals(0.0, pins.gateA + pins.drainA + pins.sourceA, 1.0e-12 * (1.0 + largestA));
                double powerW = v[0] * pins.gateA + v[1] * pins.drainA + v[2] * pins.sourceA;
                assertEquals(powerW, pins.stress.powerW(), 1.0e-12 + 1.0e-6 * powerW);
            }
        }
    }

    @Test
    @DisplayName("Canal symétrique : échanger drain et source inverse le courant ; canal P : tous les signes inversés")
    void symmetries() {
        JfetModel mirrored = new JfetModel(MosfetModel.Channel.P, N.pinchOffV(), N.betaAPerV2(),
                N.channelLengthModulationPerV());
        for (double[] v : new double[][] {{-0.5, 6.0, 0.0}, {0.55, 1.0, 0.0}, {-1.0, 0.3, 0.1}}) {
            PinCurrents direct = measure(N, v[0], v[1], v[2]);
            PinCurrents swapped = measure(N, v[0], v[2], v[1]);
            assertEquals(direct.drainA, swapped.sourceA, 1.0e-9 * Math.abs(direct.drainA) + 1.0e-14);
            PinCurrents other = measure(mirrored, -v[0], -v[1], -v[2]);
            assertEquals(direct.drainA, -other.drainA, 1.0e-9 * Math.abs(direct.drainA) + 1.0e-14);
            assertEquals(direct.gateA, -other.gateA, 1.0e-9 * Math.abs(direct.gateA) + 1.0e-14);
        }
    }

    @Test
    @DisplayName("Fuite de grille en inverse : moins de 1 nA sous 15 V, comme sur la fiche")
    void gateLeakage() {
        assertTrue(Math.abs(measure(N, -15.0, 0.0, 0.0).gateA()) < 1.0e-9);
        assertTrue(Math.abs(measure(P, 20.0, 0.0, 0.0).gateA()) < 5.0e-9);
    }

    @Test
    @DisplayName("Grille poussée à +5 V par 10 kΩ : elle conduit, vers 0,6 V")
    void gateConducts() {
        for (JfetModel model : new JfetModel[] {N, P}) {
            double sign = model.channel().sign();
            Circuit circuit = new Circuit();
            Node supply = circuit.addNode();
            Node gate = circuit.addNode();
            circuit.add(new VoltageSource(supply, Node.GROUND, 5.0 * sign));
            circuit.add(new Resistor(supply, gate, 1.0e4));
            circuit.add(new Jfet(gate, Node.GROUND, Node.GROUND, model));
            assertEquals(0.62, sign * MnaSolver.solveDc(circuit).voltage(gate), 0.02);
        }
    }

    @Test
    @DisplayName("Source de courant autopolarisée : 1 kΩ donne 0,9 mA, à 3 % près de 5 à 20 V")
    void currentSource() {
        double[] currents = new double[3];
        double[] supplies = {5.0, 12.0, 20.0};
        for (int i = 0; i < supplies.length; i++) {
            Circuit circuit = new Circuit();
            VoltageSource supply = new VoltageSource(circuit.addNode(), Node.GROUND, supplies[i]);
            Node source = circuit.addNode();
            circuit.add(supply);
            circuit.add(new Jfet(Node.GROUND, supply.plus(), source, N));
            circuit.add(new Resistor(source, Node.GROUND, 1.0e3));
            currents[i] = -MnaSolver.solveDc(circuit).current(supply);
        }
        // I = β'·(2 − R·I)², avec β' = β·(1 + λ·V_DS) et V_DS = 12 − R·I : point fixe par dichotomie.
        double low = 0.0;
        double high = 2.0e-3;
        for (int i = 0; i < 60; i++) {
            double middle = (low + high) / 2.0;
            double drop = 1.0e3 * middle;
            double channelA = N.betaAPerV2() * (2.0 - drop) * (2.0 - drop)
                    * (1.0 + N.channelLengthModulationPerV() * (12.0 - drop));
            if (channelA > middle) {
                low = middle;
            } else {
                high = middle;
            }
        }
        assertEquals(low, currents[1], 1.0e-3 * low);
        assertEquals(currents[1], currents[0], 0.03 * currents[1]);
        assertEquals(currents[1], currents[2], 0.03 * currents[1]);
    }

    @Test
    @DisplayName("Interrupteur : 1 / (2·β·V_P) = 351 Ω passant, plus de 1 GΩ bloqué")
    void analogSwitch() {
        PinCurrents on = measure(N, 0.0, 1.0e-3, 0.0);
        assertEquals(351.0, 1.0e-3 / on.drainA(), 1.0);
        assertTrue(1.0 / Math.abs(measure(N, -12.0, 1.0, 0.0).drainA()) > 1.0e9);
    }

    @Test
    @DisplayName("Paramètres invalides refusés")
    void rejectsInvalidModel() {
        assertThrows(IllegalArgumentException.class, () -> new JfetModel(MosfetModel.Channel.N, -2.0, 1.0e-3, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new JfetModel(MosfetModel.Channel.N, 2.0, Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new JfetModel(MosfetModel.Channel.N, 2.0, 1.0e-3, -0.1));
    }

    // ---- LTspice 26.1.1, modèle JFET propre à LTspice : une référence indépendante du code ------------

    /**
     * nl11-jfet.asc. {V_G, drain N sur 3,3 kΩ, grille N derrière 1 kΩ, drain P, grille P (commande inversée, 2 kΩ),
     * source d'un suiveur N sur 4,7 kΩ vers −15 V, drain N sur 3,3 kΩ vers −15 V (canal à l'envers)}
     */
    private static final double[][] LTSPICE_DC = {
            {-3.0, 15.0000000, -3.0000000, -15.0000000, 3.0000000, -2.8479630, -3.2252689},
            {-2.0, 15.0000000, -2.0000000, -15.0000000, 2.0000000, -1.9201551, -2.3134821},
            {-1.5, 14.3825235, -1.5000000, -14.5471839, 1.5000000, -1.4554712, -1.9046735},
            {-1.0, 12.5452517, -1.0000000, -13.1998512, 1.0000000, -0.9903029, -1.5729724},
            {-0.5, 9.5327361, -0.5000000, -10.9906731, 0.5000000, -0.5246743, -1.1485881},
            {0.0, 5.4162633, 0.0, -7.9719264, 0.0, -0.0586075, -0.6738075},
            {0.5, 1.7102818, 0.4976996, -4.2474539, -0.4957357, 0.4078767, -0.1891553},
            {1.0, 1.5277928, 0.6290887, -3.2742543, -0.6123145, 0.8747594, 0.2995934},
            {2.0, 1.4909322, 0.6622479, -2.9979537, -0.6446679, 1.8096496, 1.2830504}};

    @Test
    @DisplayName("LTspice nl11 : canaux N et P, suiveur, canal à l'envers, grille qui conduit, à 0,1 %")
    void dcMatchesLtspice() {
        for (double[] row : LTSPICE_DC) {
            Circuit circuit = new Circuit();
            Node positive = circuit.addNode();
            Node negative = circuit.addNode();
            Node control = circuit.addNode();
            Node mirrored = circuit.addNode();
            circuit.add(new VoltageSource(positive, Node.GROUND, 15.0));
            circuit.add(new VoltageSource(negative, Node.GROUND, -15.0));
            circuit.add(new VoltageSource(control, Node.GROUND, row[0]));
            circuit.add(new VoltageSource(mirrored, Node.GROUND, -row[0]));
            Node[] measured = new Node[6];
            for (int i = 0; i < measured.length; i++) {
                measured[i] = circuit.addNode();
            }
            circuit.add(new Resistor(positive, measured[0], 3.3e3));
            circuit.add(new Resistor(control, measured[1], 1.0e3));
            circuit.add(new Jfet(measured[1], measured[0], Node.GROUND, N));
            circuit.add(new Resistor(negative, measured[2], 3.3e3));
            circuit.add(new Resistor(mirrored, measured[3], 2.0e3));
            circuit.add(new Jfet(measured[3], measured[2], Node.GROUND, P));
            circuit.add(new Resistor(measured[4], negative, 4.7e3));
            circuit.add(new Jfet(control, positive, measured[4], N));
            circuit.add(new Resistor(measured[5], negative, 3.3e3));
            circuit.add(new Jfet(control, measured[5], Node.GROUND, N));
            Solution solution = MnaSolver.solveDc(circuit);
            for (int i = 0; i < measured.length; i++) {
                assertEquals(row[i + 1], solution.voltage(measured[i]), 1.0e-5 + 1.0e-3 * Math.abs(row[i + 1]),
                        "V_G = " + row[0] + " V, mesure " + i);
            }
        }
    }

    /** tr13-jfet-sampler.asc : {instant, tension du condensateur, tension de grille} ; tolérance de 1 % de 2 V. */
    @Test
    @DisplayName("LTspice tr13 : échantillonneur à JFET, sinus de 2 V à 1 kHz, à 1 %")
    void samplerMatchesLtspice() {
        Circuit circuit = new Circuit();
        Node input = circuit.addNode();
        Node command = circuit.addNode();
        Node drain = circuit.addNode();
        Node gate = circuit.addNode();
        Node held = circuit.addNode();
        circuit.add(new VoltageSource(input, Node.GROUND, new Waveform.Sine(0.0, 2.0, 1.0e3)));
        circuit.add(new VoltageSource(command, Node.GROUND,
                new Waveform.Pulse(-12.0, 12.0, 50.0e-6, 1.0e-6, 1.0e-6, 100.0e-6, 250.0e-6)));
        circuit.add(new Resistor(input, drain, 1.0e3));
        circuit.add(new Diode(gate, command, 2.52e-9, 1.752));
        circuit.add(new Resistor(gate, input, 1.0e5));
        circuit.add(new Jfet(gate, drain, held, N));
        circuit.add(new Capacitor(held, Node.GROUND, 1.0e-8, 0.0, 0.01));
        circuit.add(new Resistor(held, Node.GROUND, 1.0e7));
        double[][] reference = {{40e-6, -0.000012, -11.512164}, {100e-6, 1.023043, 1.175822},
                {145e-6, 1.466853, 1.580562}, {200e-6, 1.520082, -11.507171}, {295e-6, 1.518639, -11.507109},
                {320e-6, 1.771096, 1.809906}, {395e-6, 1.351151, 1.226066}, {440e-6, 1.289733, -11.511276},
                {545e-6, 1.288380, -11.516313}, {560e-6, 0.499085, -0.735997}, {645e-6, -1.460689, -1.580058},
                {690e-6, -1.516380, -11.522012}, {795e-6, -1.514788, -11.522298}, {890e-6, -1.393557, -1.274596},
                {990e-6, -1.284919, -11.514567}};
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), 1.0e-6);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        for (double[] point : reference) {
            while (point[0] - solver.timeS() > 1.0e-15) {
                solver.step(point[0] - solver.timeS(), result);
            }
            assertEquals(point[1], result.solution().voltage(held), 0.02, "mémoire, t = " + point[0]);
            assertEquals(point[2], result.solution().voltage(gate), 0.01 * Math.max(2.0, Math.abs(point[2])),
                    "grille, t = " + point[0]);
        }
    }
}
