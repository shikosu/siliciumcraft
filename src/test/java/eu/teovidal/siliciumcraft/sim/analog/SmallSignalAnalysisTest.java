package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Analyse en petits signaux : théorie exacte, LTspice 26.1.1 ({@code ac1} à {@code ac7}) et mesures.
 *
 * <p>Les feuilles LTspice sont réglées à V_T = 25,85 mV (26,82 °C) et {@code reltol} 1e-9, pour que l'écart mesure le
 * solveur et non les réglages.
 */
class SmallSignalAnalysisTest {

    /** Tolérances contre LTspice, bien plus serrées que les 0,1 dB et 1° demandés. */
    private static final double TOLERANCE_DB = 0.01;
    private static final double TOLERANCE_DEG = 0.1;

    /** Résistance série des condensateurs et bobines du catalogue, en ohms. */
    private static final double SERIES_OHM = 0.01;

    /** Un montage, sa source d'essai et ce qu'on y branche. */
    static final class Bench {
        final Circuit circuit = new Circuit();
        int sourceIndex;

        Node node() {
            return circuit.addNode();
        }

        Node supply(double volts) {
            Node node = node();
            circuit.add(new VoltageSource(node, Node.GROUND, volts));
            return node;
        }

        /** Entrée du montage : la source que l'analyse fera varier. */
        Node input(double volts) {
            sourceIndex = circuit.components().size();
            return supply(volts);
        }

        Bench add(Component component) {
            circuit.add(component);
            return this;
        }

        Bench resistor(Node a, Node b, double ohms) {
            return add(new Resistor(a, b, ohms));
        }

        Bench capacitor(Node a, Node b, double farads) {
            return add(new Capacitor(a, b, farads, 0.0, SERIES_OHM));
        }

        SmallSignalAnalysis analysis() {
            return new SmallSignalAnalysis(OperatingPoint.of(circuit), sourceIndex);
        }
    }

    /**
     * Compare aux points {fréquence, dB, degrés} de LTspice, les fréquences exactes de « .ac dec 10 » étant
     * 10^(k/10). La phase est comparée à 360° près ici, et dépliée dans {@link #unwrapsPhase}.
     */
    private static void assertMatches(double[][] reference, SmallSignalAnalysis analysis, Probe output,
                                      Probe relativeTo) {
        for (double[] point : reference) {
            double hertz = Math.pow(10.0, Math.round(10.0 * Math.log10(point[0])) / 10.0);
            Complex gain = analysis.transfer(hertz, output, relativeTo);
            assertEquals(point[1], BodeCurve.decibels(gain.magnitude()), TOLERANCE_DB, "gain à " + hertz + " Hz");
            assertEquals(0.0, Math.IEEEremainder(Math.toDegrees(gain.angle()) - point[2], 360.0), TOLERANCE_DEG,
                    "phase à " + hertz + " Hz");
        }
    }

    // ---- Théorie exacte ------------------------------------------------------------------

    /** RC de 1 kHz : 1 kΩ et 159,155 nF. */
    private static Node lowPass(Bench bench, double seriesOhm) {
        Node in = bench.input(0.0);
        Node out = bench.node();
        bench.resistor(in, out, 1.0e3).add(new Capacitor(out, Node.GROUND, 1.0 / (2.0e6 * Math.PI), 0.0, seriesOhm));
        return out;
    }

    @Test
    @DisplayName("RC : gain 1/√(1 + (f/fc)²) et phase −arctan(f/fc), à 1e-12 près sur neuf décades")
    void lowPassMatchesTheory() {
        Bench bench = new Bench();
        Probe out = new Probe.Voltage(lowPass(bench, 0.0));
        SmallSignalAnalysis analysis = bench.analysis();
        for (double x = 1.0e-5; x < 1.0e4; x *= 1.7) { // f / fc
            Complex gain = analysis.transfer(1.0e3 * x, out, null);
            assertEquals(1.0, gain.magnitude() * Math.sqrt(1.0 + x * x), 1.0e-12, "f/fc = " + x);
            assertEquals(-Math.atan(x), gain.angle(), 1.0e-12, "f/fc = " + x);
        }
    }

    @Test
    @DisplayName("RC : coupure 1 kHz, −20 dB/décade, plateau à 0 dB")
    void lowPassMeasures() {
        Bench bench = new Bench();
        Probe out = new Probe.Voltage(lowPass(bench, 0.0));
        SmallSignalAnalysis analysis = bench.analysis();
        BodeCurve curve = analysis.sweep(new FrequencyGrid(1.0e-2, 1.0e6, 20), out, null);
        assertEquals(161, curve.size());
        assertEquals(1.0e-2, curve.hertz()[0]);
        assertEquals(1.0e6, curve.hertz()[160]);
        BodeMeasures measures = analysis.measure(curve, out, null);
        assertEquals(0.0, measures.maxGainDb(), 1.0e-9);
        assertEquals(1.0e-2, measures.maxGainHz(), 1.0e-6);
        assertEquals(1, measures.cutoffs().size());
        assertEquals(1.0e3, measures.cutoffs().getFirst().hertz(), 1.0e-3);
        assertFalse(measures.cutoffs().getFirst().rising());
        assertEquals(0.0, measures.startSlopeDbPerDec(), 1.0e-6);
        assertEquals(-20.0, measures.endSlopeDbPerDec(), 1.0e-3);
        assertTrue(measures.bandwidthHz().isEmpty());
    }

    /** RLC série : 10 Ω, 1 mH, 100 nF, donc f0 = 15,9 kHz et Q proche de 10. */
    private static Node resonator(Bench bench, Node in) {
        Node middle = bench.node();
        Node out = bench.node();
        bench.resistor(in, middle, 10.0).add(new Inductor(middle, out, 1.0e-3, 0.0, SERIES_OHM))
                .capacitor(out, Node.GROUND, 1.0e-7);
        return out;
    }

    @Test
    @DisplayName("LTspice ac1 : filtre RC et RLC série")
    void passiveFiltersMatchLtspice() {
        Bench rc = new Bench();
        Node a = lowPass(rc, SERIES_OHM);
        assertMatches(new double[][] {{10, -0.000434, -0.57294}, {100, -0.043215, -5.71059},
                {316.228, -0.413935, -17.54839}, {1000, -3.010345, -44.99972}, {3162.28, -10.414009, -72.44996},
                {10000, -20.043303, -84.28374}, {100000, -40.000520, -89.36977}, {1e+06, -59.999660, -89.36977}},
                rc.analysis(), new Probe.Voltage(a), null);
        Bench rlc = new Bench();
        Node c = resonator(rlc, rlc.input(0.0));
        assertMatches(new double[][] {{10, 0.000003, -0.00360}, {1000, 0.034185, -0.36178},
                {3981.07, 0.558111, -1.53010}, {10000, 4.315051, -5.93523}, {15848.9, 19.988763, -85.21246},
                {25118.9, -3.517674, -173.93622}, {100000, -31.705505, -179.02662},
                {1e+06, -71.924834, -179.54861}}, rlc.analysis(), new Probe.Voltage(c), null);
    }

    @Test
    @DisplayName("RLC : sommet, bande passante et facteur de qualité contre la formule, même sur une grille grossière")
    void resonanceIsNeverMissed() {
        Bench bench = new Bench();
        Node in = bench.input(0.0);
        Node out = bench.node();
        // Bouchon : 100 kΩ puis L et C en parallèle. Q = R·√(C/L) = 1000, bande de 5 Hz autour de 5 033 Hz.
        bench.resistor(in, out, 1.0e5).add(new Inductor(out, Node.GROUND, 1.0e-3, 0.0))
                .add(new Capacitor(out, Node.GROUND, 1.0e-6, 0.0));
        bench.resistor(out, Node.GROUND, 1.0e9);
        Probe probe = new Probe.Voltage(out);
        SmallSignalAnalysis analysis = bench.analysis();
        BodeCurve curve = analysis.sweep(new FrequencyGrid(10.0, 1.0e6, 3), probe, null);
        BodeMeasures measures = analysis.measure(curve, probe, null);
        double omega = 1.0 / Math.sqrt(1.0e-3 * 1.0e-6);
        assertEquals(omega / (2.0 * Math.PI), measures.maxGainHz(), 0.01);
        assertEquals(0.0, measures.maxGainDb(), 0.01);
        double bandwidthHz = 1.0 / (2.0 * Math.PI * 1.0e5 * 1.0e-6);
        assertEquals(bandwidthHz, measures.bandwidthHz().orElseThrow(), 1.0e-3 * bandwidthHz);
        // La phase passe de +90° à −90° sans saut, donc avec des points ajoutés autour du sommet.
        assertEquals(90.0, curve.phaseDeg()[0], 0.1);
        assertEquals(-90.0, curve.phaseDeg()[curve.size() - 1], 0.1);
        for (int i = 1; i < curve.size(); i++) {
            assertTrue(Math.abs(curve.phaseDeg()[i] - curve.phaseDeg()[i - 1]) <= 20.0 + 1.0e-9);
            assertTrue(curve.hertz()[i] > curve.hertz()[i - 1]);
        }
        assertTrue(curve.size() < 80, curve.size() + " points");
    }

    // ---- Montages, contre LTspice ----------------------------------------------------------

    static final BjtModel NPN = new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0);

    /** Émetteur commun sous 12 V : pont 47k/10k, 4,7k, 1k découplée, liaisons de 1 µF. */
    static Node commonEmitter(Bench bench) {
        Node vcc = bench.supply(12.0);
        Node in = bench.input(0.0);
        Node source = bench.node();
        Node base = bench.node();
        Node collector = bench.node();
        Node emitter = bench.node();
        Node out = bench.node();
        bench.resistor(in, source, 600.0).capacitor(source, base, 1.0e-6)
                .resistor(vcc, base, 4.7e4).resistor(base, Node.GROUND, 1.0e4)
                .resistor(vcc, collector, 4.7e3).resistor(emitter, Node.GROUND, 1.0e3)
                .add(new Bjt(base, collector, emitter, NPN)).capacitor(emitter, Node.GROUND, 1.0e-4)
                .capacitor(collector, out, 1.0e-6).resistor(out, Node.GROUND, 1.0e4)
                .add(new Capacitor(base, Node.GROUND, 5.0e-12));
        return out;
    }

    private static final double[][] COMMON_EMITTER = {{1, -35.865321, 20.61758}, {3.98107, -5.834126, 24.22326},
            {15.8489, 20.184789, -36.58567}, {63.0957, 34.121419, -98.98448}, {251.189, 40.443396, -148.54833},
            {1000, 41.396202, -171.58221}, {15848.9, 41.468019, -179.47871}, {251189, 41.468257, -180.16301},
            {3.98107e+06, 41.455472, -183.11210}, {6.30957e+07, 39.053965, -220.77085},
            {2.51189e+08, 30.401482, -253.75897}, {1e+09, 18.732018, -265.81500}};

    @Test
    @DisplayName("LTspice ac2 : étage à émetteur commun, de 1 Hz à 1 GHz")
    void commonEmitterMatchesLtspice() {
        Bench bench = new Bench();
        Node out = commonEmitter(bench);
        assertMatches(COMMON_EMITTER, bench.analysis(), new Probe.Voltage(out), null);
    }

    @Test
    @DisplayName("La phase dépliée suit LTspice de +20° à −266°, sans saut")
    void unwrapsPhase() {
        Bench bench = new Bench();
        Node out = commonEmitter(bench);
        BodeCurve curve = bench.analysis().sweep(new FrequencyGrid(1.0, 1.0e9, 10), new Probe.Voltage(out), null);
        int checked = 0;
        for (double[] point : COMMON_EMITTER) {
            for (int i = 0; i < curve.size(); i++) {
                if (Math.abs(curve.hertz()[i] / point[0] - 1.0) < 1.0e-4) {
                    assertEquals(point[2], curve.phaseDeg()[i], TOLERANCE_DEG, point[0] + " Hz");
                    checked++;
                }
            }
        }
        assertEquals(COMMON_EMITTER.length, checked);
    }

    /** AOP LM358 monté en gain de 11, sous 12 V, chargé par 2 kΩ et 1 nF. */
    private static Node[] amplifier(Bench bench) {
        Node supply = bench.supply(12.0);
        Node plus = bench.input(0.5);
        Node minus = bench.node();
        Node out = bench.node();
        Node comp = bench.node();
        bench.add(new OpAmp(plus, minus, out, supply, Node.GROUND, comp))
                .capacitor(comp, Node.GROUND, OpAmp.COMPENSATION_F)
                .resistor(out, minus, 1.0e5).resistor(minus, Node.GROUND, 1.0e4)
                .resistor(out, Node.GROUND, 2.0e3).capacitor(out, Node.GROUND, 1.0e-9);
        return new Node[] {plus, minus, out};
    }

    @Test
    @DisplayName("LTspice ac3 : AOP en gain de 11, puis son gain en boucle ouverte mesuré sans ouvrir la boucle")
    void opAmpMatchesLtspice() {
        Bench bench = new Bench();
        Node[] nodes = amplifier(bench);
        SmallSignalAnalysis analysis = bench.analysis();
        Probe out = new Probe.Voltage(nodes[2]);
        assertMatches(new double[][] {{1, 20.827160, -0.00053}, {1000, 20.826798, -0.53377},
                {10000, 20.791138, -5.32338}, {100000, 18.195084, -43.47814}, {316228, 11.114609, -74.35973},
                {1e+06, 1.414015, -94.61555}, {1e+07, -25.089091, -151.83461}}, analysis, out, null);
        Probe error = new Probe.Voltage(nodes[0], nodes[1]);
        assertMatches(new double[][] {{1, 102.730463, -6.65444}, {10, 99.058012, -49.39881},
                {100, 81.418450, -85.10199}, {10000, 41.450222, -90.05865}, {1e+06, 1.299178, -100.65069},
                {1e+07, -25.119883, -151.97084}}, analysis, out, error);

        BodeMeasures closed = analysis.measure(analysis.sweep(new FrequencyGrid(1.0, 1.0e7, 20), out, null), out, null);
        // Produit gain-bande de 1,2 MHz pour un gain de 11 : environ 109 kHz.
        assertEquals(1.2e6 / 11.0, closed.cutoffs().getFirst().hertz(), 2.0e3);
        BodeMeasures open = analysis.measure(analysis.sweep(new FrequencyGrid(1.0, 1.0e7, 20), out, error), out, error);
        BodeMeasures.UnityGain unity = open.unityGain().orElseThrow();
        assertEquals(1.1557e6, unity.hertz(), 0.01e6);
        assertEquals(180.0 - 102.4, unity.phaseMarginDeg(), 1.0);
        assertEquals(20.0 * Math.log10(1.4e5), open.maxGainDb(), 0.2);
    }

    @Test
    @DisplayName("LTspice ac4 : triode à cathode commune, effet Miller, de 0,1 Hz à 100 MHz")
    void triodeMatchesLtspice() {
        Bench bench = new Bench();
        Node supply = bench.supply(250.0);
        Node in = bench.input(0.0);
        Node anode = bench.node();
        Node grid = bench.node();
        Node cathode = bench.node();
        bench.resistor(supply, anode, 1.0e5).resistor(in, grid, 6.8e4).resistor(cathode, Node.GROUND, 1.5e3)
                .capacitor(cathode, Node.GROUND, 4.7e-5).add(new Triode(anode, grid, cathode, 1.0))
                .capacitor(grid, cathode, 2.3e-12).capacitor(grid, anode, 2.4e-12)
                .capacitor(anode, cathode, 0.9e-12);
        assertMatches(new double[][] {{0.1, 29.996405, -178.78611}, {1.58489, 31.185119, -165.02632},
                {6.30957, 34.498552, -165.23188}, {25.1189, 35.560859, -175.44190}, {398.107, 35.650002, -181.18137},
                {6309.57, 34.980445, -202.25115}, {25118.9, 30.023455, -238.49339}, {100000, 19.309351, -261.36553},
                {1.58489e+06, -4.590396, -271.48828}, {1e+08, -42.874290, -364.99977}},
                bench.analysis(), new Probe.Voltage(anode), null);
    }

    @Test
    @DisplayName("LTspice ac5 : transformateur 12/24 V chargé, bobine de relais")
    void transformerAndRelayMatchLtspice() {
        Bench transformer = new Bench();
        Node out = transformer.node();
        transformer.add(new Transformer(transformer.input(0.0), Node.GROUND, out, Node.GROUND, 12.0, 24.0))
                .resistor(out, Node.GROUND, 100.0);
        assertMatches(new double[][] {{0.1, -8.635266, 78.05834}, {0.398107, 1.227582, 49.90372},
                {1.58489, 4.678573, 16.61171}, {25.1189, 5.047329, 1.07839}, {1584.89, 5.048868, 0.01707},
                {100000, 5.048868, -0.00091}}, transformer.analysis(), new Probe.Voltage(out), null);
        Bench relay = new Bench();
        Node coil = relay.node();
        relay.resistor(relay.input(0.0), coil, 1.0e3)
                .add(new Relay(coil, Node.GROUND, Node.GROUND, Node.GROUND, Node.GROUND, 12.0));
        assertMatches(new double[][] {{0.1, -6.199692, 0.03122}, {6.30957, -6.182750, 1.96357},
                {25.1189, -5.944397, 7.45098}, {100, -3.884573, 17.38870}, {398.107, -1.232544, 9.67086},
                {6309.57, -0.787836, 0.66831}, {100000, -0.785886, 0.04218}},
                relay.analysis(), new Probe.Voltage(coil), null);
    }

    @Test
    @DisplayName("LTspice ac6 : JFET en source commune, inverseur CMOS polarisé au milieu")
    void fieldEffectStagesMatchLtspice() {
        Bench bench = new Bench();
        Node high = bench.supply(15.0);
        Node vcc = bench.supply(5.0);
        Node in = bench.input(0.0);
        Node drain = bench.node();
        Node source = bench.node();
        Node gate = bench.node();
        Node out = bench.node();
        bench.add(new Jfet(in, drain, source, JfetModel.N_2N5457)).resistor(high, drain, 3.3e3)
                .resistor(source, Node.GROUND, 470.0).capacitor(source, Node.GROUND, 1.0e-5)
                .add(new Capacitor(drain, Node.GROUND, 1.0e-9))
                .capacitor(in, gate, 1.0e-8).resistor(out, gate, 1.0e7)
                .add(new Mosfet(gate, out, vcc, new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02)))
                .add(new Mosfet(gate, out, Node.GROUND, new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02)))
                .add(new Capacitor(out, Node.GROUND, 1.0e-10)).add(new Capacitor(gate, Node.GROUND, 1.0e-11));
        SmallSignalAnalysis analysis = bench.analysis();
        assertMatches(new double[][] {{1, 10.569980, -179.18625}, {15.8489, 11.179301, -168.56836},
                {63.0957, 14.211942, -162.28787}, {251.189, 16.072085, -173.38761}, {1000, 16.263107, -179.37018},
                {63095.7, 12.028848, -232.15857}, {3.98107e+06, -21.924541, -269.29488}},
                analysis, new Probe.Voltage(drain), null);
        assertMatches(new double[][] {{1, -4.156625, -90.49402}, {15.8489, 19.763528, -97.78182},
                {251.189, 36.300247, -155.33728}, {3981.07, 37.130521, -180.64546}, {63095.7, 35.646331, -212.55508},
                {3.98107e+06, 5.001282, -268.58214}}, analysis, new Probe.Voltage(out), null);
    }

    @Test
    @DisplayName("LTspice ac7 : filtre OTA-C à gain unité")
    void otaFilterMatchesLtspice() {
        Bench bench = new Bench();
        Node positive = bench.supply(12.0);
        Node negative = bench.supply(-12.0);
        Node plus = bench.node();
        Node control = bench.node();
        Node out = bench.node();
        bench.resistor(bench.input(0.0), plus, 1.0e3).resistor(Node.GROUND, control, 2.14e5)
                .add(new Ota(plus, out, control, out, positive, negative))
                .add(new Capacitor(out, negative, Ota.OUTPUT_F)).add(new Capacitor(out, Node.GROUND, 2.2e-9));
        assertMatches(new double[][] {{100, -0.000290, -0.08223}, {6309.57, -0.035746, -5.17410},
                {25118.9, -0.530889, -19.82380}, {100000, -4.856976, -55.13142}, {398107, -15.269229, -80.07226},
                {6.30957e+06, -39.138712, -89.36728}, {1e+08, -63.138184, -89.96008}},
                bench.analysis(), new Probe.Voltage(out), null);
    }

    // ---- Mesures ---------------------------------------------------------------------------

    @Test
    @DisplayName("Gain d'une boucle fermée, mesuré par une source en série dans le retour")
    void measuresLoopGainWithoutOpeningIt() {
        Bench bench = new Bench();
        Node supply = bench.supply(12.0);
        Node plus = bench.supply(0.5);
        Node minus = bench.node();
        Node out = bench.node();
        Node comp = bench.node();
        Node returned = bench.node();
        bench.add(new OpAmp(plus, minus, out, supply, Node.GROUND, comp))
                .capacitor(comp, Node.GROUND, OpAmp.COMPENSATION_F).resistor(out, Node.GROUND, 2.0e3);
        bench.sourceIndex = bench.circuit.components().size();
        bench.add(new VoltageSource(returned, out, 0.0)) // l'injection, entre la sortie et le pont de retour
                .resistor(returned, minus, 1.0e5).resistor(minus, Node.GROUND, 1.0e4);
        SmallSignalAnalysis analysis = bench.analysis();
        Probe loopOut = new Probe.Voltage(out);
        Probe loopIn = new Probe.Voltage(returned);
        BodeCurve curve = analysis.sweep(new FrequencyGrid(1.0, 1.0e7, 20), loopOut, loopIn);
        assertEquals(180.0, curve.phaseDeg()[0], 10.0); // comptée après l'entrée inverseuse
        BodeMeasures.UnityGain unity = analysis.measure(curve, loopOut, loopIn, true).unityGain().orElseThrow();
        assertEquals(1.2e6 / 11.0, unity.hertz(), 2.0e3);
        assertEquals(90.0, unity.phaseMarginDeg(), 2.0);
    }

    @Test
    @DisplayName("Passe-haut et réjecteur : sens de chaque coupure, pentes, zéro parfait sans infini")
    void otherShapes() {
        Bench highPass = new Bench();
        Node out = highPass.node();
        highPass.add(new Capacitor(highPass.input(0.0), out, 1.0e-7)).resistor(out, Node.GROUND, 1.0e3);
        Probe probe = new Probe.Voltage(out);
        SmallSignalAnalysis analysis = highPass.analysis();
        BodeMeasures high = analysis.measure(analysis.sweep(new FrequencyGrid(1.0, 1.0e6, 10), probe, null), probe, null);
        assertEquals(1, high.cutoffs().size());
        assertTrue(high.cutoffs().getFirst().rising());
        assertEquals(1.0 / (2.0 * Math.PI * 1.0e-4), high.cutoffs().getFirst().hertz(), 0.1);
        assertEquals(20.0, high.startSlopeDbPerDec(), 1.0e-3);

        Bench notch = new Bench();
        Node across = notch.node();
        Node middle = notch.node();
        notch.resistor(notch.input(0.0), across, 1.0e3).add(new Inductor(across, middle, 1.0e-2, 0.0))
                .add(new Capacitor(middle, Node.GROUND, 1.0e-7));
        Probe notched = new Probe.Voltage(across);
        analysis = notch.analysis();
        BodeCurve curve = analysis.sweep(new FrequencyGrid(10.0, 1.0e6, 10), notched, null);
        BodeMeasures rejected = analysis.measure(curve, notched, null);
        assertEquals(2, rejected.cutoffs().size());
        assertFalse(rejected.cutoffs().get(0).rising());
        assertTrue(rejected.cutoffs().get(1).rising());
        assertTrue(rejected.bandwidthHz().isEmpty());
        for (double db : curve.gainDb()) {
            assertTrue(db >= BodeCurve.FLOOR_DB && db <= 1.0e-9);
        }
        Probe ground = new Probe.Voltage(Node.GROUND);
        BodeCurve silent = analysis.sweep(new FrequencyGrid(10.0, 1.0e3, 10), ground, null);
        assertEquals(BodeCurve.FLOOR_DB, silent.gainDb()[3]);
        assertTrue(Double.isNaN(silent.phaseDeg()[3]));
    }

    @Test
    @DisplayName("Courant dans un ampèremètre, source de courant, référence nulle")
    void currentsAndReferences() {
        Bench bench = new Bench();
        Node node = bench.node();
        Node after = bench.node();
        bench.sourceIndex = 0;
        bench.add(new CurrentSource(Node.GROUND, node, 1.0e-3)).add(new VoltageSource(node, after, 0.0))
                .resistor(after, Node.GROUND, 1.0e3).resistor(node, Node.GROUND, 1.0e3);
        SmallSignalAnalysis analysis = bench.analysis();
        assertEquals(500.0, analysis.transfer(50.0, new Probe.Voltage(node), null).re(), 1.0e-9);
        assertEquals(0.5, analysis.transfer(50.0, new Probe.Current(1), null).re(), 1.0e-12);
        assertEquals(1.0e3, analysis.transfer(50.0, new Probe.Voltage(after), new Probe.Current(1)).re(), 1.0e-9);
        Probe silence = new Probe.Voltage(Node.GROUND);
        assertTrue(Double.isNaN(analysis.transfer(50.0, new Probe.Voltage(node), silence).re()));
        BodeCurve curve = analysis.sweep(new FrequencyGrid(1.0, 10.0, 5), new Probe.Voltage(node), silence);
        assertThrows(IllegalArgumentException.class,
                () -> analysis.measure(curve, new Probe.Voltage(node), silence));
        assertThrows(IllegalArgumentException.class, () -> new SmallSignalAnalysis(OperatingPoint.of(bench.circuit), 2));
        assertThrows(IllegalArgumentException.class, () -> new SmallSignalAnalysis(OperatingPoint.of(bench.circuit), 9));
        assertThrows(IllegalArgumentException.class,
                () -> analysis.transfer(50.0, new Probe.Current(3), null));
    }

    @Test
    @DisplayName("Un balayage s'interrompt, et ses bornes sont vérifiées")
    void isBounded() {
        Bench bench = new Bench();
        Probe out = new Probe.Voltage(lowPass(bench, 0.0));
        int[] solves = {0};
        SmallSignalAnalysis analysis = new SmallSignalAnalysis(OperatingPoint.of(bench.circuit), bench.sourceIndex,
                () -> {
                    if (++solves[0] > 100) {
                        throw new CancellationException();
                    }
                });
        assertThrows(CancellationException.class, () -> analysis.sweep(new FrequencyGrid(1.0, 1.0e6, 50), out, null));
        assertEquals(101, solves[0]);
        assertThrows(IllegalArgumentException.class, () -> new FrequencyGrid(0.0, 1.0e3, 10));
        assertThrows(IllegalArgumentException.class, () -> new FrequencyGrid(1.0e3, 1.0e3, 10));
        assertThrows(IllegalArgumentException.class, () -> new FrequencyGrid(1.0, Double.NaN, 10));
        assertThrows(IllegalArgumentException.class, () -> new FrequencyGrid(1.0, 1.0e3, 201));
        assertEquals(2_401, new FrequencyGrid(FrequencyGrid.MIN_HZ, FrequencyGrid.MAX_HZ, 200).hertz().length);
        assertEquals(List.of(1.0, 10.0, 100.0), java.util.Arrays.stream(new FrequencyGrid(1.0, 100.0, 1).hertz())
                .map(hz -> Math.rint(hz * 1.0e9) / 1.0e9).boxed().toList());
    }
}
