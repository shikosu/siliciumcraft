package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.MnaSolver;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;

/**
 * Tests du solveur de réseau d'énergie. Les valeurs attendues sont analytiques : le
 * calcul à la main figure au-dessus de chaque test (pas de fichier LTspice).
 */
class GridSolverTest {

    /** Tolérance relative en DC : 0,1 % (docs/04 §9). */
    private static final double REL_TOLERANCE_DC = 1.0e-3;

    /** Écart maximal entre calcul réduit et calcul câble par câble : seulement des arrondis. */
    private static final double EXACT_TOLERANCE = 1.0e-7;

    private static void assertRelative(double expected, double actual, String quantity) {
        assertEquals(expected, actual, Math.abs(expected) * REL_TOLERANCE_DC, quantity);
    }

    /** Ajoute une ligne de {@code count} tronçons identiques et renvoie son dernier nœud. */
    private static int addLine(GridNetlist netlist, int from, int count, double ohmsPerBlock) {
        int previous = from;
        for (int i = 0; i < count; i++) {
            int next = netlist.addNode();
            netlist.addLink(previous, next, ohmsPerBlock);
            previous = next;
        }
        return previous;
    }

    /*
     * Exemple de docs/03 : câble de 1 mm², R = 1,68e-8 × 1 / 1e-6 = 0,0168 Ω par bloc,
     * soit 50 × 0,0168 = 0,84 Ω pour 50 blocs.
     * Pour obtenir I = 10 A avec E = 24 V, il faut une résistance totale de 2,4 Ω :
     *     R_int + R_ligne + R_charge = 0,1 + 0,84 + 1,46 = 2,4 Ω
     * Tension à la source : 24 − 0,1 × 10 = 23 V ; à la charge : 1,46 × 10 = 14,6 V.
     * Chute en ligne : ΔU = 23 − 14,6 = 8,4 V ; perte P = ΔU × I = R·I² = 84 W.
     */
    @Test
    @DisplayName("docs/03 : 50 blocs de 1 mm² sous 10 A, ΔU = 8,4 V et 84 W perdus")
    void voltageDropOverFiftyBlocks() {
        final double SECTION_M2 = 1.0e-6;
        final int BLOCKS = 50;
        double blockOhm = new CableSpec(SECTION_M2, 10.0).blockResistanceOhm();

        GridNetlist netlist = new GridNetlist();
        int near = netlist.addNode();
        int far = addLine(netlist, near, BLOCKS, blockOhm);
        int source = netlist.addSource(near, 24.0, 0.1);
        netlist.addLoad(far, 1.46);

        GridSolution solution = GridSolver.solve(netlist);

        double currentA = solution.sourceCurrentA(source);
        double dropV = solution.voltageV(near) - solution.voltageV(far);
        assertRelative(10.0, currentA, "I");
        assertRelative(23.0, solution.voltageV(near), "tension à la source");
        assertRelative(14.6, solution.voltageV(far), "tension à la charge");
        assertRelative(8.4, dropV, "chute de tension");

        double lossW = 0.0;
        for (int link = 0; link < BLOCKS; link++) {
            double linkA = solution.linkCurrentA(link);
            lossW += blockOhm * linkA * linkA;
        }
        assertRelative(84.0, lossW, "pertes Joule sommées câble par câble");
    }

    /*
     * Dynamo E = 12 V, R_int = 1 Ω, sur une lampe 12 V / 10 W : R_eq = 12² / 10 = 14,4 Ω.
     * I = 12 / (1 + 14,4) = 0,77922 A ; V = 14,4 × I = 11,2208 V (et non 12 V).
     */
    @Test
    @DisplayName("Source chargée : la tension aux bornes chute de R_int·I")
    void loadedSourceVoltageDrops() {
        GridNetlist netlist = new GridNetlist();
        int node = netlist.addNode();
        int source = netlist.addSource(node, 12.0, 1.0);
        int load = netlist.addLoad(node, 14.4);

        GridSolution solution = GridSolver.solve(netlist);

        assertRelative(11.2208, solution.voltageV(node), "V");
        assertRelative(0.77922, solution.sourceCurrentA(source), "I source");
        assertRelative(0.77922, solution.loadCurrentA(load), "I charge");
    }

    /*
     * E = 12 V, R_int = 1 Ω, charges de 6 Ω et 12 Ω en parallèle : 6·12 / 18 = 4 Ω.
     * V = 12 × 4 / (4 + 1) = 9,6 V ; I1 = 9,6 / 6 = 1,6 A ; I2 = 9,6 / 12 = 0,8 A ;
     * la source débite 1,6 + 0,8 = 2,4 A (loi des nœuds).
     */
    @Test
    @DisplayName("Deux charges en parallèle : même tension, les courants s'ajoutent")
    void twoLoadsInParallel() {
        GridNetlist netlist = new GridNetlist();
        int node = netlist.addNode();
        int source = netlist.addSource(node, 12.0, 1.0);
        int load1 = netlist.addLoad(node, 6.0);
        int load2 = netlist.addLoad(node, 12.0);

        GridSolution solution = GridSolver.solve(netlist);

        assertRelative(9.6, solution.voltageV(node), "V");
        assertRelative(1.6, solution.loadCurrentA(load1), "I1");
        assertRelative(0.8, solution.loadCurrentA(load2), "I2");
        assertRelative(2.4, solution.sourceCurrentA(source), "I source");
    }

    @Test
    @DisplayName("Réseau sans source : 0 V et 0 A partout, sans exception")
    void networkWithoutSourceIsUnpowered() {
        GridNetlist netlist = new GridNetlist();
        int near = netlist.addNode();
        int far = addLine(netlist, near, 3, 0.0112);
        int load = netlist.addLoad(far, 14.4);

        GridSolution solution = GridSolver.solve(netlist);

        assertEquals(0.0, solution.voltageV(near));
        assertEquals(0.0, solution.voltageV(far));
        assertEquals(0.0, solution.linkCurrentA(0));
        assertEquals(0.0, solution.loadCurrentA(load));
    }

    /*
     * Court-circuit (charge de 1 µΩ) au bout de 10 blocs de 0,0112 Ω :
     * I = 12 / (1 + 0,112 + 0,000001) ≈ 12 / 1,112 = 10,7914 A, limité par R_int.
     * Tension aux bornes de la source : 0,112 × 10,7914 = 1,20863 V.
     */
    @Test
    @DisplayName("Court-circuit : courant fini, limité par la résistance interne")
    void shortCircuitIsLimitedByInternalResistance() {
        GridNetlist netlist = new GridNetlist();
        int near = netlist.addNode();
        int far = addLine(netlist, near, 10, 0.0112);
        int source = netlist.addSource(near, 12.0, 1.0);
        netlist.addLoad(far, 1.0e-6);

        GridSolution solution = GridSolver.solve(netlist);

        assertRelative(10.7914, solution.sourceCurrentA(source), "I de court-circuit");
        assertRelative(1.20863, solution.voltageV(near), "V source");
        assertEquals(0.0, solution.voltageV(far), 1.0e-4, "V au court-circuit");
    }

    /*
     * E1 = 24 V / 0,5 Ω contre E2 = 12 V / 1 Ω, sans charge : une seule maille,
     * I = (24 − 12) / (0,5 + 1) = 8 A ; V = 24 − 0,5 × 8 = 20 V.
     * La source 2 absorbe 8 A : son courant débité vaut −8 A.
     */
    @Test
    @DisplayName("Deux sources inégales en parallèle : la plus faible absorbe du courant")
    void unequalSourcesInParallel() {
        GridNetlist netlist = new GridNetlist();
        int node = netlist.addNode();
        int strong = netlist.addSource(node, 24.0, 0.5);
        int weak = netlist.addSource(node, 12.0, 1.0);

        GridSolution solution = GridSolver.solve(netlist);

        assertRelative(20.0, solution.voltageV(node), "V");
        assertRelative(8.0, solution.sourceCurrentA(strong), "I1");
        assertRelative(-8.0, solution.sourceCurrentA(weak), "I2");
    }

    /*
     * Boucle de câbles entre source et charge : un côté de 1 Ω, l'autre de 3 × 1 = 3 Ω.
     * 1 // 3 = 0,75 Ω. Total : 0,25 + 0,75 + 2 = 3 Ω, donc I = 12 / 3 = 4 A.
     * Diviseur de courant : 4 × 3/4 = 3 A dans la branche de 1 Ω, 1 A dans celle de 3 Ω.
     * Tension à la charge : 2 × 4 = 8 V.
     */
    @Test
    @DisplayName("Boucle de câbles : le courant se partage selon les résistances")
    void parallelPathsShareCurrent() {
        GridNetlist netlist = new GridNetlist();
        int a = netlist.addNode();
        int b = netlist.addNode();
        netlist.addSource(a, 12.0, 0.25);
        netlist.addLoad(b, 2.0);
        int direct = netlist.addLink(b, a, 1.0); // orienté de b vers a : le courant y sera négatif
        int middle = addLine(netlist, a, 2, 1.0); // tronçons 1 et 2
        int last = netlist.addLink(middle, b, 1.0);

        GridSolution solution = GridSolver.solve(netlist);

        assertRelative(8.0, solution.voltageV(b), "V charge");
        assertRelative(-3.0, solution.linkCurrentA(direct), "I branche directe (sens b vers a)");
        assertRelative(1.0, solution.linkCurrentA(last), "I branche longue");
    }

    @Test
    @DisplayName("Bras mort : aucun courant, même tension que son point d'attache")
    void deadEndCarriesNoCurrent() {
        GridNetlist netlist = new GridNetlist();
        int near = netlist.addNode();
        int middle = addLine(netlist, near, 2, 0.5);   // tronçons 0 et 1
        int far = addLine(netlist, middle, 2, 0.5);    // tronçons 2 et 3
        int deadEnd = addLine(netlist, middle, 4, 0.5); // tronçons 4 à 7
        netlist.addSource(near, 12.0, 1.0);
        netlist.addLoad(far, 3.0);

        GridSolution solution = GridSolver.solve(netlist);

        // I = 12 / (1 + 4 × 0,5 + 3) = 2 A ; V(milieu) = 12 − (1 + 1) × 2 = 8 V.
        assertRelative(8.0, solution.voltageV(middle), "V au point d'attache");
        assertEquals(solution.voltageV(middle), solution.voltageV(deadEnd), "V au bout du bras mort");
        for (int link = 4; link <= 7; link++) {
            assertEquals(0.0, solution.linkCurrentA(link), "I du tronçon " + link);
        }
    }

    @Test
    @DisplayName("Ligne droite de 50 câbles : une seule résistance de 50·R, 2 jonctions")
    void straightLineBecomesOneResistor() {
        GridNetlist netlist = new GridNetlist();
        int near = netlist.addNode();
        int far = addLine(netlist, near, 50, 0.0112);
        netlist.addSource(near, 12.0, 1.0);
        netlist.addLoad(far, 14.4);

        SeriesReduction reduction = new SeriesReduction(netlist);

        assertEquals(List.of(near, far), reduction.junctions());
        assertEquals(1, reduction.chains().size());
        assertRelative(0.56, reduction.chains().getFirst().ohms(), "50 × 0,0112 Ω");
    }

    @Test
    @DisplayName("Trop de jonctions : exception explicite plutôt qu'un tick interminable")
    void tooManyJunctionsIsRejected() {
        GridNetlist netlist = new GridNetlist();
        int node = netlist.addNode();
        netlist.addSource(node, 12.0, 1.0);
        for (int i = 0; i < GridSolver.MAX_JUNCTIONS; i++) {
            node = addLine(netlist, node, 1, 0.0112);
            netlist.addLoad(node, 14.4); // une charge par nœud : aucun ne peut être fusionné
        }
        assertThrows(GridTooLargeException.class, () -> GridSolver.solve(netlist));
    }

    // ---------------------------------------------------------------------
    // Équivalence : réseau réduit contre calcul câble par câble
    // ---------------------------------------------------------------------

    /**
     * Référence indépendante : <b>tous</b> les nœuds sont des inconnues et les sources
     * gardent leur forme de Thévenin (nœud interne + source de tension).
     */
    private static double[] solveCableByCable(GridNetlist netlist) {
        Circuit circuit = new Circuit();
        Node[] nodes = new Node[netlist.nodeCount()];
        for (int i = 0; i < nodes.length; i++) {
            nodes[i] = circuit.addNode();
        }
        for (GridNetlist.Link link : netlist.links()) {
            circuit.add(new Resistor(nodes[link.nodeA()], nodes[link.nodeB()], link.ohms()));
        }
        for (GridNetlist.Load load : netlist.loads()) {
            circuit.add(new Resistor(nodes[load.node()], Node.GROUND, load.ohms()));
        }
        for (GridNetlist.Source source : netlist.sources()) {
            Node internal = circuit.addNode();
            circuit.add(new VoltageSource(internal, Node.GROUND, source.emfV()));
            circuit.add(new Resistor(internal, nodes[source.node()], source.internalOhm()));
        }
        Solution solution = MnaSolver.solveDc(circuit);
        double[] voltagesV = new double[nodes.length];
        for (int i = 0; i < nodes.length; i++) {
            voltagesV[i] = solution.voltage(nodes[i]);
        }
        return voltagesV;
    }

    private static void assertSameAsCableByCable(GridNetlist netlist) {
        double[] expectedV = solveCableByCable(netlist);
        GridSolution actual = GridSolver.solve(netlist);
        for (int node = 0; node < netlist.nodeCount(); node++) {
            assertEquals(expectedV[node], actual.voltageV(node), EXACT_TOLERANCE, "V du nœud " + node);
        }
        for (int i = 0; i < netlist.links().size(); i++) {
            GridNetlist.Link link = netlist.links().get(i);
            double expectedA = (expectedV[link.nodeA()] - expectedV[link.nodeB()]) / link.ohms();
            assertEquals(expectedA, actual.linkCurrentA(i), EXACT_TOLERANCE, "I du tronçon " + i);
        }
    }

    @Test
    @DisplayName("Fusion des câbles : même résultat que câble par câble (deux sources, trois charges)")
    void reductionMatchesCableByCable() {
        GridNetlist netlist = new GridNetlist();
        int first = netlist.addNode();
        int fork = addLine(netlist, first, 12, 0.0112);
        int farLoad = addLine(netlist, fork, 20, 0.0112);
        int nearLoad = addLine(netlist, fork, 3, 0.0112);
        addLine(netlist, farLoad, 5, 0.0112); // bras mort derrière une charge
        netlist.addSource(first, 12.0, 1.0);
        netlist.addSource(nearLoad, 11.0, 0.5);
        netlist.addLoad(fork, 14.4);
        netlist.addLoad(farLoad, 1.2);
        netlist.addLoad(nearLoad, 14.4);

        assertSameAsCableByCable(netlist);
    }

    @Test
    @DisplayName("Fusion des câbles : 200 réseaux aléatoires (boucles et bras morts compris)")
    void reductionMatchesCableByCableOnRandomNetworks() {
        Random random = new Random(20261222L); // graine fixe : le test est reproductible
        for (int trial = 0; trial < 200; trial++) {
            GridNetlist netlist = new GridNetlist();
            int nodeCount = 5 + random.nextInt(35);
            netlist.addNode();
            for (int node = 1; node < nodeCount; node++) {
                // Relié à un nœud déjà créé : le réseau est toujours connexe.
                netlist.addNode();
                netlist.addLink(node, random.nextInt(node), 0.01 + random.nextDouble());
            }
            for (int extra = random.nextInt(5); extra > 0; extra--) { // boucles
                int a = random.nextInt(nodeCount);
                int b = random.nextInt(nodeCount);
                if (a != b) {
                    netlist.addLink(a, b, 0.01 + random.nextDouble());
                }
            }
            for (int i = 1 + random.nextInt(3); i > 0; i--) {
                netlist.addSource(random.nextInt(nodeCount), 6.0 + 42.0 * random.nextDouble(),
                        0.1 + random.nextDouble());
            }
            for (int i = random.nextInt(4); i > 0; i--) {
                netlist.addLoad(random.nextInt(nodeCount), 1.0 + 20.0 * random.nextDouble());
            }
            assertSameAsCableByCable(netlist);
        }
    }
}
