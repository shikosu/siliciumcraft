package eu.teovidal.siliciumcraft.sim.grid;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.MnaSolver;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;

/**
 * Solveur du réseau d'énergie : un circuit résistif en régime continu, résolu par
 * {@link MnaSolver#solveDc}. Il ne connaît ni Minecraft ni les blocs.
 *
 * <p>Étapes :
 * <ol>
 *   <li>{@link SeriesReduction} fusionne les câbles en série et retire les bras morts ;</li>
 *   <li>chaque ligne restante et chaque charge devient une {@link Resistor} ;</li>
 *   <li>chaque source devient son <b>équivalent de Norton</b> (voir {@link #stampSource}) ;</li>
 *   <li>on résout, puis on redistribue tensions et courants sur tous les câbles.</li>
 * </ol>
 */
public final class GridSolver {

    /**
     * Plafond du nombre de jonctions, sans unité. La LU dense coûte ~n³/3 opérations :
     * à 256 jonctions cela fait ~5,6 millions, soit environ 2 ms (mesuré) sur les 50 ms
     * d'un tick.
     */
    public static final int MAX_JUNCTIONS = 256;

    private GridSolver() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Calcule tensions et courants d'un réseau. Un réseau sans source est « hors tension » :
     * 0 V et 0 A partout, sans calcul.
     *
     * @param netlist réseau connexe (toute partie non reliée à une source ou une charge
     *                serait flottante)
     * @return la solution, pour tous les nœuds et tronçons
     * @throws GridTooLargeException au-delà de {@link #MAX_JUNCTIONS} jonctions
     * @throws eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException si une partie du
     *                               réseau est flottante
     */
    public static GridSolution solve(GridNetlist netlist) {
        if (netlist.sources().isEmpty()) {
            return GridSolution.unpowered(netlist);
        }
        SeriesReduction reduction = new SeriesReduction(netlist);
        List<Integer> junctions = reduction.junctions();
        if (junctions.size() > MAX_JUNCTIONS) {
            throw new GridTooLargeException(junctions.size(), MAX_JUNCTIONS);
        }

        // Une inconnue par jonction ; nodeOf[i] reste null pour les nœuds fusionnés.
        Circuit circuit = new Circuit();
        Node[] nodeOf = new Node[netlist.nodeCount()];
        for (int junction : junctions) {
            nodeOf[junction] = circuit.addNode();
        }
        for (SeriesReduction.Chain chain : reduction.chains()) {
            if (!chain.isLoop()) {
                circuit.add(new Resistor(nodeOf[chain.start()], nodeOf[chain.end()], chain.ohms()));
            }
        }
        for (GridNetlist.Load load : netlist.loads()) {
            circuit.add(new Resistor(nodeOf[load.node()], Node.GROUND, load.ohms()));
        }
        for (GridNetlist.Source source : netlist.sources()) {
            stampSource(circuit, nodeOf[source.node()], source);
        }

        Solution solution = MnaSolver.solveDc(circuit);

        double[] voltagesV = new double[netlist.nodeCount()];
        for (int junction : junctions) {
            voltagesV[junction] = solution.voltage(nodeOf[junction]);
        }
        double[] linkCurrentsA = new double[netlist.links().size()];
        reduction.expand(voltagesV, linkCurrentsA);
        return new GridSolution(voltagesV, linkCurrentsA,
                sourceCurrents(netlist, voltagesV), loadCurrents(netlist, voltagesV));
    }

    /**
     * Source de Thévenin (E en série avec R_int) remplacée par son équivalent de Norton :
     * une source de courant I_N = E / R_int en parallèle avec R_int. Vu du nœud, c'est
     * exactement la même source, mais sans nœud interne ni inconnue de courant : la
     * matrice a deux lignes de moins par source.
     */
    private static void stampSource(Circuit circuit, Node node, GridNetlist.Source source) {
        circuit.add(new CurrentSource(Node.GROUND, node, source.emfV() / source.internalOhm()));
        circuit.add(new Resistor(node, Node.GROUND, source.internalOhm()));
    }

    /** Courant débité par chaque source : I = (E − V) / R_int. */
    private static double[] sourceCurrents(GridNetlist netlist, double[] voltagesV) {
        return netlist.sources().stream()
                .mapToDouble(s -> (s.emfV() - voltagesV[s.node()]) / s.internalOhm())
                .toArray();
    }

    /** Courant absorbé par chaque charge : I = V / R_eq. */
    private static double[] loadCurrents(GridNetlist netlist, double[] voltagesV) {
        return netlist.loads().stream()
                .mapToDouble(load -> voltagesV[load.node()] / load.ohms())
                .toArray();
    }
}
