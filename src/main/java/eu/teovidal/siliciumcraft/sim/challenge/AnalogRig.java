package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.DcSweep;
import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.Probe;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.ReactiveComponent;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.RestPointException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.SmallSignalAnalysis;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.Stress;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.SweepAxis;
import eu.teovidal.siliciumcraft.sim.analog.SweepVariable;
import eu.teovidal.siliciumcraft.sim.analog.Transformer;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;

/**
 * Circuit électronique branché au banc : la vraie carte du joueur, dont le banc remplace l'alimentation, l'entrée
 * et la charge par les siennes.
 *
 * <pre>
 *   alimentation réglable ──► VCC (et VEE)
 *   générateur, 0 Ω ────────► IN │ circuit du joueur │ OUT ──► charge ──► masse
 * </pre>
 */
final class AnalogRig {

    /** Travail permis à un essai : cinq secondes de la machine de mesure (Core i5-14400F, Java 21). */
    static final long MAX_WORK_NS = 5_000_000_000L;

    /*
     * Prix d'une itération de Newton, en nanosecondes : le modèle mesuré pour le banc des modules audio, avec un
     * seul prix, moyen, pour tous les composants. n est le nombre de lignes de la matrice.
     */
    private static final double ITERATION_NS = 700.0;
    private static final double ROW_NS = 110.0;
    private static final double ELIMINATION_NS = 0.06;
    private static final double COMPONENT_NS = 150.0;

    /** Première fenêtre de la mesure de charge thermique, en secondes ; les suivantes doublent. */
    private static final double FIRST_HEAT_WINDOW_S = 1.0e-3;
    /** Durée pendant laquelle on prolonge la charge d'un essai, en secondes : sept constantes de temps thermiques. */
    private static final double ENDURANCE_S = 100.0;
    /** Précision des essais transitoires : deux fois plus de pas que sur une carte en service. */
    private static final double TRANSIENT_TOLERANCE = 0.25;

    /**
     * Conditions d'un essai.
     *
     * @param supplyV VCC, en volts ; VEE vaut l'opposé
     * @param input   signal du générateur ; sans effet si le circuit n'a pas d'entrée
     * @param load    charge de la sortie
     * @param text    ces conditions, pour le message d'échec : repères, nombres et unités seulement
     */
    record Conditions(double supplyV, Waveform input, Load load, String text) {

        static Conditions of(double supplyV, Load load, String text) {
            return new Conditions(supplyV, new Waveform.Constant(0.0), load, text);
        }

        Conditions with(Waveform newInput) {
            return new Conditions(supplyV, newInput, load, text);
        }
    }

    /** Charge branchée entre la sortie et la masse. */
    sealed interface Load {
        /** Résistance, en ohms. */
        record Ohms(double ohms) implements Load {
        }

        /** Courant constant tiré de la sortie, en ampères. */
        record Amps(double amps) implements Load {
        }

        default Component on(Node output) {
            return switch (this) {
                case Ohms load -> new Resistor(output, Node.GROUND, load.ohms());
                case Amps load -> new CurrentSource(output, Node.GROUND, load.amps());
            };
        }
    }

    /**
     * Enregistrement d'un essai transitoire.
     *
     * @param timeS   dates, en secondes
     * @param outputV tension de sortie, en volts
     * @param energyJ énergie fournie par les alimentations depuis le début, en joules
     * @param storedJ énergie rangée à cette date dans les condensateurs et les bobines du circuit, en joules
     */
    record Trace(double[] timeS, double[] outputV, double[] energyJ, double[] storedJ) {
    }

    /**
     * Sortie du circuit quand l'entrée monte, puis redescend, lentement.
     *
     * @param inputV     tensions d'entrée, croissantes, en volts
     * @param upV        sortie à chacune d'elles pendant la montée, en volts
     * @param downV      sortie à chacune d'elles pendant la descente, en volts
     * @param peakPowerW plus grande puissance fournie par les alimentations en chemin, en watts
     */
    record Transfer(double[] inputV, double[] upV, double[] downV, double peakPowerW) {
    }

    private final BoardCircuit board;
    private final Node output;
    /** Nœud d'entrée ; {@code null} si le défi n'en a pas. */
    private final Node input;
    /** Indice du générateur dans la liste donnée au solveur ; la charge est juste avant. */
    private final int generatorIndex;
    private final long iterationNs;
    private final long maxWorkNs;
    private long spentNs;

    AnalogRig(BoardCircuit board, long maxWorkNs) {
        this.board = board;
        this.output = board.outputs().get(AnalogSpec.OUTPUT);
        List<Component> components = board.circuit().components();
        Integer inputIndex = board.inputs().get(AnalogSpec.INPUT);
        this.input = inputIndex == null ? null : ((Resistor) components.get(inputIndex)).a();
        this.generatorIndex = components.size() + 1;
        this.maxWorkNs = maxWorkNs;
        double rows = board.circuit().nodeCount() + board.circuit().voltageSources().size();
        this.iterationNs = Math.round(ITERATION_NS + ROW_NS * rows + ELIMINATION_NS * rows * rows * rows
                + COMPONENT_NS * components.size());
    }

    private void spendIteration() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Essai interrompu");
        }
        spentNs += iterationNs;
        if (spentNs > maxWorkNs) {
            throw new ChallengeException(ChallengeFailure.Rule.OVERWORKED, "");
        }
    }

    /** @return la carte dans ces conditions, à la mise sous tension */
    private List<Component> components(Conditions conditions) {
        List<Component> components = new ArrayList<>(board.circuit().components());
        for (BoardCircuit.Rail rail : board.rails()) {
            components.set(rail.index(), new VoltageSource(rail.node(), Node.GROUND, railV(rail, conditions)));
        }
        components.add(conditions.load().on(output));
        if (input != null) {
            components.add(new VoltageSource(input, Node.GROUND, conditions.input()));
        }
        return components;
    }

    private static double railV(BoardCircuit.Rail rail, Conditions conditions) {
        return rail.negative() ? -conditions.supplyV() : conditions.supplyV();
    }

    private int nodeCount() {
        return board.circuit().nodeCount();
    }

    // ---- Repos ----------------------------------------------------------------------------------

    /** @return le point de repos du circuit, où aucun composant ne grille */
    OperatingPoint rest(Conditions conditions) {
        try {
            OperatingPoint rest = OperatingPoint.of(nodeCount(), components(conditions), this::spendIteration);
            requireSurvival(rest, conditions);
            return rest;
        } catch (RestPointException | SingularMatrixException | NonConvergenceException failure) {
            throw new ChallengeException(ChallengeFailure.Rule.NO_REST_POINT, conditions.text());
        }
    }

    private void requireSurvival(OperatingPoint rest, Conditions conditions) {
        for (int i = 0; i < board.origins().size(); i++) {
            Stress stress = rest.components().get(i).stress(rest.solution());
            if (board.ratings().get(i).isDestroyedBy(stress)) {
                throw burnt(i, board.ratings().get(i).worst(stress), conditions);
            }
        }
    }

    private ChallengeException burnt(int index, Ratings.Excess excess, Conditions conditions) {
        return new ChallengeException(new ChallengeFailure.Burnt(board.origins().get(index).ref(),
                conditions.text(), excess.value(), excess.limit(), excess.quantity().unit()));
    }

    double outputV(OperatingPoint rest) {
        return rest.solution().voltage(output);
    }

    /** @return puissance fournie par les alimentations, en watts */
    double supplyPowerW(OperatingPoint rest) {
        return supplyPowerW(rest.components(), rest.solution());
    }

    private double supplyPowerW(List<Component> components, Solution solution) {
        double totalW = 0.0;
        for (BoardCircuit.Rail rail : board.rails()) {
            totalW += BoardSupply.railPowerW(components.get(rail.index()), solution);
        }
        return totalW;
    }

    // ---- Réponse en fréquence et caractéristique ---------------------------------------------------

    /** @return l'analyse en petits signaux de l'entrée vers la sortie, autour de ce repos */
    SmallSignalAnalysis smallSignals(OperatingPoint rest) {
        return new SmallSignalAnalysis(rest, generatorIndex, this::spendIteration);
    }

    Probe outputProbe() {
        return new Probe.Voltage(output);
    }

    /** Fait monter l'entrée, puis la fait redescendre, en laissant à chaque fois le circuit se poser. */
    Transfer inputSweep(Conditions conditions, SweepAxis axis) {
        List<Probe> probes = new ArrayList<>(List.of(outputProbe()));
        board.rails().forEach(rail -> probes.add(new Probe.Current(rail.index())));
        try {
            DcSweep.Request request = new DcSweep.Request(SweepVariable.source(generatorIndex), axis,
                    probes.toArray(Probe[]::new));
            DcSweep.Result result = DcSweep.run(nodeCount(), components(conditions), request.withRoundTrip(),
                    this::spendIteration);
            if (result.missing() > 0) {
                throw new ChallengeException(ChallengeFailure.Rule.NO_REST_POINT, conditions.text());
            }
            DcSweep.Curve curve = result.curves().getFirst();
            return new Transfer(curve.x(), curve.forward()[0], curve.back()[0],
                    Math.max(peakPowerW(curve.forward(), conditions), peakPowerW(curve.back(), conditions)));
        } catch (SingularMatrixException failure) {
            throw new ChallengeException(ChallengeFailure.Rule.NO_REST_POINT, conditions.text());
        }
    }

    /** @param readings relevés d'un balayage : la sortie, puis le courant de chaque rail, compté entrant */
    private double peakPowerW(double[][] readings, Conditions conditions) {
        double peakW = 0.0;
        for (int point = 0; point < readings[0].length; point++) {
            double totalW = 0.0;
            for (int i = 0; i < board.rails().size(); i++) {
                totalW -= railV(board.rails().get(i), conditions) * readings[1 + i][point];
            }
            peakW = Math.max(peakW, totalW);
        }
        return peakW;
    }

    // ---- Transitoire --------------------------------------------------------------------------------

    /** Met le circuit sous tension et l'enregistre. */
    Trace powerUp(Conditions conditions, double durationS, double maxStepS) {
        return record(components(conditions), conditions, durationS, maxStepS);
    }

    /** Applique le signal du générateur à un circuit au repos, et l'enregistre. */
    Trace drive(OperatingPoint rest, Conditions conditions, double durationS, double maxStepS) {
        List<Component> components = new ArrayList<>(rest.components());
        components.set(generatorIndex, new VoltageSource(input, Node.GROUND, conditions.input()));
        return record(components, conditions, durationS, maxStepS);
    }

    private Trace record(List<Component> start, Conditions conditions, double durationS, double maxStepS) {
        AdaptiveSolver solver = new AdaptiveSolver(nodeCount(), start, maxStepS, TRANSIENT_TOLERANCE,
                this::spendIteration);
        StressMonitor stress = new StressMonitor(board.ratings(), FIRST_HEAT_WINDOW_S);
        AdaptiveSolver.StepResult step = new AdaptiveSolver.StepResult();
        List<double[]> points = new ArrayList<>();
        double energyJ = 0.0;
        try {
            while (solver.timeS() < durationS) {
                double stepS = solver.step(durationS - solver.timeS(), step);
                double middleS = stepS * AdaptiveSolver.StepResult.MIDDLE_WEIGHT;
                double endS = stepS * AdaptiveSolver.StepResult.END_WEIGHT;
                stress.record(solver.components(), step.middle(), middleS);
                stress.record(solver.components(), step.solution(), endS);
                energyJ += middleS * supplyPowerW(solver.components(), step.middle())
                        + endS * supplyPowerW(solver.components(), step.solution());
                points.add(new double[] {solver.timeS(), step.solution().voltage(output), energyJ,
                        storedJ(solver.components())});
                requireSurvival(stress, conditions);
            }
        } catch (SingularMatrixException | NonConvergenceException failure) {
            throw new ChallengeException(ChallengeFailure.Rule.NO_REST_POINT, conditions.text());
        }
        stress.hold(ENDURANCE_S);
        requireSurvival(stress, conditions);
        return new Trace(column(points, 0), column(points, 1), column(points, 2), column(points, 3));
    }

    /**
     * Énergie rangée dans un circuit : ½·C·V² par condensateur, ½·L·I² par bobine. Les capacités des transistors
     * comptent : sur une carte, ce sont de vrais condensateurs.
     */
    private static double storedJ(List<Component> components) {
        double totalJ = 0.0;
        for (Component component : components) {
            if (component instanceof ReactiveComponent reactive) {
                double size = switch (reactive) {
                    case Capacitor capacitor -> capacitor.farads();
                    case Inductor inductor -> inductor.henrys();
                    case Relay relay -> relay.coilH();
                    case Transformer transformer -> transformer.magnetizingH();
                };
                totalJ += 0.5 * size * reactive.state() * reactive.state();
            }
        }
        return totalJ;
    }

    private void requireSurvival(StressMonitor stress, Conditions conditions) {
        if (stress.destroyed().isPresent()) {
            int index = stress.destroyed().getAsInt();
            throw burnt(index, stress.worst(index), conditions);
        }
    }

    private static double[] column(List<double[]> points, int column) {
        return points.stream().mapToDouble(point -> point[column]).toArray();
    }
}
