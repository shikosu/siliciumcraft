package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver.StepResult;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;

/**
 * Un essai transitoire, de t = 0 à la fin : fait avancer le solveur, enregistre la sortie et l'énergie prise aux
 * rails, et refuse le circuit si un composant grille.
 */
final class Trial {

    /**
     * Premier pas, en secondes. Une entrée vient de changer d'un coup : sans condensateur, la sortie saute aussi, et
     * la courbe doit le montrer. Bien plus court que tout ce qui s'entend.
     */
    static final double JUMP_S = 1.0e-9;
    /** Première fenêtre de la mesure de charge thermique, en secondes ; les suivantes doublent. */
    private static final double FIRST_HEAT_WINDOW_S = 1.0e-3;
    /**
     * Un essai dure moins qu'un échauffement. On prolonge donc sa charge pendant cette durée, en secondes : sept fois
     * la plus longue constante de temps thermique (14 s).
     */
    private static final double ENDURANCE_S = 100.0;
    /** Pas demandés à un seul essai avant de renoncer à le voir au repos. */
    private static final int MAX_SETTLING_STEPS = 20_000;
    /** Suite de fractions bien réparties et toutes différentes : i × nombre d'or, modulo 1. */
    private static final double GOLDEN_RATIO = 0.6180339887498949;

    /**
     * État d'une carte entre deux essais.
     *
     * @param components composants, avec la charge de leurs condensateurs
     * @param outputV    tension de sortie, en volts
     */
    record State(List<Component> components, double outputV) {
    }

    private final TestBoard board;
    private final AdaptiveSolver solver;
    private final StressMonitor stress;
    private final StepResult step = new StepResult();
    private final Curve output = new Curve();
    /** Énergie prise aux rails depuis le début, en joules. */
    private final Curve energy = new Curve();

    /**
     * @param components     carte au départ, avec ses entrées
     * @param startV         tension de sortie juste avant le départ, en volts
     * @param toleranceScale précision du solveur, voir {@link AdaptiveSolver}
     */
    Trial(TestBoard board, List<Component> components, double startV, double toleranceScale) {
        this.board = board;
        // Le pas est borné par l'appelant : le solveur, lui, n'a pas de maximum.
        this.solver = new AdaptiveSolver(board.nodeCount(), components, Double.MAX_VALUE, toleranceScale);
        this.stress = new StressMonitor(board.circuit().ratings(), FIRST_HEAT_WINDOW_S);
        output.add(0.0, startV);
        energy.add(0.0, 0.0);
    }

    /** Avance d'un pas, sans dépasser {@code maxStepS} secondes. */
    void step(double maxStepS) {
        board.countStep();
        double stepS = solver.step(output.size() == 1 ? Math.min(maxStepS, JUMP_S) : maxStepS, step);
        stress.record(solver.components(), step.middle(), stepS * StepResult.MIDDLE_WEIGHT);
        stress.record(solver.components(), step.solution(), stepS * StepResult.END_WEIGHT);
        double railsW = 0.0;
        for (BoardCircuit.Rail rail : board.circuit().rails()) {
            Component source = solver.components().get(rail.index());
            railsW += StepResult.MIDDLE_WEIGHT * BoardSupply.railPowerW(source, step.middle())
                    + StepResult.END_WEIGHT * BoardSupply.railPowerW(source, step.solution());
        }
        energy.add(solver.timeS(), energy.last() + railsW * stepS);
        output.add(solver.timeS(), step.solution().voltage(board.outputTip())
                - step.solution().voltage(board.outputSleeve()));
        requireSurvival();
    }

    /**
     * Calcule jusqu'au repos.
     *
     * @param toleranceV variation admise au repos, en volts
     * @param maxS       durée maximale, en secondes simulées
     * @return faux si le circuit bouge encore après {@code maxS} ou {@link #MAX_SETTLING_STEPS} pas
     */
    boolean settle(double toleranceV, double maxS) {
        RestMonitor rest = new RestMonitor(toleranceV, timeS());
        for (int steps = 0; steps < MAX_SETTLING_STEPS && timeS() < maxS; steps++) {
            step(Math.min(rest.maxStepS(timeS()), maxS - timeS()));
            if (rest.isResting(timeS(), components(), output.last())) {
                return true;
            }
        }
        return false;
    }

    /** Refuse un circuit dont un composant finirait par griller si la fin de cet essai durait. */
    void requireEndurance() {
        stress.hold(ENDURANCE_S);
        requireSurvival();
    }

    private void requireSurvival() {
        if (stress.destroyed().isPresent()) {
            int index = stress.destroyed().getAsInt();
            Ratings.Excess excess = stress.worst(index);
            throw new RejectedException(Reason.COMPONENT_BURNT, RejectedException.number(excess.value()),
                    RejectedException.number(excess.limit()), excess.quantity().unit(),
                    board.circuit().origins().get(index).ref());
        }
    }

    /** Secoue le circuit : chaque condensateur reçoit une tension différente, d'au plus {@code volts}. */
    void kick(double volts) {
        List<Component> kicked = new ArrayList<>(solver.components());
        for (int i = 0; i < kicked.size(); i++) {
            if (kicked.get(i) instanceof Capacitor capacitor) {
                double share = 2.0 * ((i + 1) * GOLDEN_RATIO % 1.0) - 1.0; // de −1 à +1
                solver.replace(i, capacitor.withState(capacitor.voltageV() + share * volts));
            }
        }
    }

    double timeS() {
        return solver.timeS();
    }

    List<Component> components() {
        return solver.components();
    }

    /** @return une copie de l'état atteint, d'où un autre essai peut partir */
    State state() {
        return new State(List.copyOf(solver.components()), output.last());
    }

    /** @return la sortie depuis le début, en volts ; son premier point est la tension d'avant le départ */
    Curve output() {
        return output;
    }

    /** @return la puissance moyenne prise aux rails entre deux instants, en watts */
    double powerW(double fromS, double toS) {
        return (energy.valueAt(toS) - energy.valueAt(fromS)) / (toS - fromS);
    }

    /** @return la puissance prise aux rails pendant la seconde moitié de l'essai, en watts */
    double finalPowerW() {
        return powerW(timeS() / 2.0, timeS());
    }
}
