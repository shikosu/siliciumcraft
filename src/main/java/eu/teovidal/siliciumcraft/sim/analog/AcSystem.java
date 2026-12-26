package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Arrays;

/**
 * Système en petits signaux {@code (G + Y(ω))·x = b}, à une pulsation ω (voir {@code docs/04} §10).
 *
 * <p>G est la matrice réelle du circuit figé à son point de repos : elle vient des mêmes tampons que Newton, donc des
 * mêmes tangentes, et ne dépend pas de la fréquence. Seuls les composants à mémoire ajoutent une admittance, par
 * {@link ReactiveComponent#stampAc}. Les lignes et les colonnes sont celles de {@link MnaSystem}.
 */
public final class AcSystem {

    private final MnaSystem layout;
    private final double[][] frozen;
    private final double[][] re;
    private final double[][] im;
    private double radPerS;

    /** @param frozen système réel assemblé au point de repos, sans les composants à mémoire ; il n'est pas modifié */
    AcSystem(MnaSystem frozen) {
        this.layout = frozen;
        this.frozen = frozen.matrix();
        int size = this.frozen.length;
        this.re = new double[size][size];
        this.im = new double[size][size];
    }

    /** Repart de G, prêt à recevoir les admittances à cette pulsation. */
    void begin(double newRadPerS) {
        radPerS = newRadPerS;
        for (int i = 0; i < frozen.length; i++) {
            System.arraycopy(frozen[i], 0, re[i], 0, frozen.length);
            Arrays.fill(im[i], 0.0);
        }
    }

    /** @return ω = 2π·f, en radians par seconde */
    public double radPerS() {
        return radPerS;
    }

    /**
     * Tampon d'une admittance y entre deux nœuds : celui d'une conductance, en complexe.
     *
     * @param y admittance en siemens
     */
    public void stampAdmittance(Node i, Node j, Complex y) {
        add(layout.row(i), layout.column(i), y, 1.0);
        add(layout.row(j), layout.column(j), y, 1.0);
        add(layout.row(i), layout.column(j), y, -1.0);
        add(layout.row(j), layout.column(i), y, -1.0);
    }

    /**
     * Tampon d'un courant {@code y · (V(ctrlPlus) − V(ctrlMinus))} de {@code from} vers {@code to}, comme
     * {@link MnaSystem#stampTransconductance}.
     *
     * @param y transadmittance en siemens
     */
    public void stampTransadmittance(Node from, Node to, Node ctrlPlus, Node ctrlMinus, Complex y) {
        add(layout.row(from), layout.column(ctrlPlus), y, 1.0);
        add(layout.row(from), layout.column(ctrlMinus), y, -1.0);
        add(layout.row(to), layout.column(ctrlPlus), y, -1.0);
        add(layout.row(to), layout.column(ctrlMinus), y, 1.0);
    }

    private void add(int row, int column, Complex y, double sign) {
        if (row >= 0 && column >= 0) { // la masse n'a ni ligne ni colonne
            re[row][column] += sign * y.re();
            im[row][column] += sign * y.im();
        }
    }

    /** @return la décomposition du système assemblé, qui est détruit */
    ComplexLu factor() {
        return new ComplexLu(re, im);
    }
}
