package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Solveur en régime continu (DC) par analyse nodale modifiée (MNA) : assemble
 * le système {@code G·x = b} puis le résout par décomposition LU avec pivot
 * partiel, écrite à la main (aucune dépendance externe).
 *
 * <p>Les composants non linéaires (diode) sont traités par la méthode de
 * Newton-Raphson, qui répète cette résolution. {@link #solveDc} traite le régime
 * continu ; le transitoire est dans {@link TransientSolver}, qui réutilise
 * {@link #solve}. Voir {@code docs/04-SIMULATION-ANALOGIQUE.md}.
 */
public final class MnaSolver {

    /**
     * Un pivot est jugé nul s'il vaut moins de ce seuil <b>relatif</b> (sans unité)
     * multiplié par le plus grand coefficient de G. Une comparaison exacte avec 0
     * ne suffit pas : à cause des arrondis, un sous-réseau flottant laisse un pivot
     * résiduel de l'ordre de 1e-19 et non 0 exactement. En contrepartie, des
     * résistances au-delà de ~1e11 Ω (conductance ~1e-11 S) ne sont pas distinguables
     * d'un circuit ouvert.
     */
    static final double PIVOT_TOLERANCE_REL = 1.0e-12;

    /** Pas de temps passé à l'assemblage en régime continu : 0 s signifie « pas de dynamique ». */
    static final double DC_TIME_STEP_S = 0.0;

    /** Plafond d'itérations de Newton-Raphson, sans unité (docs/04 §5). */
    static final int MAX_NEWTON_ITERATIONS = 50;

    /** Newton a convergé quand l'écart de linéarisation passe sous 1 µV (docs/04 §5). */
    static final double NEWTON_TOLERANCE_V = 1.0e-6;

    private MnaSolver() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Calcule le point de fonctionnement DC d'un circuit.
     *
     * @param circuit circuit à résoudre
     * @return tensions des nœuds et courants des sources de tension
     * @throws SingularMatrixException si le système n'a pas de solution unique
     *                                 (nœud flottant, sources de tension incohérentes)
     * @throws NonConvergenceException si Newton-Raphson ne converge pas
     * @throws IllegalStateException   si le circuit contient un condensateur ou une
     *                                 bobine (utiliser {@link TransientSolver})
     */
    public static Solution solveDc(Circuit circuit) {
        // Copie de travail : solve() y met à jour les points de fonctionnement.
        List<Component> components = new ArrayList<>(circuit.components());
        return solve(circuit.nodeCount(), components, circuit.voltageSources(), DC_TIME_STEP_S);
    }

    /**
     * Résout le circuit par Newton-Raphson : partie commune au régime continu et à
     * chaque pas du transitoire.
     *
     * <p>À chaque itération, on résout le circuit linéarisé, puis on compare, pour
     * chaque composant non linéaire, la tension supposée et la tension obtenue. Un
     * circuit purement linéaire n'a aucun écart : il est résolu en une itération.
     *
     * @param nodeCount  nombre de nœuds, masse comprise
     * @param components composants à estamper, dans cet ordre ; liste <b>modifiée</b> :
     *                   les composants non linéaires y sont remplacés par leur version
     *                   linéarisée, qui sert de point de départ à l'appel suivant
     * @param sources    les sources de tension de {@code components}, dans le même ordre
     * @param timeStepS  pas de temps, ou {@link #DC_TIME_STEP_S} en régime continu
     * @return la solution du circuit
     * @throws NonConvergenceException après {@link #MAX_NEWTON_ITERATIONS} itérations
     */
    static Solution solve(int nodeCount, List<Component> components,
                          List<VoltageSource> sources, double timeStepS) {
        double errorV = Double.NaN;
        for (int iteration = 0; iteration < MAX_NEWTON_ITERATIONS; iteration++) {
            Solution solution = solveLinearized(nodeCount, components, sources, timeStepS);
            errorV = linearizeAround(solution, components);
            if (errorV < NEWTON_TOLERANCE_V) {
                return solution;
            }
        }
        throw new NonConvergenceException(MAX_NEWTON_ITERATIONS, errorV, NEWTON_TOLERANCE_V);
    }

    /**
     * Déplace le point de fonctionnement de chaque composant non linéaire vers la solution.
     *
     * @return le plus grand écart de linéarisation avant ce déplacement, en volts
     *         (0 si le circuit est linéaire)
     */
    private static double linearizeAround(Solution solution, List<Component> components) {
        double maxErrorV = 0.0;
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof NonlinearComponent nonlinear) {
                maxErrorV = Math.max(maxErrorV, nonlinear.linearizationErrorV(solution));
                components.set(i, nonlinear.linearize(solution));
            }
        }
        return maxErrorV;
    }

    /** Assemble puis résout une fois le système linéaire {@code G·x = b}. */
    private static Solution solveLinearized(int nodeCount, List<Component> components,
                                            List<VoltageSource> sources, double timeStepS) {
        MnaSystem system = new MnaSystem(nodeCount, sources.size(), timeStepS);

        // Assemblage : chaque composant écrit son tampon, dans l'ordre de la liste.
        for (Component component : components) {
            component.stamp(system);
        }

        double[] x = solveLinear(system.matrix(), system.rhs());

        // Relecture de x = [ V1 … Vn | i_1 … i_m ].
        int nodeUnknowns = system.nodeUnknowns();
        Map<Node, Double> voltages = new HashMap<>();
        voltages.put(Node.GROUND, 0.0);
        for (int index = 1; index < nodeCount; index++) {
            voltages.put(new Node(index), x[index - 1]);
        }
        Map<VoltageSource, Double> currents = new HashMap<>();
        for (int j = 0; j < sources.size(); j++) {
            currents.put(sources.get(j), x[nodeUnknowns + j]);
        }
        return new Solution(voltages, currents);
    }

    /**
     * Résout {@code a·x = b} par LU avec pivot partiel (algorithme de Doolittle).
     *
     * <p>Étapes :
     * <ol>
     *   <li>Pour chaque colonne k : choisir comme <b>pivot</b> la ligne la plus
     *       grande en valeur absolue (pivot partiel, pour limiter l'amplification
     *       des erreurs d'arrondi) ;</li>
     *   <li>si ce pivot est quasi nul : matrice singulière, on lève l'exception ;</li>
     *   <li>échanger la ligne du pivot avec la ligne k ;</li>
     *   <li>éliminer : pour chaque ligne i sous le pivot, calculer le multiplicateur
     *       {@code l = a[i][k] / a[k][k]}, le ranger dans {@code a[i][k]} (c'est le
     *       facteur L) et soustraire {@code l × ligne k} au reste de la ligne i
     *       (ce qui reste forme le facteur U) ;</li>
     *   <li>substitution avant : résoudre {@code L·y = P·b} ;</li>
     *   <li>substitution arrière : résoudre {@code U·x = y}.</li>
     * </ol>
     *
     * @param a matrice carrée n×n, <b>détruite</b> : elle contient L et U au retour
     * @param b second membre de taille n (non modifié)
     * @return la solution x
     * @throws SingularMatrixException si un pivot est quasi nul
     */
    private static double[] solveLinear(double[][] a, double[] b) {
        int n = b.length;
        double threshold = PIVOT_TOLERANCE_REL * maxAbs(a);

        // perm[i] = indice de la ligne d'origine, maintenant en position i
        // (mémorise les échanges de lignes, appliqués ensuite à b).
        int[] perm = new int[n];
        for (int i = 0; i < n; i++) {
            perm[i] = i;
        }

        // ---- Factorisation : P·A = L·U --------------------------------------
        for (int k = 0; k < n; k++) {
            // (1) pivot partiel : la plus grande valeur absolue de la colonne k, lignes k..n-1
            int pivotRow = k;
            double pivotAbs = Math.abs(a[k][k]);
            for (int i = k + 1; i < n; i++) {
                double candidate = Math.abs(a[i][k]);
                if (candidate > pivotAbs) {
                    pivotAbs = candidate;
                    pivotRow = i;
                }
            }

            // (2) matrice singulière ? La forme « !(x > seuil) » traite aussi NaN comme nul :
            //     on ne renvoie jamais de NaN, on lève l'exception.
            if (!(pivotAbs > threshold)) {
                throw new SingularMatrixException(k, pivotAbs, threshold);
            }

            // (3) échange des lignes k et pivotRow : en Java, a[i] est une référence vers
            //     un tableau, donc l'échange coûte O(1) et ne recopie aucun coefficient.
            if (pivotRow != k) {
                double[] tmpRow = a[k];
                a[k] = a[pivotRow];
                a[pivotRow] = tmpRow;
                int tmpIndex = perm[k];
                perm[k] = perm[pivotRow];
                perm[pivotRow] = tmpIndex;
            }

            // (4) élimination de Gauss sous le pivot
            for (int i = k + 1; i < n; i++) {
                double multiplier = a[i][k] / a[k][k];
                a[i][k] = multiplier; // facteur L (la partie sous la diagonale)
                for (int j = k + 1; j < n; j++) {
                    a[i][j] -= multiplier * a[k][j]; // facteur U (diagonale et au-dessus)
                }
            }
        }

        // ---- Résolution : L·y = P·b puis U·x = y ----------------------------
        // Le tableau x sert d'abord à stocker y, puis est écrasé par la solution.
        double[] x = new double[n];

        // (5) substitution avant (L a une diagonale de 1, implicite)
        for (int i = 0; i < n; i++) {
            double sum = b[perm[i]];
            for (int j = 0; j < i; j++) {
                sum -= a[i][j] * x[j];
            }
            x[i] = sum;
        }

        // (6) substitution arrière, de la dernière ligne à la première
        for (int i = n - 1; i >= 0; i--) {
            double sum = x[i];
            for (int j = i + 1; j < n; j++) {
                sum -= a[i][j] * x[j];
            }
            x[i] = sum / a[i][i];
        }
        return x;
    }

    /** @return le plus grand coefficient de la matrice en valeur absolue (0 si elle est vide) */
    private static double maxAbs(double[][] a) {
        double max = 0.0;
        for (double[] row : a) {
            for (double value : row) {
                max = Math.max(max, Math.abs(value));
            }
        }
        return max;
    }
}
