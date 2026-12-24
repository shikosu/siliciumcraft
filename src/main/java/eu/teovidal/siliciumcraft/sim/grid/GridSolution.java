package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Résultat de {@link GridSolver} : la tension de <b>chaque</b> nœud et le courant de
 * <b>chaque</b> tronçon de la {@link GridNetlist}, y compris ceux que le solveur avait
 * fusionnés. Les indices sont ceux renvoyés par les méthodes {@code add...}.
 */
public final class GridSolution {

    private final double[] nodeVoltagesV;
    private final double[] linkCurrentsA;
    private final double[] sourceCurrentsA;
    private final double[] loadCurrentsA;

    /** Les tableaux sont cédés à la solution : l'appelant ({@link GridSolver}) ne les modifie plus. */
    GridSolution(double[] nodeVoltagesV, double[] linkCurrentsA,
                 double[] sourceCurrentsA, double[] loadCurrentsA) {
        this.nodeVoltagesV = nodeVoltagesV;
        this.linkCurrentsA = linkCurrentsA;
        this.sourceCurrentsA = sourceCurrentsA;
        this.loadCurrentsA = loadCurrentsA;
    }

    /** @return une solution « hors tension » : 0 V et 0 A partout (Java initialise les tableaux à 0) */
    public static GridSolution unpowered(GridNetlist netlist) {
        return new GridSolution(new double[netlist.nodeCount()], new double[netlist.links().size()],
                new double[netlist.sources().size()], new double[netlist.loads().size()]);
    }

    /** @return tension du nœud par rapport à la masse, en volts */
    public double voltageV(int node) {
        return nodeVoltagesV[node];
    }

    /** @return courant du tronçon en ampères, positif de {@code nodeA} vers {@code nodeB} */
    public double linkCurrentA(int link) {
        return linkCurrentsA[link];
    }

    /** @return courant <b>débité</b> par la source, en ampères (négatif si elle en absorbe) */
    public double sourceCurrentA(int source) {
        return sourceCurrentsA[source];
    }

    /** @return courant absorbé par la charge, en ampères */
    public double loadCurrentA(int load) {
        return loadCurrentsA[load];
    }
}
