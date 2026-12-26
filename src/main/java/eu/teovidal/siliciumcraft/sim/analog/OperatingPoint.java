package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Point de repos d'un circuit : l'état où il reste quand ses sources ne varient plus. C'est autour de lui que
 * {@link SmallSignalAnalysis} remplace chaque composant par sa tangente.
 *
 * <p>Il est cherché en trois temps (décision D170) :
 * <ol>
 *   <li>{@link Settling} laisse le circuit se poser, en partant de son état présent ;</li>
 *   <li>{@link SteadyCircuit} résout exactement le régime continu à cet endroit : condensateurs ouverts, bobines en
 *       court-circuit ;</li>
 *   <li>{@link NaturalModes} vérifie que cet équilibre tient. S'il ne tient pas, une bascule reçoit une petite
 *       pichenette, puis se pose d'un côté ; un oscillateur est refusé, avec sa fréquence.</li>
 * </ol>
 *
 * <p>Ce qui évolue lentement est figé dans l'état reçu : la température d'un tube ou d'un régulateur. L'armature d'un
 * relais, elle, va là où sa bobine l'envoie. Une source variable garde sa valeur de t = 0, comme dans SPICE : la
 * valeur moyenne d'un sinus, le niveau bas d'un créneau.
 *
 * @param nodeCount     nombre de nœuds, masse comprise
 * @param components    composants dans leur ordre de départ, à l'équilibre et linéarisés à cet endroit
 * @param solution      tensions et courants au repos
 * @param modes         pôles λ du circuit, en radians par seconde ; tous s'éteignent
 * @param severalStates vrai si le circuit a au moins un autre équilibre : une bascule, un trigger de Schmitt. Le point
 *                      retenu est celui qu'il rejoint depuis l'état reçu
 */
public record OperatingPoint(int nodeCount, List<Component> components, Solution solution, List<Complex> modes,
                             boolean severalStates) {

    /** Deux solutions plus écartées que ceci sur un nœud sont deux états différents, en volts. */
    private static final double DISTINCT_V = 1.0e-2;
    /** Pichenette donnée à chaque état d'une bascule en équilibre, en volts ou en ampères. */
    private static final double NUDGE_V = 1.0e-3;
    private static final double NUDGE_A = 1.0e-7;
    /** Suite de fractions toutes différentes : deux moitiés symétriques ne sont pas poussées de la même façon. */
    private static final double GOLDEN_RATIO = 0.6180339887498949;
    /** Premier pas après la pichenette, en fraction du temps que met le circuit à s'éloigner (sans unité). */
    private static final double ESCAPE_STEP = 0.1;

    public OperatingPoint {
        components = List.copyOf(components);
        modes = List.copyOf(modes);
    }

    /** Point de repos d'un circuit que l'on met sous tension, condensateurs dans l'état du circuit. */
    public static OperatingPoint of(Circuit circuit) {
        return of(circuit.nodeCount(), circuit.components(), MnaSolver.UNWATCHED);
    }

    /**
     * @param nodeCount       nombre de nœuds, masse comprise
     * @param components      composants dans leur état présent, par exemple {@link AdaptiveSolver#components()} :
     *                        c'est lui qui choisit entre les deux états d'une bascule
     * @param beforeIteration appelé avant chaque résolution ; s'il lève une exception, le calcul est abandonné
     * @throws RestPointException      si le circuit oscille, ou si aucun équilibre ne tient
     * @throws SingularMatrixException si le circuit n'a pas de solution unique
     * @throws NonConvergenceException si le calcul ne converge pas
     */
    public static OperatingPoint of(int nodeCount, List<Component> components, Runnable beforeIteration) {
        Settling settling = new Settling(nodeCount, beforeIteration);
        OperatingPoint point = solve(nodeCount, settling.run(components, Settling.FIRST_STEP_S, false),
                beforeIteration);
        List<Complex> growing = NaturalModes.growing(point.modes);
        if (tipsOver(growing)) {
            double fastest = growing.stream().mapToDouble(Complex::re).max().orElseThrow();
            point = solve(nodeCount, settling.run(nudged(point.components), ESCAPE_STEP / fastest, true),
                    beforeIteration).withSeveralStates();
            growing = NaturalModes.growing(point.modes);
        }
        if (!growing.isEmpty()) {
            Optional<Complex> wave = growing.stream().filter(NaturalModes::oscillates).findFirst();
            if (wave.isPresent() || !tipsOver(growing)) {
                throw new RestPointException(RestPointException.Kind.OSCILLATES,
                        wave.map(mode -> Math.abs(mode.im()) / (2.0 * Math.PI)).orElse(Double.NaN));
            }
            throw new RestPointException(RestPointException.Kind.UNSTABLE, Double.NaN);
        }
        return point.severalStates || !hasAnotherState(point, components, beforeIteration) ? point
                : point.withSeveralStates();
    }

    private static OperatingPoint solve(int nodeCount, Optional<Settling.Settled> settled,
                                        Runnable beforeIteration) {
        Settling.Settled near = settled.orElseThrow(
                () -> new RestPointException(RestPointException.Kind.OSCILLATES, Double.NaN));
        SteadyCircuit steady = new SteadyCircuit(nodeCount, near.components());
        Solution solution = steady.solve(near.solution(), beforeIteration);
        List<Component> rest = steady.settled(solution);
        return new OperatingPoint(nodeCount, rest, solution,
                NaturalModes.of(nodeCount, rest, beforeIteration), false);
    }

    private OperatingPoint withSeveralStates() {
        return new OperatingPoint(nodeCount, components, solution, modes, true);
    }

    /**
     * Un nombre impair de modes qui grandissent sans osciller : l'équilibre du milieu d'une bascule. Un nombre pair
     * est la marque d'un oscillateur à relaxation, qui ne se posera nulle part.
     */
    private static boolean tipsOver(List<Complex> growing) {
        return growing.size() % 2 == 1 && growing.stream().noneMatch(NaturalModes::oscillates);
    }

    private static List<Component> nudged(List<Component> components) {
        List<Component> nudged = new ArrayList<>(components);
        for (int i = 0; i < nudged.size(); i++) {
            if (nudged.get(i) instanceof ReactiveComponent component) {
                double push = (component instanceof Capacitor ? NUDGE_V : NUDGE_A) * ((i + 1) * GOLDEN_RATIO % 1.0);
                nudged.set(i, component.withState(component.state() + push));
            }
        }
        return nudged;
    }

    /**
     * Cherche un second équilibre en partant du circuit « retourné » : chaque nœud haut placé bas, et inversement. Un
     * échec ne prouve rien, mais les bascules courantes se trouvent ainsi.
     */
    private static boolean hasAnotherState(OperatingPoint point, List<Component> components,
                                           Runnable beforeIteration) {
        if (components.stream().noneMatch(NonlinearComponent.class::isInstance)) {
            return false;
        }
        double low = 0.0;
        double high = 0.0;
        for (double volts : point.solution.nodeVoltagesV().values()) {
            low = Math.min(low, volts);
            high = Math.max(high, volts);
        }
        double sum = low + high;
        Map<Node, Double> flipped = new HashMap<>();
        point.solution.nodeVoltagesV().forEach((node, volts) -> flipped.put(node, node.isGround() ? 0.0 : sum - volts));
        try {
            Solution other = new SteadyCircuit(point.nodeCount, components)
                    .solveSliding(new Solution(flipped, Map.of()), beforeIteration);
            return point.solution.nodeVoltagesV().entrySet().stream()
                    .anyMatch(entry -> Math.abs(other.voltage(entry.getKey()) - entry.getValue()) > DISTINCT_V);
        } catch (NonConvergenceException | SingularMatrixException | RestPointException noAnswer) {
            return false;
        }
    }
}
