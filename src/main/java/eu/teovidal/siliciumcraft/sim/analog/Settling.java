package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Laisse un circuit se poser : à partir de son état présent, sources figées à leur valeur de t = 0, il avance dans le
 * temps jusqu'à ce que plus rien ne bouge. C'est ainsi qu'une bascule choisit un de ses deux états, et qu'un
 * multivibrateur se trahit : résoudre directement le régime continu lui trouve un équilibre où il ne s'arrête jamais.
 *
 * <p>La méthode est Euler implicite, volontairement grossière : un pas peut changer un état de 20 %. Elle amortit une
 * résonance en une centaine de pas, quel que soit son facteur de qualité, alors qu'une oscillation entretenue par des
 * basculements y survit. Le pas quadruple tant que rien ne bouge : un circuit au repos a fini en une quarantaine de
 * pas, même s'il contient des constantes de temps de plusieurs années. S'il oscille, le pas reste sous sa période et
 * n'atteint jamais {@link #END_STEP_S}.
 */
final class Settling {

    /** Premier pas, en secondes ; {@link #END_STEP_S} dépasse la fuite de 1 TΩ sur 1 F. */
    static final double FIRST_STEP_S = 1.0e-9;
    private static final double END_STEP_S = 1.0e13;
    private static final double MIN_STEP_S = 1.0e-14;
    /** Plafond de pas calculés, ratés compris : une vingtaine de périodes d'un multivibrateur. */
    private static final int MAX_STEPS = 3_000;

    /** Variation admise d'un état en un pas : une fraction de sa valeur, plus une part fixe. */
    private static final double CHANGE_REL = 0.2;
    private static final double CHANGE_V = 2.0e-2;
    private static final double CHANGE_A = 1.0e-5;
    /** Part de cette variation sous laquelle le pas s'allonge, puis facteurs d'allongement et de réduction. */
    private static final double QUIET = 0.3;
    private static final double GROWTH = 4.0;
    private static final double SHRINK = 0.1;
    private static final double SAFETY = 0.8;

    /** Écart depuis le départ, en part de la variation admise, qui prouve qu'un équilibre instable est quitté. */
    private static final double ESCAPED = 0.5;

    private final int nodeCount;
    private final Runnable beforeIteration;

    /** Un circuit posé : ses composants dans leur état final, dans l'ordre de départ, et ses tensions. */
    record Settled(List<Component> components, Solution solution) {
    }

    Settling(int nodeCount, Runnable beforeIteration) {
        this.nodeCount = nodeCount;
        this.beforeIteration = beforeIteration;
    }

    /**
     * @param start      composants dans leur état présent
     * @param firstStepS premier pas, en secondes
     * @param escaping   garde ce pas tant que le circuit n'a pas nettement quitté son départ. Un grand pas d'Euler
     *                   implicite ramène vers un équilibre instable ; un pas court s'en éloigne, comme la réalité
     * @return le circuit posé ; vide s'il bouge encore après {@link #MAX_STEPS} pas
     * @throws SingularMatrixException si le câblage est en cause
     * @throws NonConvergenceException si même un pas minuscule n'a pas de solution
     */
    Optional<Settled> run(List<Component> start, double firstStepS, boolean escaping) {
        List<Component> components = new ArrayList<>(start);
        for (int i = 0; i < start.size(); i++) {
            if (start.get(i) instanceof Capacitor capacitor) {
                components.addAll(capacitor.steady()); // sa fuite, seul chemin d'un nœud entre deux condensateurs
            } else if (start.get(i) instanceof Inductor inductor) {
                components.set(i, inductor.withSteadyResistance());
            }
        }
        List<VoltageSource> sources = SteadyCircuit.sourcesOf(components);
        Solution reached = null;
        boolean held = escaping;
        double h = firstStepS;
        for (int step = 0; step < MAX_STEPS; step++) {
            List<Component> next = new ArrayList<>(components);
            Solution solution;
            try {
                solution = solve(next, sources, h, reached);
            } catch (NonConvergenceException | SingularMatrixException failure) {
                if (h <= MIN_STEP_S || failure instanceof SingularMatrixException singular
                        && singular.kind() != SingularMatrixException.Kind.NUMERICAL) {
                    throw failure;
                }
                h = Math.max(MIN_STEP_S, h * SHRINK);
                continue;
            }
            double change = 0.0;
            double distance = 0.0;
            boolean flipped = false;
            for (int i = 0; i < start.size(); i++) {
                if (next.get(i) instanceof ReactiveComponent before) {
                    ReactiveComponent after = before.advance(solution, h);
                    change = Math.max(change, changeOf(before, after));
                    distance = Math.max(distance, changeOf((ReactiveComponent) start.get(i), after));
                    if (after instanceof Relay relay) {
                        after = relay.armatureAtRest();
                        flipped |= ((Relay) after).contact() != relay.contact();
                    }
                    next.set(i, after);
                }
            }
            if (change > 1.0 && h > MIN_STEP_S) {
                h = Math.max(MIN_STEP_S, h * Math.max(SHRINK, SAFETY / change));
                continue;
            }
            components = next;
            reached = solution;
            held &= distance < ESCAPED;
            if (h >= END_STEP_S && change < QUIET && !flipped) {
                return Optional.of(new Settled(settled(start, components), solution));
            }
            if (change < QUIET && !held) {
                h *= GROWTH;
            }
        }
        return Optional.empty();
    }

    /** Rend aux bobines leur propre résistance. */
    private static List<Component> settled(List<Component> start, List<Component> components) {
        List<Component> settled = new ArrayList<>(components.subList(0, start.size()));
        for (int i = 0; i < settled.size(); i++) {
            if (settled.get(i) instanceof Inductor inductor) {
                settled.set(i, ((Inductor) start.get(i)).withState(inductor.state()));
            }
        }
        return settled;
    }

    private Solution solve(List<Component> next, List<VoltageSource> sources, double h, Solution reached) {
        List<Component> untouched = List.copyOf(next);
        try {
            return MnaSolver.solve(nodeCount, next, sources, h, 0.0, beforeIteration);
        } catch (NonConvergenceException cycling) {
            if (h > MIN_STEP_S) {
                throw cycling;
            }
            for (int i = 0; i < next.size(); i++) {
                next.set(i, untouched.get(i));
            }
            return MnaSolver.solveByPowerUp(nodeCount, next, sources, h, 0.0,
                    reached == null ? MnaSolver.unpowered(nodeCount) : reached, beforeIteration);
        }
    }

    /** @return la variation d'un état, en part de la variation admise */
    private static double changeOf(ReactiveComponent before, ReactiveComponent after) {
        double floor = before instanceof Capacitor ? CHANGE_V : CHANGE_A;
        double size = Math.max(Math.abs(before.state()), Math.abs(after.state()));
        return Math.abs(after.state() - before.state()) / (floor + CHANGE_REL * size);
    }
}
