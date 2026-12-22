package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Système linéaire {@code G·x = b} en cours d'assemblage, avec les primitives
 * de tampon (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §1 et §2).
 *
 * <p>Disposition des inconnues, avec n = nœuds hors masse et m = sources de tension :
 * <pre>
 *   x = [ V1 … Vn | i_1 … i_m ]        (tensions en V, puis courants en A)
 *
 *   G = [ A   B ]     A (n×n) : conductances      B, C : incidence des sources
 *       [ C   0 ]     b = [ courants injectés | tensions des sources ]
 * </pre>
 * Le nœud d'indice {@code k ≥ 1} occupe la ligne et la colonne {@code k − 1} ;
 * la masse n'en a pas. La {@code j}-ième source de tension estampée occupe la
 * ligne et la colonne {@code n + j}.
 *
 * <p>Seul {@link MnaSolver} crée un {@code MnaSystem} ; les composants s'y
 * contentent d'appeler les méthodes {@code stamp...}.
 */
public final class MnaSystem {

    private final int nodeCount;
    private final int nodeUnknowns;
    private final int branchCapacity;
    private final double timeStepS;
    private final double[][] matrix;
    private final double[] rhs;
    private int branchesUsed;

    /**
     * @param nodeCount   nombre de nœuds, masse comprise
     * @param branchCount nombre de sources de tension (inconnues de courant)
     * @param timeStepS   pas de temps du transitoire en secondes, ou
     *                    {@link MnaSolver#DC_TIME_STEP_S} (0) en régime continu
     */
    MnaSystem(int nodeCount, int branchCount, double timeStepS) {
        this.timeStepS = timeStepS;
        this.nodeCount = nodeCount;
        this.nodeUnknowns = nodeCount - 1;
        this.branchCapacity = branchCount;
        int size = nodeUnknowns + branchCount;
        this.matrix = new double[size][size]; // initialisé à 0.0 par Java
        this.rhs = new double[size];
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
        int ri = row(i);
        int rj = row(j);
        if (ri >= 0) {
            matrix[ri][ri] += siemens;
        }
        if (rj >= 0) {
            matrix[rj][rj] += siemens;
        }
        if (ri >= 0 && rj >= 0) {
            matrix[ri][rj] -= siemens;
            matrix[rj][ri] -= siemens;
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
        if (rf >= 0) {
            rhs[rf] -= amps;
        }
        if (rt >= 0) {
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
        int rp = row(plus);
        int rm = row(minus);
        int k = nodeUnknowns + branchesUsed++;
        if (rp >= 0) {
            matrix[rp][k] += 1.0;
            matrix[k][rp] += 1.0;
        }
        if (rm >= 0) {
            matrix[rm][k] -= 1.0;
            matrix[k][rm] -= 1.0;
        }
        rhs[k] = volts;
    }

    /** @return la ligne/colonne du nœud, ou -1 pour la masse (qui n'en a pas) */
    private int row(Node node) {
        if (node.index() >= nodeCount) {
            throw new IllegalArgumentException("Nœud " + node.index() + " inconnu : le circuit a "
                    + nodeCount + " nœuds (masse comprise)");
        }
        return node.index() - 1;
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

    /** @return matrice G (le solveur la modifie en place pendant la LU) */
    double[][] matrix() {
        return matrix;
    }

    /** @return vecteur b */
    double[] rhs() {
        return rhs;
    }

    /** @return nombre d'inconnues de tension (nœuds hors masse) */
    int nodeUnknowns() {
        return nodeUnknowns;
    }
}
