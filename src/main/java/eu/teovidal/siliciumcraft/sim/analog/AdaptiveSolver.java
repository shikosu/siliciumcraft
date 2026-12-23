package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Solveur transitoire qui choisit lui-même son pas de temps : long quand rien ne bouge, court sur les
 * fronts. Un circuit au repos coûte un seul pas, une charge RC complète une centaine.
 *
 * <p>Erreur d'un pas : en Euler implicite, la dérivée calculée est celle de la <b>fin</b> du pas. Les
 * deux dernières dérivées sont donc séparées de Δt, ce qui donne la dérivée seconde :
 *
 * <pre>
 *   erreur ≈ ½·Δt²·x''        x'' ≈ (x'_n − x'_{n−1}) / Δt        ⇒  erreur ≈ ½·Δt·|x'_n − x'_{n−1}|
 * </pre>
 *
 * où x est la tension d'un condensateur ou le courant d'une bobine. Trop grande, le pas est refait plus
 * court ; sinon le suivant s'allonge, d'après erreur ∝ Δt². Une entrée qui change brusquement fait
 * sauter x' : le pas se raccourcit alors de lui-même.
 */
public final class AdaptiveSolver {

    /** Erreur admise par pas sur la tension d'un condensateur : 0,02 % de 5 V, en volts. */
    private static final double VOLTAGE_TOLERANCE_V = 1.0e-3;
    /** Erreur admise sur le courant d'une bobine : 1 µA, plus 0,1 % de sa valeur. */
    private static final double CURRENT_TOLERANCE_A = 1.0e-6;
    private static final double CURRENT_TOLERANCE_REL = 1.0e-3;

    /** En dessous, le pas est accepté quelle que soit son erreur, en secondes. */
    private static final double MIN_STEP_S = 1.0e-12;
    /** Marge sur le pas idéal : évite d'en refaire un sur deux (sans unité). */
    private static final double SAFETY = 0.9;
    private static final double MAX_GROWTH = 4.0;
    private static final double MAX_SHRINK = 0.02;
    /** Réduction du pas quand Newton ne converge pas (sans unité). */
    private static final double DIVERGENCE_SHRINK = 0.125;

    private final int nodeCount;
    private final double maxStepS;
    /** Composants dans leur état courant ; la liste est remplacée en bloc à chaque pas. */
    private List<Component> components;
    private List<VoltageSource> sources;
    /** Dérivée de l'état de chaque composant à mémoire au pas précédent, en V/s ou A/s. */
    private double[] slopes;
    private double stepS;
    private double lastChange;

    /**
     * @param nodeCount  nombre de nœuds, masse comprise
     * @param components composants, dans leur état initial
     * @param maxStepS   pas le plus long, en secondes
     */
    public AdaptiveSolver(int nodeCount, List<Component> components, double maxStepS) {
        this.nodeCount = nodeCount;
        this.maxStepS = maxStepS;
        this.stepS = maxStepS;
        this.slopes = new double[components.size()];
        setComponents(new ArrayList<>(components));
    }

    private void setComponents(List<Component> newComponents) {
        components = newComponents;
        sources = newComponents.stream().filter(VoltageSource.class::isInstance)
                .map(VoltageSource.class::cast).toList();
    }

    /** Remplace un composant, par exemple une source dont la tension change. */
    public void replace(int index, Component component) {
        List<Component> changed = new ArrayList<>(components);
        changed.set(index, component);
        slopes[index] = 0.0;
        setComponents(changed);
    }

    /**
     * Avance d'un pas.
     *
     * @param limitS durée à ne pas dépasser, en secondes
     * @param result reçoit la solution à la fin du pas
     * @return la durée du pas, en secondes
     * @throws NonConvergenceException si Newton échoue même au pas minimal ; l'état est alors inchangé
     * @throws SingularMatrixException si le circuit n'a pas de solution unique ; état inchangé aussi
     */
    public double step(double limitS, StepResult result) {
        double trialS = Math.min(Math.min(stepS, maxStepS), limitS);
        while (true) {
            result.attempts++;
            List<Component> next = new ArrayList<>(components);
            Solution solution;
            try {
                solution = MnaSolver.solve(nodeCount, next, sources, trialS, 0.0);
            } catch (NonConvergenceException tooSteep) {
                if (trialS <= MIN_STEP_S) {
                    throw tooSteep;
                }
                trialS = Math.max(MIN_STEP_S, trialS * DIVERGENCE_SHRINK);
                continue;
            }

            double[] newSlopes = slopes.clone();
            double change = 0.0;
            double error = 0.0; // en fraction de la tolérance
            for (int i = 0; i < next.size(); i++) {
                if (next.get(i) instanceof ReactiveComponent before) {
                    ReactiveComponent after = before.advance(solution, trialS);
                    next.set(i, after);
                    double delta = state(after) - state(before);
                    newSlopes[i] = delta / trialS;
                    change = Math.max(change, Math.abs(delta));
                    error = Math.max(error,
                            0.5 * trialS * Math.abs(newSlopes[i] - slopes[i]) / tolerance(after));
                }
            }
            double ideal = SAFETY / Math.sqrt(Math.max(error, 1.0e-6)); // sans unité
            if (error > 1.0 && trialS > MIN_STEP_S) {
                trialS = Math.max(MIN_STEP_S, trialS * Math.max(MAX_SHRINK, ideal));
                continue;
            }

            components = next;
            slopes = newSlopes;
            lastChange = change;
            double nextS = trialS * Math.min(MAX_GROWTH, ideal);
            // Un pas raccourci par limitS ne dit rien contre un pas plus long.
            boolean cutShort = trialS == limitS && ideal >= 1.0;
            stepS = Math.clamp(cutShort ? Math.max(nextS, stepS) : nextS, MIN_STEP_S, maxStepS);
            result.solution = solution;
            return trialS;
        }
    }

    /** Résultat d'un pas, réutilisé d'un pas à l'autre. */
    public static final class StepResult {
        private Solution solution;
        private long attempts;

        /** @return la solution à la fin du dernier pas ; {@code null} avant le premier */
        public Solution solution() {
            return solution;
        }

        /** @return le nombre de résolutions depuis le début, pas refaits compris */
        public long attempts() {
            return attempts;
        }
    }

    private static double state(ReactiveComponent component) {
        return switch (component) {
            case Capacitor capacitor -> capacitor.voltageV();
            case Inductor inductor -> inductor.currentA();
        };
    }

    private static double tolerance(ReactiveComponent component) {
        return switch (component) {
            case Capacitor capacitor -> VOLTAGE_TOLERANCE_V;
            case Inductor inductor -> CURRENT_TOLERANCE_A
                    + CURRENT_TOLERANCE_REL * Math.abs(inductor.currentA());
        };
    }

    /** @return les composants dans leur état courant, dans l'ordre de départ */
    public List<Component> components() {
        return Collections.unmodifiableList(components);
    }

    /** @return la plus grande variation d'un état pendant le dernier pas, en volts ou en ampères */
    public double lastChange() {
        return lastChange;
    }
}
