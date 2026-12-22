package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests du MOSFET niveau 1 : plan de validation NL-2 et TR-2 de
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §9, comparés à LTspice 26.1.1.
 *
 * <p>Le NMOS est deux fois plus fort que le PMOS : le seuil de basculement n'est pas à
 * VCC/2, ce qui révélerait une inversion des deux transistors.
 */
class MosfetTest {

    private static final double VCC_V = 5.0;
    private static final MosfetModel NMOS =
            new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
    private static final MosfetModel PMOS =
            new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);

    /** Tolérance du plan de validation NL-2 : 1 %. */
    private static final double REL_TOLERANCE_DC = 1.0e-2;
    /** Près de 0 V, une tolérance relative n'a plus de sens : on accepte 10 µV. */
    private static final double ABS_TOLERANCE_V = 10.0e-6;
    /** Tolérance du plan de validation TR-2 : 5 %. */
    private static final double REL_TOLERANCE_TPD = 5.0e-2;

    /** Nœuds d'un circuit CMOS alimenté. */
    private static Node addSupply(Circuit circuit) {
        Node vcc = circuit.addNode();
        circuit.add(new VoltageSource(vcc, Node.GROUND, VCC_V));
        return vcc;
    }

    private static Node addInverter(Circuit circuit, Node vcc, Node in) {
        Node out = circuit.addNode();
        circuit.add(new Mosfet(in, out, vcc, PMOS));
        circuit.add(new Mosfet(in, out, Node.GROUND, NMOS));
        return out;
    }

    private static double inverterOutput(double inputV) {
        Circuit circuit = new Circuit();
        Node vcc = addSupply(circuit);
        Node in = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND, inputV));
        Node out = addInverter(circuit, vcc, in);
        return MnaSolver.solveDc(circuit).voltage(out);
    }

    // Référence : src/test/resources/ltspice/nl2-cmos-inverter.asc (.dc V2 0 5 0.25).
    private static final double[][] LTSPICE_TRANSFER_V = {
            {0.00, 5.0}, {1.00, 5.0}, {1.25, 4.975011}, {1.50, 4.888667}, {1.75, 4.711173},
            {2.00, 4.361268}, {2.25, 1.969697}, {2.50, 0.4824622}, {2.75, 0.2628095},
            {3.00, 0.1417821}, {3.25, 0.06964527}, {3.50, 0.02762362}, {3.75, 0.006255623},
            {4.00, 0.0}, {5.00, 0.0}};

    @Test
    @DisplayName("NL-2 : inverseur CMOS 5 V, caractéristique de transfert vs LTspice (à 1 %)")
    void inverterTransferMatchesLtspice() {
        for (double[] point : LTSPICE_TRANSFER_V) {
            double tolerance = Math.max(point[1] * REL_TOLERANCE_DC, ABS_TOLERANCE_V);
            assertEquals(point[1], inverterOutput(point[0]), tolerance, "V_out à V_in = " + point[0]);
        }
    }

    /*
     * Au seuil V_M, V_in = V_out et les deux transistors sont saturés avec le même V_DS à
     * peu près : K_n/2·(V_M - 1)² = K_p/2·(5 - V_M - 1)², au terme λ près.
     *     √2·(V_M - 1) = 4 - V_M   =>   V_M = (4 + √2) / (1 + √2) = 2,2426 V
     */
    @Test
    @DisplayName("NL-2 : seuil de l'inverseur calculé à la main (2,243 V, à 1 %)")
    void inverterThresholdMatchesHandCalculation() {
        double low = 0.0;
        double high = VCC_V;
        for (int i = 0; i < 40; i++) { // dichotomie : V_out − V_in est décroissante
            double middle = (low + high) / 2.0;
            if (inverterOutput(middle) > middle) {
                low = middle;
            } else {
                high = middle;
            }
        }
        double expectedV = (4.0 + Math.sqrt(2.0)) / (1.0 + Math.sqrt(2.0));
        assertEquals(expectedV, low, expectedV * REL_TOLERANCE_DC, "V_M");
    }

    /*
     * Référence : src/test/resources/ltspice/tr2-cmos-inverter-tpd.asc
     *     t_pHL = 15,2256 ns      t_pLH = 30,2178 ns
     */
    @Test
    @DisplayName("TR-2 : t_pd de l'inverseur chargé par 100 pF vs LTspice (à 5 %)")
    void inverterPropagationDelayMatchesLtspice() {
        final double DT_S = 0.1e-9;
        final double HALF_V = VCC_V / 2.0;

        Circuit circuit = new Circuit();
        Node vcc = addSupply(circuit);
        Node in = circuit.addNode();
        circuit.add(new VoltageSource(in, Node.GROUND,
                new Waveform.Pulse(0.0, VCC_V, 100e-9, 1e-9, 1e-9, 200e-9, 400e-9)));
        Node out = addInverter(circuit, vcc, in);
        // Condition initiale : entrée à 0 V, donc sortie déjà à 5 V.
        circuit.add(new Capacitor(out, Node.GROUND, 100e-12, VCC_V));
        TransientSolver solver = new TransientSolver(circuit, DT_S);

        double fallS = Double.NaN;
        double riseS = Double.NaN;
        double previousV = VCC_V;
        while (solver.timeS() < 400e-9) {
            double outV = solver.step().voltage(out);
            if (previousV > HALF_V && outV <= HALF_V) {
                fallS = solver.timeS();
            } else if (previousV < HALF_V && outV >= HALF_V) {
                riseS = solver.timeS();
            }
            previousV = outV;
        }

        // L'entrée passe à 50 % au milieu de ses fronts : 100,5 ns puis 301,5 ns.
        assertEquals(15.2256e-9, fallS - 100.5e-9, 15.2256e-9 * REL_TOLERANCE_TPD, "t_pHL");
        assertEquals(30.2178e-9, riseS - 301.5e-9, 30.2178e-9 * REL_TOLERANCE_TPD, "t_pLH");
    }

    @Test
    @DisplayName("NAND CMOS à 2 entrées : table de vérité, y compris avec deux NMOS en série bloqués")
    void cmosNandTruthTable() {
        for (int inputs = 0; inputs < 4; inputs++) {
            boolean a = (inputs & 1) != 0;
            boolean b = (inputs & 2) != 0;
            Circuit circuit = new Circuit();
            Node vcc = addSupply(circuit);
            Node nodeA = circuit.addNode();
            Node nodeB = circuit.addNode();
            Node out = circuit.addNode();
            Node middle = circuit.addNode();
            circuit.add(new VoltageSource(nodeA, Node.GROUND, a ? VCC_V : 0.0));
            circuit.add(new VoltageSource(nodeB, Node.GROUND, b ? VCC_V : 0.0));
            circuit.add(new Mosfet(nodeA, out, vcc, PMOS));
            circuit.add(new Mosfet(nodeB, out, vcc, PMOS));
            circuit.add(new Mosfet(nodeA, out, middle, NMOS));
            circuit.add(new Mosfet(nodeB, middle, Node.GROUND, NMOS));

            double outV = MnaSolver.solveDc(circuit).voltage(out);

            assertEquals(a && b ? 0.0 : VCC_V, outV, 1.0e-3, "A=" + a + " B=" + b);
        }
    }

    @Test
    @DisplayName("Chaîne de 10 inverseurs : la sortie revient au niveau de l'entrée")
    void inverterChainConverges() {
        for (double inputV : new double[] {0.0, VCC_V}) {
            Circuit circuit = new Circuit();
            Node vcc = addSupply(circuit);
            Node node = circuit.addNode();
            circuit.add(new VoltageSource(node, Node.GROUND, inputV));
            for (int i = 0; i < 10; i++) {
                node = addInverter(circuit, vcc, node);
            }
            assertEquals(inputV, MnaSolver.solveDc(circuit).voltage(node), 1.0e-3, "V_in = " + inputV);
        }
    }

    /*
     * Deux pièges à la fois :
     *   - au premier pas, tous les condensateurs sont vides et tous les étages basculent. Leurs
     *     gains se multiplient, ce qui a déjà fait croire à tort à une matrice singulière (D26) ;
     *   - le pas (10 ns) dépasse largement le retard d'un étage (~2 ns). Quand le front
     *     arrive, à 1 µs, Newton ne converge pas d'un seul coup : le pas doit être réduit.
     */
    @Test
    @DisplayName("Chaîne de 48 inverseurs, pas de 10 ns : ni fausse singularité, ni divergence")
    void longInverterChainWithCoarseTimeStep() {
        Circuit circuit = new Circuit();
        Node vcc = addSupply(circuit);
        Node node = circuit.addNode();
        circuit.add(new VoltageSource(node, Node.GROUND,
                new Waveform.Pulse(0.0, VCC_V, 1e-6, 10e-9, 10e-9, 5e-6, 10e-6)));
        for (int i = 0; i < 48; i++) {
            node = addInverter(circuit, vcc, node);
            circuit.add(new Capacitor(node, Node.GROUND, 10e-12));
        }
        TransientSolver solver = new TransientSolver(circuit, 10e-9);

        // 48 inversions : la sortie finit au même niveau que l'entrée.
        assertEquals(0.0, runUntil(solver, 0.9e-6).voltage(node), 1.0e-3, "avant le front");
        assertEquals(VCC_V, runUntil(solver, 2.0e-6).voltage(node), 1.0e-3, "après le front");
    }

    private static Solution runUntil(TransientSolver solver, double endS) {
        Solution solution = solver.step();
        while (solver.timeS() < endS) {
            solution = solver.step();
        }
        return solution;
    }

    @Test
    @DisplayName("Symétrie : échanger drain et source ne change que le signe du courant")
    void drainAndSourceAreInterchangeable() {
        assertEquals(drainCurrent(3.0, false), -drainCurrent(3.0, true), 1.0e-12, "I_D");
        // V_GS = 5 V, V_DS = 3 V, régime linéaire :
        // 2e-3 × (4 × 3 − 3²/2) × (1 + 0,02 × 3) = 15,9 mA, plus 3 nA de fuite.
        assertEquals(15.9e-3, drainCurrent(3.0, false), 15.9e-3 * 1.0e-6, "I_D calculé à la main");
    }

    /** Courant qui entre par le nœud « haut » (à {@code highV}), grille à 5 V de la masse. */
    private static double drainCurrent(double highV, boolean swapped) {
        Circuit circuit = new Circuit();
        Node gate = circuit.addNode();
        Node top = circuit.addNode();
        circuit.add(new VoltageSource(gate, Node.GROUND, VCC_V));
        // Sources branchées tête-bêche pour mesurer le courant dans les deux sens.
        VoltageSource supply = circuit.add(swapped
                ? new VoltageSource(Node.GROUND, top, -highV)
                : new VoltageSource(top, Node.GROUND, highV));
        circuit.add(swapped
                ? new Mosfet(gate, Node.GROUND, top, NMOS)
                : new Mosfet(gate, top, Node.GROUND, NMOS));
        return -MnaSolver.solveDc(circuit).current(supply);
    }

    @Test
    @DisplayName("Grille non connectée : SingularMatrixException (nœud flottant)")
    void floatingGateIsReported() {
        Circuit circuit = new Circuit();
        Node vcc = addSupply(circuit);
        Node gate = circuit.addNode();
        addInverter(circuit, vcc, gate);

        assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));
    }

    @Test
    @DisplayName("Paramètres invalides : IllegalArgumentException")
    void invalidParametersAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new MosfetModel(MosfetModel.Channel.P, -1.0, 1.0e-3, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new MosfetModel(MosfetModel.Channel.N, 1.0, 0.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new MosfetModel(MosfetModel.Channel.N, 1.0, 1.0e-3, -0.1));
        assertTrue(new MosfetModel(MosfetModel.Channel.N, 1.0, 1.0e-3, 0.0)
                .tangentAt(0.5, 5.0).drainCurrentA() == 0.0, "bloqué sous le seuil");
    }

    /*
     * Deux NMOS sous 12 V : M1 (G = VCC, D = out, S = mid) et M2 (G = out, D = masse, S = mid),
     * avec 10 kΩ de VCC vers mid et 100 kΩ de VCC vers out. Newton seul oscille sans fin.
     * Référence indépendante : le même circuit en transitoire, 1 nF par nœud, une fois stabilisé.
     */
    @Test
    @DisplayName("Circuit qui fait osciller Newton : le DC rejoint l'état final du transitoire")
    void cyclingCircuitMatchesSettledTransient() {
        MosfetModel model = new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
        Circuit circuit = new Circuit();
        Node vcc = circuit.addNode();
        Node mid = circuit.addNode();
        Node out = circuit.addNode();
        circuit.add(new VoltageSource(vcc, Node.GROUND, 12.0));
        circuit.add(new Resistor(vcc, mid, 10_000.0));
        circuit.add(new Resistor(vcc, out, 100_000.0));
        circuit.add(new Mosfet(vcc, out, mid, model));
        circuit.add(new Mosfet(out, Node.GROUND, mid, model));

        Solution dc = MnaSolver.solveDc(circuit);

        circuit.add(new Capacitor(mid, Node.GROUND, 1.0e-9));
        circuit.add(new Capacitor(out, Node.GROUND, 1.0e-9));
        TransientSolver transientSolver = new TransientSolver(circuit, 1.0e-6);
        Solution settled = null;
        for (int i = 0; i < 5_000; i++) { // 5 ms = 50 × (100 kΩ × 1 nF)
            settled = transientSolver.step();
        }
        assertEquals(settled.voltage(mid), dc.voltage(mid), 1.0e-4);
        assertEquals(settled.voltage(out), dc.voltage(out), 1.0e-4);
    }
}
