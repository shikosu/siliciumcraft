package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * Balayage en régime continu, le « .dc » de SPICE, ou un traceur de caractéristiques : une grandeur varie, on relève
 * des tensions et des courants à chaque valeur. Une deuxième grandeur donne une famille de courbes, comme I_C(V_CE)
 * pour plusieurs I_B.
 *
 * <p><b>Continuation.</b> Chaque point part de la solution du précédent. C'est ce qui montre une hystérésis : à l'aller
 * comme au retour, le circuit garde son état tant que cet état existe. Quand il disparaît, le circuit glisse vers
 * l'autre ({@link SteadyCircuit#solveSliding}). Deux contrôles empêchent Newton de tricher :
 * <ul>
 *   <li>une tension qui saute bien plus qu'au point précédent est recalculée par glissement ;</li>
 *   <li>un équilibre qui ne tiendrait pas dans la réalité ({@link SteadyCircuit#isHoldable}) aussi.</li>
 * </ul>
 *
 * <p>Un point qui ne converge pas vaut NaN : il n'est jamais inventé, et le suivant repart du dernier bon.
 */
public final class DcSweep {

    /** Plafond de courbes dans une famille, et de grandeurs relevées. */
    public static final int MAX_CURVES = 16;
    public static final int MAX_PROBES = 8;
    /** Plafond d'itérations de Newton pour tout le balayage : la suite vaut NaN. */
    public static final int MAX_ITERATIONS = 200_000;

    /** Un nœud qui bouge plus que ceci, et plus que ce multiple du mouvement précédent, a sauté. */
    private static final double JUMP_V = 0.1;
    private static final double JUMP_RATIO = 4.0;

    /**
     * Ce qu'il faut tracer.
     *
     * @param variable     grandeur en abscisse
     * @param axis         ses valeurs
     * @param roundTrip    vrai pour revenir ensuite au départ
     * @param family       grandeur qui change d'une courbe à l'autre, ou {@code null} pour une seule courbe
     * @param familyValues ses valeurs, une par courbe ; vide sans famille
     * @param probes       grandeurs relevées à chaque point
     */
    public record Request(SweepVariable variable, SweepAxis axis, boolean roundTrip, SweepVariable family,
                          List<Double> familyValues, List<Probe> probes) {

        public Request {
            familyValues = List.copyOf(familyValues);
            probes = List.copyOf(probes);
            if (familyValues.size() > MAX_CURVES || (family == null) != familyValues.isEmpty()) {
                throw new IllegalArgumentException("Famille de courbes invalide : " + familyValues);
            }
            if (probes.isEmpty() || probes.size() > MAX_PROBES) {
                throw new IllegalArgumentException("Nombre de sondes hors limites : " + probes.size());
            }
        }

        /** Une seule courbe, à l'aller seulement. */
        public Request(SweepVariable variable, SweepAxis axis, Probe... probes) {
            this(variable, axis, false, null, List.of(), List.of(probes));
        }

        public Request withRoundTrip() {
            return new Request(variable, axis, true, family, familyValues, probes);
        }

        public Request withFamily(SweepVariable newFamily, Double... values) {
            return new Request(variable, axis, roundTrip, newFamily, List.of(values), probes);
        }
    }

    /**
     * Une courbe par sonde, toutes à la même valeur de la famille.
     *
     * @param familyValue valeur de la deuxième grandeur ; NaN sans famille
     * @param x           abscisses, dans l'ordre de l'aller
     * @param forward     valeurs relevées à l'aller : {@code forward[sonde][point]}, NaN si non convergé
     * @param back        valeurs relevées au retour, aux <b>mêmes indices</b> que l'aller ; vide sans retour
     */
    public record Curve(double familyValue, double[] x, double[][] forward, double[][] back) {
    }

    /**
     * @param curves    une courbe par valeur de la famille
     * @param missing   nombre de points non convergés ou non calculés
     * @param truncated vrai si le plafond d'itérations a été atteint
     */
    public record Result(List<Curve> curves, int missing, boolean truncated) {
    }

    /** Levée par le compteur d'itérations, et rattrapée par {@link #run}. */
    private static final class BudgetSpentException extends RuntimeException {
        BudgetSpentException() {
            super(null, null, false, false); // jamais montrée : pas de pile à relever
        }
    }

    private final Request request;
    private final SteadyCircuit circuit;
    private final Runnable beforeIteration;
    private final DoubleConsumer progress;
    private int iterations;
    private int missing;
    private boolean truncated;

    private DcSweep(int nodeCount, List<Component> components, Request request, Runnable beforeIteration,
                    DoubleConsumer progress) {
        this.request = request;
        this.progress = progress;
        this.circuit = new SteadyCircuit(nodeCount, components);
        this.beforeIteration = () -> {
            beforeIteration.run();
            if (iterations++ >= MAX_ITERATIONS) {
                throw new BudgetSpentException();
            }
        };
    }

    /** Balaye un circuit, sans rien pour l'interrompre. */
    public static Result run(Circuit circuit, Request request) {
        return run(circuit.nodeCount(), circuit.components(), request, MnaSolver.UNWATCHED);
    }

    /**
     * @param nodeCount       nombre de nœuds, masse comprise
     * @param components      composants du circuit ; un relais part de son état présent
     * @param beforeIteration appelé avant chaque itération de Newton ; s'il lève une exception, le balayage est
     *                        abandonné
     * @throws SingularMatrixException  si le câblage est en cause : nœud flottant, sources en court-circuit
     * @throws IllegalArgumentException si une grandeur ou une sonde ne correspond pas au circuit
     */
    public static Result run(int nodeCount, List<Component> components, Request request, Runnable beforeIteration) {
        return run(nodeCount, components, request, beforeIteration, share -> { });
    }

    /**
     * Comme {@link #run(int, List, Request, Runnable)}, en suivant l'avancement.
     *
     * @param progress reçoit après chaque point la part du travail faite, de 0 à 1
     */
    public static Result run(int nodeCount, List<Component> components, Request request, Runnable beforeIteration,
                             DoubleConsumer progress) {
        // Sur les composants d'origine : un condensateur, devenu résistance, passerait pour une résistance.
        request.variable.set(new ArrayList<>(components), request.axis.from());
        if (request.family != null) {
            request.family.set(new ArrayList<>(components), request.familyValues.getFirst());
        }
        for (Probe probe : request.probes) {
            if (probe instanceof Probe.Current current) {
                current.source(components);
            }
        }
        return new DcSweep(nodeCount, components, request, beforeIteration, progress).run();
    }

    private Result run() {
        List<Curve> curves = new ArrayList<>();
        List<Double> families = request.family == null ? List.of(Double.NaN) : request.familyValues;
        double[] x = request.axis.values();
        Trail start = new Trail(null, 0.0);
        double total = (double) families.size() * x.length * (request.roundTrip ? 2 : 1);
        int done = 0;
        for (double familyValue : families) {
            if (request.family != null) {
                request.family.set(circuit.components(), familyValue);
            }
            double[][] forward = blank(x.length);
            double[][] back = request.roundTrip ? blank(x.length) : new double[0][];
            Trail trail = advance(start, x, 0, forward);
            progress.accept(++done / total);
            start = trail;
            SteadyCircuit atStart = circuit.copy();
            for (int i = 1; i < x.length; i++) {
                trail = advance(trail, x, i, forward);
                progress.accept(++done / total);
            }
            if (request.roundTrip) {
                for (int i = x.length - 1; i >= 0; i--) {
                    trail = advance(trail, x, i, back);
                    progress.accept(++done / total);
                }
            }
            circuit.restore(atStart); // la courbe suivante repart du même bout, dans le même état
            curves.add(new Curve(familyValue, x.clone(), forward, back));
        }
        return new Result(List.copyOf(curves), missing, truncated);
    }

    private double[][] blank(int points) {
        double[][] values = new double[request.probes.size()][points];
        for (double[] line : values) {
            Arrays.fill(line, Double.NaN);
        }
        return values;
    }

    /**
     * Dernier bon point.
     *
     * @param solution sa solution, ou {@code null} avant le premier
     * @param moveV    plus grand mouvement d'un nœud pour y arriver, en volts
     */
    private record Trail(Solution solution, double moveV) {
    }

    /** Calcule un point et le range dans {@code values}. @return le dernier bon point */
    private Trail advance(Trail from, double[] x, int i, double[][] values) {
        SteadyCircuit saved = circuit.copy();
        try {
            if (truncated) {
                throw new BudgetSpentException();
            }
            Trail reached = solve(from, x[i]);
            for (int k = 0; k < values.length; k++) {
                values[k][i] = request.probes.get(k).read(reached.solution, circuit.components());
            }
            return reached;
        } catch (BudgetSpentException spent) {
            truncated = true;
        } catch (NonConvergenceException | RestPointException noAnswer) {
            // Point laissé à NaN.
        } catch (SingularMatrixException failure) {
            if (failure.kind() != SingularMatrixException.Kind.NUMERICAL) {
                throw failure;
            }
        }
        missing++;
        circuit.restore(saved);
        return from;
    }

    private Trail solve(Trail from, double value) {
        SteadyCircuit before = circuit.copy();
        request.variable.set(circuit.components(), value);
        Solution solution = circuit.solve(from.solution, beforeIteration);
        double moveV = distanceV(from.solution, solution);
        boolean jumped = from.solution != null && moveV > JUMP_V + JUMP_RATIO * from.moveV;
        if (jumped || !circuit.isHoldable()) {
            circuit.restore(before);
            request.variable.set(circuit.components(), value);
            solution = circuit.solveSliding(from.solution, beforeIteration);
            moveV = distanceV(from.solution, solution);
            if (!circuit.isHoldable()) {
                throw new RestPointException(RestPointException.Kind.UNSTABLE, Double.NaN);
            }
        }
        return new Trail(solution, moveV);
    }

    private static double distanceV(Solution from, Solution to) {
        if (from == null) {
            return 0.0;
        }
        double distance = 0.0;
        for (Map.Entry<Node, Double> entry : to.nodeVoltagesV().entrySet()) {
            distance = Math.max(distance, Math.abs(entry.getValue() - from.voltage(entry.getKey())));
        }
        return distance;
    }
}
