package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;

/**
 * Règle un {@link ResponseModel} sur une réponse mesurée, par la méthode de Levenberg-Marquardt : à chaque tour, on
 * remplace le modèle par sa tangente et on résout les moindres carrés, avec un amortissement λ qui raccourcit le pas
 * tant qu'il n'améliore rien.
 *
 * <pre>
 *   (JᵀJ + λ·diag(JᵀJ))·δ = −Jᵀr          r = poids · (modèle − mesure), en décibels
 * </pre>
 *
 * <p>Certains réglages ne se voient pas : une coupure sous 20 Hz ne se distingue pas d'un gain plus faible. Un léger
 * rappel vers un réglage de référence, celui de la commande voisine, les tient en place.
 */
final class ResponseFit {

    /**
     * @param parameters voir {@link ResponseModel}
     * @param cost       somme des carrés des écarts pondérés, rappel compris, en dB²
     * @param worstDb    plus grand écart pondéré aux fréquences mesurées, en décibels
     */
    record Solution(double[] parameters, double cost, double worstDb) {
    }

    /**
     * Travail permis pour un filtre entier, tous modèles et toutes commandes compris : un nombre d'évaluations, et non
     * une durée, pour que le résultat soit le même sur toutes les machines. Une évaluation prend 1,5 µs environ. Les
     * filtres réels en demandent de 60 à 20 000 ; une fiche forgée, sans ce plafond, 74 000.
     */
    static final class Budget {

        private static final int EVALUATIONS = 50_000;

        private int spent;

        /** Une fois épuisé, une résolution s'arrête à la meilleure solution trouvée. */
        boolean isExhausted() {
            return spent >= EVALUATIONS;
        }

        int spent() {
            return spent;
        }
    }

    private static final double DB_PER_LOG = 20.0 / Math.log(10.0);
    /** Tours au plus ; un ajustement ordinaire en prend une dizaine. */
    private static final int MAX_ITERATIONS = 60;
    private static final int MAX_DAMPINGS = 12;
    private static final double FIRST_DAMPING = 1.0e-3;
    private static final double DAMPING_UP = 6.0;
    private static final double DAMPING_DOWN = 0.2;
    /** Amélioration relative sous laquelle on s'arrête, et coût déjà parfait en dB². */
    private static final double SETTLED = 1.0e-6;
    private static final double PERFECT = 1.0e-10;
    /** Plus grand mouvement d'un réglage en un tour, en logarithme naturel : un facteur 7,4. */
    private static final double MAX_MOVE = 2.0;

    /** Force du rappel, en décibels par unité de logarithme. Une fréquence est bien plus libre qu'un gain ou un Q. */
    private static final double FREQUENCY_PULL = 3.0e-3;
    private static final double OTHER_PULL = 1.0e-1;

    /** Bornes des réglages. */
    private static final double MIN_LOG_HZ = Math.log(1.0e-5);
    private static final double MAX_LOG_HZ = Math.log(1.0e6);
    private static final double MAX_LOG_Q = Math.log(200.0);
    private static final double MIN_LOG_Q = Math.log(1.0e-2);
    private static final double MAX_LOG_GAIN = Math.log(1.0e6);

    /** Départs d'une recherche sans voisin : fréquences (Hz) et facteurs de qualité essayés pour une cellule. */
    private static final double[] START_HZ = {8.0, 40.0, 120.0, 350.0, 1.0e3, 3.0e3, 9.0e3, 3.0e4};
    private static final double[] START_Q = {0.5, 3.0};
    private static final double[] START_ZERO_RATIO = {0.1, 0.5, 1.0, 2.0, 10.0};
    private static final double START_ZERO_Q = 10.0;
    /** Meilleurs départs affinés. */
    private static final int KEPT_STARTS = 4;
    /** Pour une cellule plus amortie, la résonance n'a pas de sommet utile. */
    private static final double MIN_PEAK_Q = 0.8;

    private static final double[] POINTS_U = pointsU();

    private final ResponseModel model;
    private final ResponseTarget target;
    private final double[] reference;
    private final Budget budget;
    /** Carrés des fréquences : celles du banc, puis celle du sommet de la résonance. */
    private final double[] u;
    private final double[] logs;
    private final double[] residuals;
    private final double[][] slopes;
    /** Poids du dernier calcul : nuls pour un sommet absent, ou un gain sous le plancher du banc. */
    private final double[] weights;

    /** @param reference réglages vers lesquels rappeler ceux qui ne se voient pas ; vide sans voisin */
    ResponseFit(ResponseModel model, ResponseTarget target, double[] reference, Budget budget) {
        this.model = model;
        this.target = target;
        this.reference = reference;
        this.budget = budget;
        this.u = Arrays.copyOf(POINTS_U, POINTS_U.length + 1);
        this.logs = new double[u.length];
        this.residuals = new double[u.length];
        this.weights = new double[u.length];
        this.slopes = new double[model.parameterCount()][u.length];
        Arrays.fill(slopes[0], 2.0); // ln G compte double dans ln|H|²
    }

    private static double[] pointsU() {
        double[] u = new double[AudioModule.RESPONSE_POINTS];
        for (int i = 0; i < u.length; i++) {
            u[i] = Math.pow(AudioModule.responseHz(i), 2.0);
        }
        return u;
    }

    // ---- Résolution ---------------------------------------------------------------------------------------

    /** @return la meilleure solution trouvée depuis ce départ ; jamais pire que lui, toujours finie */
    Solution solve(double[] start) {
        int size = start.length;
        double[] best = bounded(start);
        double cost = evaluate(best, true);
        double damping = FIRST_DAMPING;
        double[][] normal = new double[size][size];
        double[] gradient = new double[size];
        for (int iteration = 0; iteration < MAX_ITERATIONS && cost > PERFECT && !budget.isExhausted(); iteration++) {
            assemble(best, normal, gradient);
            boolean improved = false;
            double before = cost;
            for (int attempt = 0; attempt < MAX_DAMPINGS && !improved; attempt++) {
                double[] move = step(normal, gradient, damping);
                double[] tried = best.clone();
                for (int k = 0; k < size; k++) {
                    tried[k] += Math.clamp(move[k], -MAX_MOVE, MAX_MOVE);
                }
                tried = bounded(tried);
                double triedCost = evaluate(tried, false);
                improved = triedCost < cost;
                if (improved) {
                    best = tried;
                    cost = triedCost;
                    damping *= DAMPING_DOWN;
                } else {
                    damping *= DAMPING_UP;
                }
            }
            if (!improved || before - cost < SETTLED * before) {
                break;
            }
            evaluate(best, true);
        }
        evaluate(best, false);
        double worst = 0.0;
        for (int i = 0; i < POINTS_U.length; i++) {
            worst = Math.max(worst, Math.abs(residuals[i]));
        }
        return new Solution(best, cost, worst);
    }

    /** Calcule les écarts pondérés, en décibels, et leurs dérivées. */
    private double evaluate(double[] parameters, boolean derive) {
        budget.spent++;
        double peakHz = peakHz(parameters);
        int peak = POINTS_U.length;
        u[peak] = peakHz > 0.0 ? peakHz * peakHz : 1.0;
        Arrays.fill(logs, 2.0 * parameters[0]);
        for (int cell = 0; cell < model.cells().size(); cell++) {
            model.cells().get(cell).accumulate(parameters, model.offset(cell), u, logs,
                    derive ? slopes : new double[0][]);
        }
        double cost = 0.0;
        for (int i = 0; i < u.length; i++) {
            double decibels = 0.5 * DB_PER_LOG * logs[i];
            weights[i] = i == peak ? peakHz > 0.0 ? 1.0 : 0.0
                    : target.isFloor(i) && decibels < target.decibels()[i] ? 0.0 : target.weights()[i];
            residuals[i] = weights[i] == 0.0 ? 0.0
                    : weights[i] * (decibels - (i == peak ? target.peakDb() : target.decibels()[i]));
            cost += residuals[i] * residuals[i];
        }
        for (int k = 0; k < reference.length; k++) {
            cost += Math.pow(pull(k) * (parameters[k] - reference[k]), 2.0);
        }
        return Double.isFinite(cost) ? cost : Double.MAX_VALUE;
    }

    private double pull(int parameter) {
        return model.isFrequency(parameter) ? FREQUENCY_PULL : OTHER_PULL;
    }

    /** @return la fréquence du sommet de la cellule la plus résonante, en hertz ; 0 s'il n'y a rien à y comparer */
    private double peakHz(double[] parameters) {
        if (Double.isNaN(target.peakDb())) {
            return 0.0;
        }
        double sharpest = MIN_PEAK_Q;
        double hz = 0.0;
        for (int cell = 0; cell < model.cells().size(); cell++) {
            CellShape shape = model.cells().get(cell);
            if (shape.order() < 2) {
                continue;
            }
            double q = Math.exp(parameters[model.offset(cell) + 1]);
            if (q > sharpest) {
                sharpest = q;
                double shift = Math.sqrt(1.0 - 1.0 / (2.0 * q * q));
                hz = Math.exp(parameters[model.offset(cell)]) * switch (shape) {
                    case LOW_2 -> shift;
                    case HIGH_2 -> 1.0 / shift;
                    default -> 1.0;
                };
            }
        }
        return hz;
    }

    /** Remplit JᵀJ et Jᵀr. */
    private void assemble(double[] parameters, double[][] normal, double[] gradient) {
        int size = parameters.length;
        for (int a = 0; a < size; a++) {
            Arrays.fill(normal[a], 0.0);
            gradient[a] = 0.0;
        }
        for (int i = 0; i < u.length; i++) {
            double scale = 0.5 * DB_PER_LOG * weights[i];
            for (int a = 0; a < size; a++) {
                double slope = scale * slopes[a][i];
                gradient[a] += slope * residuals[i];
                for (int b = 0; b <= a; b++) {
                    normal[a][b] += slope * scale * slopes[b][i];
                }
            }
        }
        for (int k = 0; k < reference.length; k++) {
            double squarePull = pull(k) * pull(k);
            gradient[k] += squarePull * (parameters[k] - reference[k]);
            normal[k][k] += squarePull;
        }
    }

    /** Résout le système amorti par la factorisation de Cholesky A = L·Lᵀ. */
    private static double[] step(double[][] normal, double[] gradient, double damping) {
        int size = gradient.length;
        double[][] lower = new double[size][size];
        double[] move = new double[size];
        for (int a = 0; a < size; a++) {
            for (int b = 0; b <= a; b++) {
                double sum = normal[a][b];
                if (a == b) {
                    sum += damping * normal[a][a] + PERFECT; // un réglage sans effet reste en place
                }
                for (int k = 0; k < b; k++) {
                    sum -= lower[a][k] * lower[b][k];
                }
                lower[a][b] = a == b ? Math.sqrt(Math.max(sum, Double.MIN_NORMAL)) : sum / lower[b][b];
            }
        }
        for (int a = 0; a < size; a++) {
            double sum = -gradient[a];
            for (int k = 0; k < a; k++) {
                sum -= lower[a][k] * move[k];
            }
            move[a] = sum / lower[a][a];
        }
        for (int a = size - 1; a >= 0; a--) {
            double sum = move[a];
            for (int k = a + 1; k < size; k++) {
                sum -= lower[k][a] * move[k];
            }
            move[a] = sum / lower[a][a];
        }
        return move;
    }

    private double[] bounded(double[] parameters) {
        double[] kept = parameters.clone();
        for (int k = 0; k < kept.length; k++) {
            double min = k == 0 ? -MAX_LOG_GAIN : model.isFrequency(k) ? MIN_LOG_HZ : MIN_LOG_Q;
            double max = k == 0 ? MAX_LOG_GAIN : model.isFrequency(k) ? MAX_LOG_HZ : MAX_LOG_Q;
            kept[k] = Double.isFinite(kept[k]) ? Math.clamp(kept[k], min, max) : 0.5 * (min + max);
        }
        return kept;
    }

    // ---- Recherche sans voisin ----------------------------------------------------------------------------

    /**
     * Cherche sans rien savoir : garde les réglages du modèle qui a une cellule de moins, et essaie la nouvelle un peu
     * partout.
     *
     * @param parent réglages de {@link ResponseModel#parent} ; ignorés pour un modèle sans cellule
     */
    Solution search(double[] parent) {
        if (model.cells().isEmpty()) {
            return solve(new double[] {0.0});
        }
        List<Solution> starts = new ArrayList<>();
        for (double[] cell : cellStarts(model.cells().getLast())) {
            double[] start = Arrays.copyOf(parent, parent.length + cell.length);
            System.arraycopy(cell, 0, start, parent.length, cell.length);
            start[0] = levelled(start);
            starts.add(new Solution(start, evaluate(start, false), 0.0));
        }
        starts.sort(Comparator.comparingDouble(Solution::cost));
        return starts.stream().limit(KEPT_STARTS).map(start -> solve(start.parameters()))
                .min(Comparator.comparingDouble(Solution::cost)).orElseThrow();
    }

    /** @return ln G qui annule la moyenne pondérée des écarts */
    private double levelled(double[] start) {
        evaluate(start, false);
        double sum = 0.0;
        double squares = Double.MIN_NORMAL;
        for (int i = 0; i < POINTS_U.length; i++) {
            sum += weights[i] * residuals[i];
            squares += weights[i] * weights[i];
        }
        return start[0] - sum / squares / DB_PER_LOG;
    }

    private static List<double[]> cellStarts(CellShape shape) {
        List<double[]> starts = new ArrayList<>();
        for (double hz : START_HZ) {
            double logHz = Math.log(hz);
            if (shape.order() == 1 && !shape.hasZeros()) {
                starts.add(new double[] {logHz});
                continue;
            }
            for (double ratio : shape.hasZeros() ? START_ZERO_RATIO : new double[] {1.0}) {
                double logZeroHz = logHz + Math.log(ratio);
                if (shape.order() == 1) {
                    starts.add(new double[] {logHz, logZeroHz});
                    continue;
                }
                for (double q : START_Q) {
                    starts.add(shape.hasZeros() ? new double[] {logHz, Math.log(q), logZeroHz, Math.log(START_ZERO_Q)}
                            : new double[] {logHz, Math.log(q)});
                }
            }
        }
        return starts;
    }
}
