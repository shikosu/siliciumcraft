package eu.teovidal.siliciumcraft.sim.analog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests du solveur DC linéaire (plan de validation DC-1 et DC-2 de
 * {@code docs/04-SIMULATION-ANALOGIQUE.md} §9).
 *
 * <p>Les valeurs attendues sont ici <b>analytiques</b> (calculées à la main),
 * donc il n'y a pas de fichier LTspice dans {@code src/test/resources/ltspice/}
 * pour ces tests.
 */
class MnaSolverDcTest {

    /** Tolérance relative en DC : 0,1 % (docs/04 §9). */
    private static final double REL_TOLERANCE_DC = 1.0e-3;

    /** Vérifie {@code actual} à {@link #REL_TOLERANCE_DC} près, relativement à {@code expected}. */
    private static void assertRelative(double expected, double actual, String quantity) {
        assertEquals(expected, actual, Math.abs(expected) * REL_TOLERANCE_DC, quantity);
    }

    // ---------------------------------------------------------------------
    // Test 1 : diviseur de tension (docs/04 §3)
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("DC-1 : diviseur de tension 5 V, 1 kΩ / 2 kΩ")
    void voltageDivider() {
        final double SOURCE_V = 5.0;
        final double R1_OHM = 1_000.0;
        final double R2_OHM = 2_000.0;

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        VoltageSource source = circuit.add(new VoltageSource(n1, Node.GROUND, SOURCE_V));
        circuit.add(new Resistor(n1, n2, R1_OHM));
        circuit.add(new Resistor(n2, Node.GROUND, R2_OHM));

        Solution solution = MnaSolver.solveDc(circuit);

        // V1 = 5 V ; V2 = 5 × 2k / 3k = 3,3333 V ; i_V = -5 V / 3 kΩ = -1,667 mA
        assertRelative(SOURCE_V, solution.voltage(n1), "V1");
        assertRelative(SOURCE_V * R2_OHM / (R1_OHM + R2_OHM), solution.voltage(n2), "V2");
        assertRelative(-SOURCE_V / (R1_OHM + R2_OHM), solution.current(source), "i_V");
        assertEquals(0.0, solution.voltage(Node.GROUND), "la masse vaut 0 V");
    }

    // ---------------------------------------------------------------------
    // Test 2 : pont de Wheatstone déséquilibré
    // ---------------------------------------------------------------------

    /*
     * Pont : source 10 V entre A et la masse, R1 = 1 kΩ (A-B), R2 = 2 kΩ (B-masse),
     * R3 = 3 kΩ (A-C), R4 = 4 kΩ (C-masse), R5 = 5 kΩ (pont B-C).
     * Déséquilibré car R1/R2 = 0,5 ≠ R3/R4 = 0,75.
     *
     * Calcul à la main (unités : V, kΩ, mA ; les conductances sont en mS).
     *
     * Loi des nœuds en B :  (10 - VB)/1 = VB/2 + (VB - VC)/5
     *     => 1,7·VB - 0,2·VC = 10                                   (1)
     * Loi des nœuds en C :  (10 - VC)/3 + (VB - VC)/5 = VC/4
     *     => -0,2·VB + (47/60)·VC = 10/3                            (2)
     *        car 1/3 + 1/4 + 1/5 = 20/60 + 15/60 + 12/60 = 47/60
     *
     * Déterminant : 1,7 × 47/60 - 0,2² = 799/600 - 24/600 = 775/600 = 31/24
     * Règle de Cramer :
     *     VB = (10 × 47/60 + 0,2 × 10/3) / (31/24) = (51/6) × (24/31) = 204/31 ≈ 6,5806 V
     *     VC = (1,7 × 10/3 + 0,2 × 10)   / (31/24) = (23/3) × (24/31) = 184/31 ≈ 5,9355 V
     *     VB - VC = 20/31 ≈ 0,6452 V
     *
     * Courant fourni par la source : (10 - VB)/1k + (10 - VC)/3k
     *     = 106/31 mA + 42/31 mA = 148/31 mA ≈ 4,774 mA
     *     => i_V = -148/31 mA (compté entrant par la borne +, donc négatif).
     */
    @Test
    @DisplayName("DC-2 : pont de Wheatstone déséquilibré (calcul à la main en commentaire)")
    void wheatstoneBridgeUnbalanced() {
        final double SOURCE_V = 10.0;
        final double R1_OHM = 1_000.0;
        final double R2_OHM = 2_000.0;
        final double R3_OHM = 3_000.0;
        final double R4_OHM = 4_000.0;
        final double R5_OHM = 5_000.0;

        Circuit circuit = new Circuit();
        Node a = circuit.addNode();
        Node b = circuit.addNode();
        Node c = circuit.addNode();
        VoltageSource source = circuit.add(new VoltageSource(a, Node.GROUND, SOURCE_V));
        circuit.add(new Resistor(a, b, R1_OHM));
        circuit.add(new Resistor(b, Node.GROUND, R2_OHM));
        circuit.add(new Resistor(a, c, R3_OHM));
        circuit.add(new Resistor(c, Node.GROUND, R4_OHM));
        circuit.add(new Resistor(b, c, R5_OHM));

        Solution solution = MnaSolver.solveDc(circuit);

        assertRelative(204.0 / 31.0, solution.voltage(b), "VB");
        assertRelative(184.0 / 31.0, solution.voltage(c), "VC");
        assertRelative(20.0 / 31.0, solution.voltage(b) - solution.voltage(c), "VB - VC");
        assertRelative(-148.0 / 31.0e3, solution.current(source), "i_V");
    }

    // ---------------------------------------------------------------------
    // Test 3 : nœud flottant => exception explicite, jamais de NaN
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Nœud flottant (rien n'y est connecté) : SingularMatrixException")
    void isolatedNodeIsSingular() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        circuit.addNode(); // nœud créé mais relié à rien : sa ligne dans G est nulle
        circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));
        circuit.add(new Resistor(n1, Node.GROUND, 1_000.0));

        SingularMatrixException error =
                assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));
        assertTrue(error.getMessage().contains("singulière"), error.getMessage());
    }

    // ---------------------------------------------------------------------
    // Tests ajoutés (voir le compte rendu)
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Sous-réseau flottant (triangle de résistances sans masse) : SingularMatrixException")
    void floatingSubnetworkIsSingular() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));
        circuit.add(new Resistor(n1, Node.GROUND, 1_000.0));

        // Triangle relié au reste par aucun fil : le pivot résiduel n'y est pas
        // exactement 0 à cause des arrondis, d'où le seuil relatif du solveur.
        Node x = circuit.addNode();
        Node y = circuit.addNode();
        Node z = circuit.addNode();
        circuit.add(new Resistor(x, y, 1_000.0));
        circuit.add(new Resistor(y, z, 2_000.0));
        circuit.add(new Resistor(z, x, 3_000.0));

        assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));
    }

    @Test
    @DisplayName("Résistances de 1 TΩ à côté d'une source : très grandes, mais pas un circuit ouvert")
    void hugeResistancesAreNotAnOpenCircuit() {
        final double HUGE_OHM = 1.0e12;

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));
        circuit.add(new Resistor(n1, n2, HUGE_OHM));
        circuit.add(new Resistor(n2, Node.GROUND, HUGE_OHM));

        assertRelative(2.5, MnaSolver.solveDc(circuit).voltage(n2), "V2 = 5 V / 2");
    }

    @Test
    @DisplayName("Source de courant : le courant circule de « from » vers « to » dans la source")
    void currentSourceConvention() {
        final double SOURCE_A = 1.0e-3;
        final double LOAD_OHM = 2_200.0;

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        // Le courant sort de la masse, traverse la source, et entre dans n1 :
        // il traverse ensuite la charge de n1 vers la masse => V(n1) = +I × R.
        circuit.add(new CurrentSource(Node.GROUND, n1, SOURCE_A));
        circuit.add(new Resistor(n1, Node.GROUND, LOAD_OHM));

        Solution solution = MnaSolver.solveDc(circuit);

        assertRelative(SOURCE_A * LOAD_OHM, solution.voltage(n1), "V(n1) = 2,2 V");
    }

    @Test
    @DisplayName("Source de courant entre deux nœuds non nuls : « from » perd, « to » gagne")
    void currentSourceBetweenTwoNodes() {
        final double SOURCE_A = 1.0e-3;
        final double R1_OHM = 2_200.0;
        final double R2_OHM = 1_000.0;

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        // Le courant est prélevé sur n1 et injecté dans n2 (les deux côtés du tampon sont écrits).
        circuit.add(new CurrentSource(n1, n2, SOURCE_A));
        circuit.add(new Resistor(n1, Node.GROUND, R1_OHM));
        circuit.add(new Resistor(n2, Node.GROUND, R2_OHM));

        Solution solution = MnaSolver.solveDc(circuit);

        // n1 fournit I à la source : V1 = -I × R1 = -2,2 V. n2 reçoit I : V2 = +I × R2 = +1 V.
        assertRelative(-SOURCE_A * R1_OHM, solution.voltage(n1), "V(n1) = -2,2 V");
        assertRelative(SOURCE_A * R2_OHM, solution.voltage(n2), "V(n2) = +1 V");
    }

    @Test
    @DisplayName("Source seule sans charge : diagonale nulle, le pivot partiel est indispensable")
    void zeroDiagonalRequiresPartialPivoting() {
        // Inconnues x = [V1, i_V] ; G = [[0, 1], [1, 0]] ; b = [0, 5].
        // Le premier pivot G[0][0] vaut 0 : sans échange de lignes, la LU diviserait par 0.
        // Après échange : V1 = 5 V et i_V = 0 A (aucune charge, donc aucun courant).
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        VoltageSource source = circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));

        Solution solution = MnaSolver.solveDc(circuit);

        assertRelative(5.0, solution.voltage(n1), "V1");
        assertEquals(0.0, solution.current(source), 1.0e-12, "i_V = 0 A (pas de charge)");
    }

    @Test
    @DisplayName("Sources en série (borne - non reliée à la masse) : 5 V + 3 V = 8 V")
    void seriesVoltageSourcesWithFloatingMinusTerminal() {
        final double SOURCE_A_V = 5.0;
        final double SOURCE_B_V = 3.0;
        final double LOAD_OHM = 1_000.0;

        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        VoltageSource sourceA = circuit.add(new VoltageSource(n1, Node.GROUND, SOURCE_A_V));
        // Source B empilée sur A : sa borne - est en n1, qui n'est pas la masse.
        VoltageSource sourceB = circuit.add(new VoltageSource(n2, n1, SOURCE_B_V));
        circuit.add(new Resistor(n2, Node.GROUND, LOAD_OHM));

        Solution solution = MnaSolver.solveDc(circuit);

        // V2 = 5 + 3 = 8 V ; la charge tire 8 mA, qui traversent les deux sources.
        final double LOAD_A = (SOURCE_A_V + SOURCE_B_V) / LOAD_OHM;
        assertRelative(SOURCE_A_V + SOURCE_B_V, solution.voltage(n2), "V2");
        assertRelative(-LOAD_A, solution.current(sourceA), "i_A");
        assertRelative(-LOAD_A, solution.current(sourceB), "i_B");
    }

    @Test
    @DisplayName("Deux sources de tension : chaque courant est attribué à la bonne source")
    void twoVoltageSourcesKeepTheirOwnCurrent() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        VoltageSource sourceA = circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));
        VoltageSource sourceB = circuit.add(new VoltageSource(n2, Node.GROUND, 3.0));
        circuit.add(new Resistor(n1, Node.GROUND, 1_000.0)); // 5 V / 1 kΩ = 5 mA
        circuit.add(new Resistor(n2, Node.GROUND, 3_000.0)); // 3 V / 3 kΩ = 1 mA

        Solution solution = MnaSolver.solveDc(circuit);

        assertRelative(-5.0e-3, solution.current(sourceA), "i_A");
        assertRelative(-1.0e-3, solution.current(sourceB), "i_B");
    }

    // ---------------------------------------------------------------------
    // Câblage impossible ou valeurs extrêmes (décision D28)
    // ---------------------------------------------------------------------

    /** 1 Ω et 1 MΩ dans un réseau sans masse : les arrondis cachaient la singularité. */
    @Test
    @DisplayName("Réseau flottant à valeurs très différentes : nœuds désignés par l'exception")
    void floatingNetworkIsFoundFromWiring() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        Node n3 = circuit.addNode();
        circuit.add(new Resistor(n1, n2, 1.0));
        circuit.add(new Resistor(n2, n3, 1.0e6));
        circuit.add(new CurrentSource(Node.GROUND, n1, 1.0e-3));

        SingularMatrixException failure =
                assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));

        assertEquals(SingularMatrixException.Kind.FLOATING_NODES, failure.kind());
        assertEquals(List.of(n1, n2, n3), failure.nodes());
    }

    /** 1 nA dans 1 mΩ + 1 GΩ : 12 décades d'écart, mais un circuit parfaitement valide (1 V). */
    @Test
    @DisplayName("Milliohm et gigaohm en série : circuit valide, 1 V")
    void milliohmAndGigaohmAreSolved() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        Node n2 = circuit.addNode();
        circuit.add(new CurrentSource(Node.GROUND, n1, 1.0e-9));
        circuit.add(new Resistor(n1, n2, 1.0e-3));
        circuit.add(new Resistor(n2, Node.GROUND, 1.0e9));

        assertEquals(1.0, MnaSolver.solveDc(circuit).voltage(n1), 1.0e-3);
    }

    @Test
    @DisplayName("Deux sources de tension en parallèle : boucle de sources")
    void parallelSourcesAreReportedAsLoop() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));
        circuit.add(new VoltageSource(n1, Node.GROUND, 5.0));

        SingularMatrixException failure =
                assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));

        assertEquals(SingularMatrixException.Kind.VOLTAGE_SOURCE_LOOP, failure.kind());
    }

    @Test
    @DisplayName("Résultat infini : exception, jamais de valeur non finie")
    void infiniteResultIsRejected() {
        Circuit circuit = new Circuit();
        Node n1 = circuit.addNode();
        circuit.add(new CurrentSource(Node.GROUND, n1, 1.0e300));
        circuit.add(new Resistor(n1, Node.GROUND, 1.0e10));

        assertThrows(SingularMatrixException.class, () -> MnaSolver.solveDc(circuit));
    }
}
