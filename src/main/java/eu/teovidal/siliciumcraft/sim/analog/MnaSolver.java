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
 * <p>Les composants non linéaires (diode, transistors) sont traités par la méthode de
 * Newton-Raphson, qui répète cette résolution. {@link #solveDc} traite le régime
 * continu ; le transitoire est dans {@link TransientSolver}, qui réutilise
 * {@link #solve}. Voir {@code docs/04-SIMULATION-ANALOGIQUE.md}.
 */
public final class MnaSolver {

    /**
     * Un pivot plus petit que cette fraction (sans unité) des termes soustraits pour l'obtenir
     * n'a plus aucun chiffre exact (décision D26) : un {@code double} a ~16 chiffres
     * significatifs. Les nœuds flottants, eux, sont repérés avant, sur le câblage.
     */
    static final double PIVOT_NOISE_REL = 1.0e-15;

    /**
     * On garde le pivot diagonal s'il atteint cette fraction (sans unité) du plus grand
     * candidat (décision D26 ; SPICE suit le même principe avec 1e-3). Dans une chaîne
     * d'étages amplificateurs, le plus grand candidat est le g_m de l'étage <i>suivant</i> :
     * le choisir à chaque fois mélange les étages et finit par noyer un circuit valide dans
     * les erreurs d'arrondi.
     */
    static final double DIAGONAL_PREFERENCE_REL = 1.0e-9;

    /** Pas de temps passé à l'assemblage en régime continu : 0 s signifie « pas de dynamique ». */
    static final double DC_TIME_STEP_S = 0.0;

    /** Plafond d'itérations de Newton-Raphson, sans unité (docs/04 §5). */
    static final int MAX_NEWTON_ITERATIONS = 50;

    /** Newton a convergé quand l'écart de linéarisation passe sous 1 µV (docs/04 §5). */
    static final double NEWTON_TOLERANCE_V = 1.0e-6;

    /** Mise sous tension progressive : amortissement de départ, puis minimal, en siemens. */
    private static final double FIRST_DAMPING_S = 1.0e-2;
    private static final double LAST_DAMPING_S = 1.0e-10;
    /** Facteurs appliqués à l'amortissement après une étape réussie ou ratée (sans unité). */
    private static final double DAMPING_DECREASE = 0.25;
    private static final double DAMPING_INCREASE = 8.0;
    /** Plafond d'étapes de la mise sous tension (sans unité) : le coût reste borné. */
    private static final int MAX_POWER_UP_STAGES = 60;

    /** Personne ne surveille les itérations. */
    static final Runnable UNWATCHED = () -> { };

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
     * @throws NonConvergenceException si ni Newton-Raphson, ni la mise sous tension
     *                                 progressive ne convergent
     * @throws IllegalStateException   si le circuit contient un condensateur ou une
     *                                 bobine (utiliser {@link TransientSolver})
     */
    public static Solution solveDc(Circuit circuit) {
        List<VoltageSource> sources = circuit.voltageSources();
        try {
            // Copie de travail : solve() y met à jour les points de fonctionnement.
            List<Component> components = new ArrayList<>(circuit.components());
            return solve(circuit.nodeCount(), components, sources, DC_TIME_STEP_S, 0.0);
        } catch (NonConvergenceException cycling) {
            return solveByPowerUp(circuit.nodeCount(), new ArrayList<>(circuit.components()), sources,
                    DC_TIME_STEP_S, 0.0, unpowered(circuit.nodeCount()), UNWATCHED);
        }
    }

    /** @return tous les nœuds à 0 V */
    static Solution unpowered(int nodeCount) {
        Map<Node, Double> zeroV = new HashMap<>();
        for (int index = 0; index < nodeCount; index++) {
            zeroV.put(new Node(index), 0.0);
        }
        return new Solution(zeroV, Map.of());
    }

    /**
     * Repli quand Newton tourne en rond (décision D28) : on imite la mise sous tension du
     * circuit réel. Un condensateur fictif sur chaque nœud, d'abord vide, empêche les tensions
     * de sauter ; on suit la charge pas à pas, puis on réduit cet amortissement jusqu'à 0. Le
     * résultat final est donc exactement celui du circuit d'origine.
     *
     * <p>Si une étape échoue, on revient à la précédente avec un amortissement plus fort.
     *
     * @param target liste <b>modifiée</b>, comme par {@link #solve}
     * @param start  tensions d'où partent les nœuds
     */
    static Solution solveByPowerUp(int nodeCount, List<Component> target, List<VoltageSource> sources,
                                   double timeStepS, double timeS, Solution start, Runnable beforeIteration) {
        Solution reached = start;
        List<Component> components = target;
        double dampingS = FIRST_DAMPING_S;
        NonConvergenceException lastFailure = null;

        for (int stage = 0; stage < MAX_POWER_UP_STAGES; stage++) {
            List<Component> attempt = new ArrayList<>(components);
            try {
                reached = newton(nodeCount, attempt, sources, timeStepS, timeS,
                        new Damping(dampingS, reached), beforeIteration);
                if (dampingS == 0.0) {
                    for (int i = 0; i < attempt.size(); i++) {
                        target.set(i, attempt.get(i));
                    }
                    return reached;
                }
                components = attempt;
                dampingS = dampingS <= LAST_DAMPING_S ? 0.0 : dampingS * DAMPING_DECREASE;
            } catch (NonConvergenceException failure) {
                lastFailure = failure;
                dampingS = Math.max(dampingS, LAST_DAMPING_S) * DAMPING_INCREASE;
            }
        }
        throw lastFailure;
    }

    /**
     * Amortissement de la mise sous tension.
     *
     * @param siemens conductance vers la tension d'ancrage (0 : aucun amortissement)
     * @param anchor  solution de l'étape précédente
     */
    private record Damping(double siemens, Solution anchor) {
        static final Damping NONE = new Damping(0.0, null);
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
     * @param timeS      instant à calculer, en secondes (valeur des sources variables)
     * @return la solution du circuit
     * @throws NonConvergenceException après {@link #MAX_NEWTON_ITERATIONS} itérations
     */
    static Solution solve(int nodeCount, List<Component> components,
                          List<VoltageSource> sources, double timeStepS, double timeS) {
        return solve(nodeCount, components, sources, timeStepS, timeS, UNWATCHED);
    }

    /** @param beforeIteration voir {@link AdaptiveSolver#AdaptiveSolver(int, List, double, double, Runnable)} */
    static Solution solve(int nodeCount, List<Component> components,
                          List<VoltageSource> sources, double timeStepS, double timeS, Runnable beforeIteration) {
        return newton(nodeCount, components, sources, timeStepS, timeS, Damping.NONE, beforeIteration);
    }

    private static Solution newton(int nodeCount, List<Component> components,
                                   List<VoltageSource> sources, double timeStepS, double timeS,
                                   Damping damping, Runnable beforeIteration) {
        LinearizationError error = null;
        for (int iteration = 0; iteration < MAX_NEWTON_ITERATIONS; iteration++) {
            beforeIteration.run();
            Solution solution;
            try {
                solution = solveLinearized(nodeCount, components, sources, timeStepS, timeS, damping);
            } catch (SingularMatrixException failure) {
                if (iteration == 0 || failure.kind() != SingularMatrixException.Kind.NUMERICAL) {
                    throw failure; // le circuit lui-même est en cause
                }
                // Newton s'est emballé : un nœud tenu seulement par G_min peut partir à des
                // millions de volts, et la matrice linéarisée là-bas n'a plus de sens.
                throw error.toException(iteration);
            }
            error = linearizeAround(solution, components);
            if (error.volts() < NEWTON_TOLERANCE_V) {
                return solution;
            }
        }
        throw error.toException(MAX_NEWTON_ITERATIONS);
    }

    /**
     * Plus grand écart de linéarisation du circuit.
     *
     * @param volts          écart, en volts (0 si le circuit est linéaire)
     * @param componentIndex indice du composant concerné (−1 si le circuit est linéaire)
     */
    private record LinearizationError(double volts, int componentIndex) {
        NonConvergenceException toException(int iterations) {
            return new NonConvergenceException(iterations, volts, NEWTON_TOLERANCE_V, componentIndex);
        }
    }

    /**
     * Déplace le point de fonctionnement de chaque composant non linéaire vers la solution.
     *
     * @return le plus grand écart de linéarisation avant ce déplacement
     */
    private static LinearizationError linearizeAround(Solution solution, List<Component> components) {
        double maxErrorV = 0.0;
        int worstIndex = -1;
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof NonlinearComponent nonlinear) {
                double errorV = nonlinear.linearizationErrorV(solution);
                if (!(errorV <= maxErrorV)) { // forme qui retient aussi NaN
                    maxErrorV = errorV;
                    worstIndex = i;
                }
                components.set(i, nonlinear.linearize(solution));
            }
        }
        return new LinearizationError(maxErrorV, worstIndex);
    }

    /** Assemble puis résout une fois le système linéaire {@code G·x = b}. */
    private static Solution solveLinearized(int nodeCount, List<Component> components,
                                            List<VoltageSource> sources, double timeStepS,
                                            double timeS, Damping damping) {
        MnaSystem system = new MnaSystem(nodeCount, sources, timeStepS, timeS);

        // Assemblage : chaque composant écrit son tampon, dans l'ordre de la liste.
        for (Component component : components) {
            component.stamp(system);
        }
        system.requireNoFloatingNode();
        if (damping.siemens() > 0.0) {
            system.stampDamping(damping.siemens(), damping.anchor());
        }

        int[] rowOrder = factor(system.matrix());
        double[] x = substitute(system.matrix(), rowOrder, system.rhs());

        return read(system, x, nodeCount, sources);
    }

    /** Relecture de x : tensions des nœuds (masse comprise), puis courants des sources. */
    static Solution read(MnaSystem system, double[] x, int nodeCount, List<VoltageSource> sources) {
        Map<Node, Double> voltages = new HashMap<>();
        for (int index = 0; index < nodeCount; index++) {
            Node node = new Node(index);
            voltages.put(node, system.nodeVoltage(x, node));
        }
        Map<VoltageSource, Double> currents = new HashMap<>();
        for (int j = 0; j < sources.size(); j++) {
            currents.put(sources.get(j), system.sourceCurrent(x, j));
        }
        return new Solution(voltages, currents);
    }

    /**
     * Décompose {@code a} en LU avec pivot partiel (algorithme de Doolittle) ; {@link #substitute} en tire ensuite
     * la solution, pour autant de seconds membres qu'on veut.
     *
     * <p>Étapes :
     * <ol>
     *   <li>Pour chaque colonne k : choisir le <b>pivot</b>. On garde la diagonale si elle
     *       est assez grande ; sinon on prend la plus grande valeur absolue (pivot
     *       partiel, pour limiter l'amplification des erreurs d'arrondi) ;</li>
     *   <li>si ce pivot n'est qu'un résidu d'arrondi : exception ;</li>
     *   <li>échanger la ligne du pivot avec la ligne k ;</li>
     *   <li>éliminer : pour chaque ligne i sous le pivot, calculer le multiplicateur
     *       {@code l = a[i][k] / a[k][k]}, le ranger dans {@code a[i][k]} (c'est le
     *       facteur L) et soustraire {@code l × ligne k} au reste de la ligne i
     *       (ce qui reste forme le facteur U).</li>
     * </ol>
     *
     * @param a matrice carrée n×n, <b>détruite</b> : elle contient L et U au retour
     * @return l'ordre des lignes : la ligne i de LU vient de la ligne {@code ordre[i]} de la matrice d'origine
     * @throws SingularMatrixException si un pivot est inutilisable
     */
    static int[] factor(double[][] a) {
        int n = a.length;

        // perm[i] = indice de la ligne d'origine, maintenant en position i
        // (mémorise les échanges de lignes, appliqués ensuite à b).
        int[] perm = new int[n];
        for (int i = 0; i < n; i++) {
            perm[i] = i;
        }

        for (int k = 0; k < n; k++) {
            // (1) pivot partiel : la plus grande valeur absolue de la colonne k, lignes k..n-1,
            //     sauf si la diagonale convient déjà (voir DIAGONAL_PREFERENCE_REL)
            int pivotRow = k;
            double pivotAbs = Math.abs(a[k][k]);
            for (int i = k + 1; i < n; i++) {
                double candidate = Math.abs(a[i][k]);
                if (candidate > pivotAbs) {
                    pivotAbs = candidate;
                    pivotRow = i;
                }
            }
            if (Math.abs(a[k][k]) >= DIAGONAL_PREFERENCE_REL * pivotAbs) {
                pivotRow = k;
                pivotAbs = Math.abs(a[k][k]);
            }

            // (2) pivot inutilisable ? La forme « !(x > seuil) » rejette aussi NaN.
            double threshold = PIVOT_NOISE_REL * subtractedMagnitude(a, pivotRow, k);
            if (!(pivotAbs > threshold)) {
                throw numericalFailure("pivot " + pivotAbs + " à la colonne " + k);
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
        return perm;
    }

    /**
     * Résout {@code L·y = P·b} (substitution avant), puis {@code U·x = y} (substitution arrière).
     *
     * @param a    matrice décomposée par {@link #factor}
     * @param perm ordre des lignes rendu par {@link #factor}
     * @param b    second membre de taille n (non modifié)
     * @return la solution x
     * @throws SingularMatrixException si le résultat n'est pas fini
     */
    static double[] substitute(double[][] a, int[] perm, double[] b) {
        int n = b.length;
        // Le tableau x sert d'abord à stocker y, puis est écrasé par la solution.
        double[] x = new double[n];

        // Substitution avant (L a une diagonale de 1, implicite)
        for (int i = 0; i < n; i++) {
            double sum = b[perm[i]];
            for (int j = 0; j < i; j++) {
                sum -= a[i][j] * x[j];
            }
            x[i] = sum;
        }

        // Substitution arrière, de la dernière ligne à la première
        for (int i = n - 1; i >= 0; i--) {
            double sum = x[i];
            for (int j = i + 1; j < n; j++) {
                sum -= a[i][j] * x[j];
            }
            x[i] = sum / a[i][i];
            if (!Double.isFinite(x[i])) {
                throw numericalFailure("résultat non fini à la colonne " + i);
            }
        }
        return x;
    }

    static SingularMatrixException numericalFailure(String detail) {
        return new SingularMatrixException(SingularMatrixException.Kind.NUMERICAL, List.of(),
                detail + ". Les valeurs des composants sont trop éloignées les unes des autres.");
    }

    /**
     * Ordre de grandeur des termes soustraits pour obtenir {@code a[row][k]}. L'élimination
     * a calculé {@code a[row][k] = valeur d'origine − Σ l[row][j]·u[j][k]} pour j &lt; k ; les
     * facteurs l et u sont encore rangés dans la matrice, il suffit de les relire.
     */
    private static double subtractedMagnitude(double[][] a, int row, int k) {
        double magnitude = 0.0;
        for (int j = 0; j < k; j++) {
            magnitude += Math.abs(a[row][j] * a[j][k]);
        }
        return magnitude;
    }
}
