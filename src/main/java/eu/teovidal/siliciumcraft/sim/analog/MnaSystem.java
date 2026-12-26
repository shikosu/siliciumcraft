package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.UnionFind;

/**
 * Système linéaire {@code G·x = b} en cours d'assemblage, avec les primitives
 * de tampon (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §1 et §2).
 *
 * <p>Avec n = nœuds hors masse et m = sources de tension, les inconnues sont les n tensions
 * (en V) puis les m courants des sources (en A). Dans l'ordre naturel de {@code docs/04} §1 :
 * <pre>
 *   G = [ A   B ]     A (n×n) : conductances      B, C : incidence des sources
 *       [ C   0 ]     b = [ courants injectés | tensions des sources ]
 * </pre>
 * En mémoire, les lignes et les colonnes sont permutées (voir ci-dessous).
 * La masse n'a ni ligne ni colonne.
 *
 * <p><b>Ordre des lignes et des colonnes.</b> La résolution élimine les inconnues dans
 * l'ordre des colonnes. Si elle commençait par les nœuds internes, l'alimentation serait
 * encore inconnue : dans une chaîne d'amplificateurs, son influence serait multipliée par
 * tous les gains et noierait le résultat dans les arrondis. Comme SPICE, on traite donc
 * d'abord les nœuds dont une source fixe la tension (décision D26). Chaque source se voit
 * attribuer un de ses nœuds, s'il en reste un de libre, puis :
 * <ul>
 *   <li>la colonne de ce nœud passe en tête, et l'équation de la source se place sur la même
 *       ligne : le pivot vaut ±1 ;</li>
 *   <li>la loi des nœuds de ce nœud prend la ligne {@code n + j}, où elle sert à trouver le
 *       courant de la source : le pivot vaut encore ±1.</li>
 * </ul>
 * Les autres nœuds suivent dans l'ordre de leur création.
 *
 * <p>Seul {@link MnaSolver} crée un {@code MnaSystem} ; les composants s'y
 * contentent d'appeler les méthodes {@code stamp...}.
 */
public final class MnaSystem {

    /** Valeur des tables ci-dessous pour la masse, qui n'a ni ligne ni colonne. */
    private static final int NONE = -1;

    private final int nodeUnknowns;
    private final int branchCapacity;
    /** Colonne de la tension de chaque nœud (indice du nœud → colonne). */
    private final int[] nodeColumn;
    /** Ligne de la loi des nœuds de chaque nœud (indice du nœud → ligne). */
    private final int[] nodeRow;
    /** Ligne de l'équation de chaque source (numéro d'ordre → ligne). */
    private final int[] sourceRow;
    /** Nœuds reliés par une conductance ou une source de tension. */
    private final UnionFind conductiveGroups;
    /** Nœuds reliés par des sources de tension seulement. */
    private final UnionFind sourceGroups;
    private final double timeStepS;
    private final double timeS;
    private final double[][] matrix;
    private final double[] rhs;
    private int branchesUsed;

    /**
     * @param nodeCount nombre de nœuds, masse comprise
     * @param sources   sources de tension, dans l'ordre où elles seront estampées
     * @param timeStepS pas de temps du transitoire en secondes, ou
     *                  {@link MnaSolver#DC_TIME_STEP_S} (0) en régime continu
     * @param timeS     instant à calculer, en secondes (0 en régime continu)
     */
    MnaSystem(int nodeCount, List<VoltageSource> sources, double timeStepS, double timeS) {
        this.timeStepS = timeStepS;
        this.timeS = timeS;
        this.nodeUnknowns = nodeCount - 1;
        this.branchCapacity = sources.size();
        int size = nodeUnknowns + branchCapacity;
        this.matrix = new double[size][size]; // initialisé à 0.0 par Java
        this.rhs = new double[size];

        this.nodeColumn = new int[nodeCount];
        this.nodeRow = new int[nodeCount];
        this.sourceRow = new int[branchCapacity];
        this.conductiveGroups = new UnionFind(nodeCount);
        this.sourceGroups = new UnionFind(nodeCount);
        orderUnknowns(sources);
    }

    /** Attribue lignes et colonnes, sources en tête (voir la Javadoc de la classe). */
    private void orderUnknowns(List<VoltageSource> sources) {
        Arrays.fill(nodeColumn, NONE);
        Arrays.fill(nodeRow, NONE);

        int nextColumn = 0;
        for (int j = 0; j < sources.size(); j++) {
            int currentIndex = nodeUnknowns + j; // colonne du courant i_j
            int node = freeNodeOf(sources.get(j));
            if (node == NONE) {
                sourceRow[j] = currentIndex; // aucun nœud libre : le pivotage s'en chargera
            } else {
                nodeColumn[node] = nextColumn;
                sourceRow[j] = nextColumn;
                nodeRow[node] = currentIndex;
                nextColumn++;
            }
        }
        for (int node = 1; node < nodeColumn.length; node++) {
            if (nodeColumn[node] == NONE) {
                nodeColumn[node] = nextColumn;
                nodeRow[node] = nextColumn;
                nextColumn++;
            }
        }
    }

    /** @return un nœud de la source, hors masse et pas encore attribué, ou {@link #NONE} */
    private int freeNodeOf(VoltageSource source) {
        for (Node node : List.of(source.plus(), source.minus())) {
            requireKnown(node);
            if (!node.isGround() && nodeColumn[node.index()] == NONE) {
                return node.index();
            }
        }
        return NONE;
    }

    /**
     * Tampon d'une conductance g entre les nœuds i et j.
     * <pre>
     *        i    j
     *   i [ +g   -g ]
     *   j [ -g   +g ]
     * </pre>
     * Si un des deux nœuds est la masse, seule la ligne/colonne de l'autre est écrite.
     *
     * @param i      premier nœud
     * @param j      second nœud
     * @param siemens conductance en siemens
     */
    public void stampConductance(Node i, Node j, double siemens) {
        conductiveGroups.join(i.index(), j.index());
        add(row(i), column(i), siemens);
        add(row(j), column(j), siemens);
        add(row(i), column(j), -siemens);
        add(row(j), column(i), -siemens);
    }

    /**
     * Tampon d'une source de courant commandée en tension : un courant
     * {@code g_m · (V(ctrlPlus) − V(ctrlMinus))} circule de {@code from} vers {@code to}.
     * C'est ainsi qu'une grille ou une base commande un transistor.
     * <pre>
     *          ctrlPlus  ctrlMinus
     *   from [   +g_m      -g_m   ]
     *   to   [   -g_m      +g_m   ]
     * </pre>
     * Contrairement à une résistance, cette contribution rend G non symétrique.
     *
     * @param from      nœud d'où le courant est prélevé
     * @param to        nœud où il est injecté
     * @param ctrlPlus  nœud de commande positif
     * @param ctrlMinus nœud de commande négatif
     * @param siemens   transconductance g_m, en siemens
     */
    public void stampTransconductance(Node from, Node to, Node ctrlPlus, Node ctrlMinus,
                                      double siemens) {
        add(row(from), column(ctrlPlus), siemens);
        add(row(from), column(ctrlMinus), -siemens);
        add(row(to), column(ctrlPlus), -siemens);
        add(row(to), column(ctrlMinus), siemens);
    }

    /** Ajoute une valeur à G, sauf si la ligne ou la colonne est celle de la masse. */
    private void add(int row, int column, double value) {
        if (row != NONE && column != NONE) {
            matrix[row][column] += value;
        }
    }

    /**
     * Tampon d'une source de courant : le courant circule dans la source de
     * {@code from} vers {@code to}. {@code b[from] -= I ; b[to] += I}.
     *
     * @param from nœud d'où le courant est prélevé
     * @param to   nœud où il est injecté
     * @param amps courant en ampères
     */
    public void stampCurrentSource(Node from, Node to, double amps) {
        int rf = row(from);
        int rt = row(to);
        if (rf != NONE) {
            rhs[rf] -= amps;
        }
        if (rt != NONE) {
            rhs[rt] += amps;
        }
    }

    /**
     * Tampon d'une source de tension entre {@code plus} et {@code minus} : ajoute
     * une inconnue (son courant i_V) donc une ligne et une colonne k.
     * <pre>
     *        plus  minus   k
     *   plus [              +1 ]
     *   minus[              -1 ]
     *   k    [ +1    -1      0 ]      b[k] = V
     * </pre>
     * La ligne k est ensuite rangée à la place prévue par la Javadoc de la classe.
     *
     * @param plus  borne positive
     * @param minus borne négative
     * @param volts tension en volts
     */
    public void stampVoltageSource(Node plus, Node minus, double volts) {
        if (branchesUsed >= branchCapacity) {
            throw new IllegalStateException("Plus de sources de tension estampées que prévu ("
                    + branchCapacity + ")");
        }
        conductiveGroups.join(plus.index(), minus.index());
        if (!sourceGroups.join(plus.index(), minus.index())) {
            throw new SingularMatrixException(SingularMatrixException.Kind.VOLTAGE_SOURCE_LOOP,
                    List.of(plus, minus), "source de tension en court-circuit, ou en parallèle avec"
                            + " d'autres sources, entre les nœuds " + plus.index() + " et "
                            + minus.index() + ".");
        }
        int currentColumn = nodeUnknowns + branchesUsed;
        int equationRow = sourceRow[branchesUsed];
        branchesUsed++;
        // Loi des nœuds : i_V sort du nœud + et revient par le nœud −.
        add(row(plus), currentColumn, 1.0);
        add(row(minus), currentColumn, -1.0);
        // Équation de la source : V(plus) − V(minus) = volts.
        add(equationRow, column(plus), 1.0);
        add(equationRow, column(minus), -1.0);
        rhs[equationRow] = volts;
    }

    /**
     * Relie chaque nœud à une tension fixe par une conductance d'amortissement (voir
     * {@code MnaSolver.solveByPowerUp}). C'est le modèle compagnon d'un condensateur vers la
     * masse, chargé à la tension qu'avait le nœud dans {@code anchor}.
     *
     * @param siemens conductance d'amortissement, en siemens
     * @param anchor  solution précédente
     */
    void stampDamping(double siemens, Solution anchor) {
        for (int index = 1; index < nodeColumn.length; index++) {
            add(nodeRow[index], nodeColumn[index], siemens);
            rhs[nodeRow[index]] += siemens * anchor.voltage(new Node(index));
        }
    }

    /**
     * Vérifie que chaque nœud a un chemin conducteur vers la masse. Ce contrôle porte sur le
     * câblage et non sur les valeurs : un seuil numérique ne sait pas distinguer un réseau
     * flottant d'un circuit qui mélange des milliohms et des gigaohms.
     *
     * @throws SingularMatrixException s'il existe au moins un nœud flottant
     */
    void requireNoFloatingNode() {
        List<Node> floating = new ArrayList<>();
        for (int index = 1; index < nodeColumn.length; index++) {
            if (!conductiveGroups.areJoined(index, Node.GROUND.index())) {
                floating.add(new Node(index));
            }
        }
        if (!floating.isEmpty()) {
            List<Integer> indices = floating.stream().map(Node::index).toList();
            throw new SingularMatrixException(SingularMatrixException.Kind.FLOATING_NODES, floating,
                    "nœuds flottants, sans chemin conducteur vers la masse : " + indices + ".");
        }
    }

    /** @return la ligne de la loi des nœuds, ou {@link #NONE} pour la masse */
    int row(Node node) {
        requireKnown(node);
        return nodeRow[node.index()];
    }

    /** @return la colonne de la tension du nœud, ou {@link #NONE} pour la masse */
    int column(Node node) {
        requireKnown(node);
        return nodeColumn[node.index()];
    }

    private void requireKnown(Node node) {
        if (node.index() >= nodeColumn.length) {
            throw new IllegalArgumentException("Nœud " + node.index() + " inconnu : le circuit a "
                    + nodeColumn.length + " nœuds (masse comprise)");
        }
    }

    /**
     * @param x    solution du système
     * @param node nœud du circuit
     * @return la tension du nœud, en volts (0 pour la masse)
     */
    double nodeVoltage(double[] x, Node node) {
        return node.isGround() ? 0.0 : x[column(node)];
    }

    /**
     * @param x solution du système
     * @param j numéro d'ordre de la source de tension
     * @return son courant, en ampères
     */
    double sourceCurrent(double[] x, int j) {
        return x[nodeUnknowns + j];
    }

    /**
     * Pas de temps de l'assemblage en cours. Les composants à mémoire (condensateur,
     * bobine) en ont besoin pour leur modèle compagnon.
     *
     * @return le pas de temps en secondes, ou 0 en régime continu
     */
    public double timeStepS() {
        return timeStepS;
    }

    /** @return l'instant à calculer en secondes, ou 0 en régime continu */
    public double timeS() {
        return timeS;
    }

    /** @return matrice G (le solveur la modifie en place pendant la LU) */
    double[][] matrix() {
        return matrix;
    }

    /** Annule toutes les sources écrites jusqu'ici : il ne reste que la réponse aux variations. */
    void clearSources() {
        Arrays.fill(rhs, 0.0);
    }

    /** @return vecteur b */
    double[] rhs() {
        return rhs;
    }
}
