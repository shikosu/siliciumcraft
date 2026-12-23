package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Solveur transitoire du second ordre, qui choisit lui-même son pas : long quand rien ne bouge, court
 * sur les fronts. Un circuit au repos coûte un seul pas, une charge RC complète une centaine.
 *
 * <p><b>Méthode SDIRK2</b> (Runge-Kutta implicite en deux étapes). x est la tension d'un condensateur ou
 * le courant d'une bobine, k sa dérivée, h le pas et d = 1 − 1/√2 :
 *
 * <pre>
 *   étape 1 : x₁   = x_n + d·h·k₁                      à l'instant t + d·h
 *   étape 2 : x_n+1 = x_n + (1 − d)·h·k₁ + d·h·k₂       à l'instant t + h
 * </pre>
 *
 * Chaque étape est donc un pas d'Euler implicite de durée d·h, qui part d'un état connu : les modèles
 * compagnons des composants servent tels quels. La méthode est L-stable (comme Euler implicite, elle
 * n'oscille pas après un front, contrairement aux trapèzes), mais elle n'amortit presque pas un vrai
 * oscillateur : un circuit LC perd (d·ω·h)⁴/2 de son amplitude par pas, au lieu de (ω·h)²/2.
 *
 * <p><b>Choix du pas</b> : d·h·|k₂ − k₁| ≈ 0,2·h²·x'' est l'erreur d'une méthode du premier ordre qui
 * ferait le même pas. C'est une estimation pessimiste, puisque le résultat gardé est du second ordre.
 * Trop grande, le pas est refait plus court ; sinon le suivant s'allonge.
 */
public final class AdaptiveSolver {

    /** d, durée de chaque étape en fraction du pas : la valeur qui donne l'ordre 2 et la L-stabilité. */
    private static final double STAGE = 1.0 - Math.sqrt(0.5);

    /**
     * Écart admis entre les deux ordres, en fraction de l'état : 0,2 %, soit une trentaine de pas par
     * période d'une sinusoïde.
     */
    private static final double TOLERANCE_REL = 2.0e-3;
    /** Plus une part fixe, sans laquelle un état nul exigerait un pas nul : 50 µV ou 1 µA. */
    private static final double TOLERANCE_V = 5.0e-5;
    private static final double TOLERANCE_A = 1.0e-6;

    /** En dessous, le pas est accepté quelle que soit son erreur, en secondes. */
    private static final double MIN_STEP_S = 1.0e-12;
    /** Marge sur le pas idéal : évite d'en refaire un sur deux (sans unité). */
    private static final double SAFETY = 0.9;
    private static final double MAX_GROWTH = 4.0;
    private static final double MAX_SHRINK = 0.02;
    /** Réduction du pas quand le calcul échoue (sans unité). */
    private static final double FAILURE_SHRINK = 0.02;

    private final int nodeCount;
    private final double maxStepS;
    /** Composants dans leur état courant ; la liste est remplacée en bloc à chaque pas. */
    private List<Component> components;
    private List<VoltageSource> sources;
    private double stepS;
    private double timeS;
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
        setComponents(changed);
    }

    /** Résultat d'un pas, réutilisé d'un pas à l'autre. */
    public static final class StepResult {

        /** Part du pas que représente chacune des deux solutions, pour intégrer une puissance. */
        public static final double MIDDLE_WEIGHT = 1.0 - STAGE;
        public static final double END_WEIGHT = STAGE;

        private Solution middle;
        private Solution solution;
        private long attempts;

        /**
         * Entre les deux instants, l'intégrale d'une grandeur vaut h·(MIDDLE_WEIGHT·milieu +
         * END_WEIGHT·fin) : avec ces poids, la charge d'un condensateur est exactement conservée.
         *
         * @return la solution de l'étape 1
         */
        public Solution middle() {
            return middle;
        }

        /** @return la solution à la fin du dernier pas ; {@code null} avant le premier */
        public Solution solution() {
            return solution;
        }

        /** @return le nombre de résolutions depuis le début, pas refaits compris */
        public long attempts() {
            return attempts;
        }
    }

    /**
     * Avance d'un pas.
     *
     * @param limitS durée à ne pas dépasser, en secondes
     * @param result reçoit les solutions du pas
     * @return la durée du pas, en secondes
     * @throws NonConvergenceException si Newton échoue même au pas minimal ; l'état est alors inchangé
     * @throws SingularMatrixException si le circuit n'a pas de solution unique ; état inchangé aussi
     */
    public double step(double limitS, StepResult result) {
        double trialS = Math.min(Math.min(stepS, maxStepS), limitS);
        while (true) {
            Attempt attempt;
            try {
                attempt = attempt(trialS, result);
            } catch (NonConvergenceException | SingularMatrixException failure) {
                if (trialS <= MIN_STEP_S || isWiringFault(failure)) {
                    throw failure;
                }
                trialS = Math.max(MIN_STEP_S, trialS * FAILURE_SHRINK);
                continue;
            }
            double ideal = SAFETY / Math.sqrt(Math.max(attempt.error, 1.0e-6)); // sans unité
            if (attempt.error > 1.0 && trialS > MIN_STEP_S) {
                trialS = Math.max(MIN_STEP_S, trialS * Math.max(MAX_SHRINK, ideal));
                continue;
            }

            components = attempt.components;
            timeS += trialS;
            lastChange = attempt.change;
            result.middle = attempt.middle;
            result.solution = attempt.end;
            double nextS = trialS * Math.min(MAX_GROWTH, ideal);
            // Un pas raccourci par limitS ne dit rien contre un pas plus long.
            boolean cutShort = trialS == limitS && ideal >= 1.0;
            stepS = Math.clamp(cutShort ? Math.max(nextS, stepS) : nextS, MIN_STEP_S, maxStepS);
            return trialS;
        }
    }

    private static boolean isWiringFault(RuntimeException failure) {
        return failure instanceof SingularMatrixException singular
                && singular.kind() != SingularMatrixException.Kind.NUMERICAL;
    }

    /**
     * Un pas calculé, pas encore accepté.
     *
     * @param change plus grande variation d'un état, en volts ou en ampères
     * @param error  erreur estimée, en fraction de la tolérance
     */
    private record Attempt(List<Component> components, Solution middle, Solution end, double change,
                           double error) {
    }

    private Attempt attempt(double h, StepResult result) {
        double stageS = STAGE * h;
        double[] firstSlope = new double[components.size()];

        List<Component> next = new ArrayList<>(components);
        Solution middle = solve(next, stageS, h, timeS + stageS, result);
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i) instanceof ReactiveComponent start) {
                firstSlope[i] = (start.advance(middle, stageS).state() - start.state()) / stageS;
                next.set(i, start.withState(start.state() + (h - stageS) * firstSlope[i]));
            }
        }

        Solution end = solve(next, stageS, h, timeS + h, result);
        double change = 0.0;
        double error = 0.0;
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i) instanceof ReactiveComponent start) {
                ReactiveComponent after = start.advance(end, stageS);
                next.set(i, after);
                double before = ((ReactiveComponent) components.get(i)).state();
                double secondSlope = (after.state() - start.state()) / stageS;
                change = Math.max(change, Math.abs(after.state() - before));
                error = Math.max(error, stageS * Math.abs(secondSlope - firstSlope[i])
                        / tolerance(after, before));
            }
        }
        return new Attempt(next, middle, end, change, error);
    }

    /**
     * Résout une étape. Raccourcir le pas ne sert à rien contre une boucle sans mémoire, par exemple
     * deux transistors qui se commandent l'un l'autre : au pas minimal, on suit donc le basculement
     * comme le font les capacités parasites d'un vrai montage.
     */
    private Solution solve(List<Component> stage, double stageS, double h, double atS, StepResult result) {
        result.attempts++;
        try {
            return MnaSolver.solve(nodeCount, stage, sources, stageS, atS);
        } catch (NonConvergenceException cycling) {
            if (h > MIN_STEP_S) {
                throw cycling;
            }
            Solution start = result.solution == null ? MnaSolver.unpowered(nodeCount) : result.solution;
            return MnaSolver.solveByPowerUp(nodeCount, stage, sources, stageS, atS, start);
        }
    }

    private static double tolerance(ReactiveComponent component, double before) {
        double floor = switch (component) {
            case Capacitor capacitor -> TOLERANCE_V;
            case Inductor inductor -> TOLERANCE_A;
            case Relay relay -> TOLERANCE_A;
            case Transformer transformer -> TOLERANCE_A;
        };
        return floor + TOLERANCE_REL * Math.max(Math.abs(component.state()), Math.abs(before));
    }

    /** @return les composants dans leur état courant, dans l'ordre de départ */
    public List<Component> components() {
        return Collections.unmodifiableList(components);
    }

    /** @return l'instant atteint, en secondes : c'est lui que lisent les sources variables */
    public double timeS() {
        return timeS;
    }

    /** @return la plus grande variation d'un état pendant le dernier pas, en volts ou en ampères */
    public double lastChange() {
        return lastChange;
    }
}
