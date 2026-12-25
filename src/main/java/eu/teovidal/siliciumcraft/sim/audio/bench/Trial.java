package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
    /**
     * Précision du calcul qui saute au repos quand une oscillation s'éteint (sans unité). À très grands pas, la méthode
     * L-stable efface l'oscillation et garde le point de repos.
     */
    private static final double SKIP_TOLERANCE_SCALE = 1.0e3;
    /** On cherche une résonance après ce nombre de pas, puis à chaque fois qu'il augmente de cette fraction. */
    private static final int FIRST_LOOK_STEPS = 500;
    private static final double LOOK_GROWTH = 1.2;
    /** Fenêtre d'une amplitude, en fraction du temps écoulé. */
    private static final double LOCAL_SHARE = 0.2;
    /** À la limite de pas, une oscillation qui a perdu moins que cela depuis la mi-parcours s'entretient. */
    private static final double SUSTAINED_REL = 1.0e-2;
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

    /** Comment un essai finit. */
    enum Motion {
        /** Plus rien ne bouge. */
        RESTING,
        /** Une oscillation s'éteint : le repos est certain, mais loin. */
        FADING,
        /** Une oscillation s'entretient : le module siffle. */
        WHISTLING
    }

    /**
     * Fin d'un essai.
     *
     * @param ringing le sinus amorti qui termine la sortie, s'il a pu être mesuré
     */
    record Ending(Motion motion, Optional<Ringing> ringing) {
    }

    /**
     * Attente d'un repos.
     *
     * @param trial   le dernier essai fait, où la carte s'est arrêtée
     * @param resting faux si le module siffle
     */
    record Settled(Trial trial, boolean resting) {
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
        this.solver = new AdaptiveSolver(board.nodeCount(), components, Double.MAX_VALUE, toleranceScale,
                board.budget()::spendIteration);
        this.stress = new StressMonitor(board.circuit().ratings(), FIRST_HEAT_WINDOW_S);
        output.add(0.0, startV);
        energy.add(0.0, 0.0);
    }

    /**
     * Attend le repos d'une carte dont les entrées viennent de changer. Une résonance qui s'éteint est sautée.
     *
     * @param startV     tension de sortie juste avant, en volts
     * @param toleranceV variation admise au repos, en volts
     * @param maxS       durée maximale, en secondes simulées
     */
    static Settled rest(TestBoard board, List<Component> components, double startV, double toleranceV,
                                double maxS) {
        Trial rest = new Trial(board, components, startV, 1.0);
        Motion motion = rest.follow(toleranceV, Double.POSITIVE_INFINITY, maxS).motion();
        rest.requireEndurance();
        if (motion == Motion.FADING) {
            rest = new Trial(board, rest.components(), rest.output().last(), SKIP_TOLERANCE_SCALE);
            motion = rest.settle(toleranceV, maxS) ? Motion.RESTING : Motion.WHISTLING;
            rest.requireEndurance();
        }
        return new Settled(rest, motion == Motion.RESTING);
    }

    /** Avance d'un pas, sans dépasser {@code maxStepS} secondes. */
    void step(double maxStepS) {
        board.budget().countStep();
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

    /**
     * Calcule jusqu'au repos, ou jusqu'à ce qu'il ne reste qu'une résonance bien mesurée.
     *
     * @param toleranceV variation admise au repos, en volts
     * @param residueV   ce que cette résonance peut laisser inexpliqué, en volts
     * @param maxS       durée maximale, en secondes simulées
     */
    Ending follow(double toleranceV, double residueV, double maxS) {
        RestMonitor rest = new RestMonitor(toleranceV, timeS());
        Optional<Ringing> ringing = Optional.empty();
        int nextLook = FIRST_LOOK_STEPS;
        for (int steps = 1; steps <= MAX_SETTLING_STEPS && timeS() < maxS; steps++) {
            step(Math.min(rest.maxStepS(timeS()), maxS - timeS()));
            if (rest.isResting(timeS(), components(), output.last())) {
                return new Ending(Motion.RESTING, Optional.empty());
            }
            if (steps == nextLook) {
                nextLook = (int) (nextLook * LOOK_GROWTH);
                ringing = Ringing.find(output);
                if (ringing.filter(Ringing::isSustained).isPresent()) {
                    return new Ending(Motion.WHISTLING, ringing);
                }
                if (ringing.filter(one -> one.explains(residueV)).isPresent()) {
                    return new Ending(Motion.FADING, ringing);
                }
            }
        }
        double middleV = localAmplitudeV(output, timeS() / 2.0);
        double endV = localAmplitudeV(output, timeS());
        return endV < middleV * (1.0 - SUSTAINED_REL)
                ? new Ending(Motion.FADING, ringing.filter(Ringing::isFading))
                : new Ending(Motion.WHISTLING, ringing);
    }

    /** @return l'amplitude juste avant cet instant : sur une courte fenêtre, une dérive lente ne compte pas */
    static double localAmplitudeV(Curve curve, double toS) {
        double fromS = toS * (1.0 - LOCAL_SHARE);
        return (curve.highest(fromS, toS) - curve.lowest(fromS, toS)) / 2.0;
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
        double[] addedV = new double[solver.components().size()];
        for (int i = 0; i < addedV.length; i++) {
            addedV[i] = volts * (2.0 * ((i + 1) * GOLDEN_RATIO % 1.0) - 1.0); // de −1 à +1 fois volts
        }
        charge(addedV);
    }

    /** Ajoute une tension, en volts, à chaque condensateur ; les autres composants ne changent pas. */
    void charge(double[] addedV) {
        List<Component> components = solver.components();
        for (int i = 0; i < addedV.length; i++) {
            if (addedV[i] != 0.0 && components.get(i) instanceof Capacitor capacitor) {
                solver.replace(i, capacitor.withState(capacitor.voltageV() + addedV[i]));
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
