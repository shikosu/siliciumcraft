package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Modes propres d'un circuit linéarisé à son point de repos : livré à lui-même, chacun de ses états suit une somme de
 * termes {@code e^(λ·t)}. Un λ est un <b>pôle</b> des gains du circuit.
 *
 * <pre>
 *   λ réel négatif          retour simple, constante de temps −1/λ
 *   λ = σ ± jω, σ &lt; 0      résonance à ω/2π, facteur de qualité |λ| / (2·|σ|)
 *   partie réelle &gt; 0      le circuit s'éloigne de son équilibre : il bascule (λ réel) ou il oscille
 * </pre>
 *
 * <p><b>Méthode.</b> Un pas d'Euler implicite de durée h multiplie l'état par une matrice M = (I − h·A)⁻¹. On la mesure
 * colonne par colonne, avec les tampons du transitoire : un seul état à 1, les autres à 0. Ses valeurs propres μ
 * donnent {@code λ = (1 − 1/μ)/h}. Un pas ne voit bien que les modes de son échelle de temps, 0,1 ≤ |h·λ| &lt; 10 : on
 * recommence avec des pas de 0,1 ps à 1 000 s, et chaque mode n'est compté qu'une fois.
 */
final class NaturalModes {

    private static final double SHORTEST_STEP_S = 1.0e-13;
    private static final double LONGEST_STEP_S = 1.0e4;
    /** Rapport entre deux pas : aussi la largeur de la fenêtre où un pas voit bien. */
    private static final double STEP_RATIO = 100.0;
    private static final double WINDOW_START = 0.1;

    /** Rapport |partie réelle| / |λ| en dessous duquel un mode ne grandit ni ne s'éteint : les arrondis. */
    private static final double MARGINAL = 1.0e-6;

    private NaturalModes() {
    }

    /**
     * @param components composants au point de repos, linéarisés
     * @return les λ, en radians par seconde ; vide si le circuit n'a pas de mémoire
     */
    static List<Complex> of(int nodeCount, List<Component> components, Runnable beforeSolve) {
        List<Integer> states = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof ReactiveComponent) {
                states.add(i);
            }
        }
        List<Complex> modes = new ArrayList<>();
        if (states.isEmpty()) {
            return modes;
        }
        for (double h = SHORTEST_STEP_S; h < LONGEST_STEP_S; h *= STEP_RATIO) {
            beforeSolve.run();
            Optional<Complex[]> values = Eigenvalues.of(stepMatrix(nodeCount, components, states, h));
            for (Complex mu : values.orElseThrow(
                    () -> MnaSolver.numericalFailure("modes propres introuvables"))) {
                Complex scaled = Complex.ONE.minus(mu.magnitude() == 0.0 ? Complex.ZERO : mu.inverse()); // h·λ
                double size = scaled.magnitude();
                if (mu.magnitude() > 0.0 && size >= WINDOW_START && size < WINDOW_START * STEP_RATIO) {
                    modes.add(scaled.times(1.0 / h));
                }
            }
        }
        return modes;
    }

    /** @return M : la colonne j est l'état du circuit un pas après que son j-ième état valait 1 */
    private static double[][] stepMatrix(int nodeCount, List<Component> components, List<Integer> states,
                                         double h) {
        List<VoltageSource> sources = SteadyCircuit.sourcesOf(components);
        MnaSystem system = new MnaSystem(nodeCount, sources, h, 0.0);
        for (Component component : components) {
            component.stamp(system);
        }
        double[][] matrix = system.matrix();
        int[] rowOrder = MnaSolver.factor(matrix);

        // Ce second système ne sert qu'à écrire le courant qu'injecte un état : sa matrice n'est jamais lue.
        MnaSystem injection = new MnaSystem(nodeCount, sources, h, 0.0);
        double[][] step = new double[states.size()][states.size()];
        for (int j = 0; j < step.length; j++) {
            injection.clearSources();
            ((ReactiveComponent) components.get(states.get(j))).withState(1.0).stamp(injection);
            Solution solution = MnaSolver.read(injection,
                    MnaSolver.substitute(matrix, rowOrder, injection.rhs()), nodeCount, sources);
            for (int i = 0; i < step.length; i++) {
                ReactiveComponent component = (ReactiveComponent) components.get(states.get(i));
                step[i][j] = component.withState(i == j ? 1.0 : 0.0).advance(solution, h).state();
            }
        }
        return step;
    }

    /** @return les modes qui grandissent */
    static List<Complex> growing(List<Complex> modes) {
        return modes.stream().filter(mode -> mode.re() > MARGINAL * mode.magnitude()).toList();
    }

    /** @return vrai si ce mode oscille */
    static boolean oscillates(Complex mode) {
        return Math.abs(mode.im()) > MARGINAL * mode.magnitude();
    }
}
