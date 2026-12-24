package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;

/**
 * Saute la charge des condensateurs de liaison. 10 µF vers un jack de 100 kΩ mettent cinq secondes à se charger, soit
 * des milliers de périodes ; la forme d'onde, elle, est établie après quelques-unes.
 *
 * <p>Ce qu'un tel condensateur gagne en une fenêtre de quelques périodes est proportionnel à ce qui lui manque :
 *
 * <pre>
 *   Δ(V) = (V∞ − V)·fenêtre/τ          deux points (V, Δ) donnent la droite, donc V∞ et τ (méthode de la sécante)
 * </pre>
 *
 * On lui donne cette tension, on laisse le circuit réagir, et on recommence tant que la correction compte. Le dernier
 * mot revient donc au calcul du circuit, jamais à l'extrapolation.
 *
 * <p>D'autres condensateurs dérivent parce qu'ils suivent celui-là, comme les capacités d'une jonction. Un premier
 * petit saut les trahit : ils ne gardent pas ce qu'on leur ajoute.
 */
final class DriftSkip {

    private static final int WINDOW_PERIODS = 2;
    /** Le saut dérange le circuit : on lui laisse ces périodes avant de mesurer. */
    private static final int SETTLING_PERIODS = 1;
    private static final int MAX_WINDOWS = 12;
    /** Pas du solveur par période, au moins. */
    private static final double STEPS_PER_PERIOD = 32.0;
    /**
     * Un condensateur est lent si une fenêtre le déplace plus que cette fraction de son ondulation. Celui qui fixe la
     * note revient au même point à chaque période, à 10⁻⁵ près.
     */
    private static final double SLOW_REL = 1.0e-3;
    /** Une correction plus petite que cette fraction de l'amplitude ne compte plus. */
    private static final double DONE_REL = 1.0e-3;
    /** Premier saut, en nombre de fenêtres et au plus en fraction de l'amplitude : il ne sert qu'à écarter deux points. */
    private static final double FIRST_JUMP_WINDOWS = 30.0;
    private static final double FIRST_JUMP_REL = 0.05;
    /** Un condensateur lent garde au moins cette part de ce qu'on lui ajoute. */
    private static final double KEPT_SHARE = 0.5;
    /** Aucun condensateur de la carte n'attend plus loin que les rails, en volts. */
    private static final double MAX_JUMP_V = 12.0;

    private final Trial trial;
    private final Rhythm rhythm;
    private final double[] lastV;
    private final double[] lastDriftV;
    /** Condensateurs qui suivent les autres. */
    private final boolean[] follows;
    private double slowestS;

    private DriftSkip(Trial trial, Rhythm rhythm) {
        this.trial = trial;
        this.rhythm = rhythm;
        this.lastV = new double[trial.components().size()];
        this.lastDriftV = new double[lastV.length];
        this.follows = new boolean[lastV.length];
    }

    /**
     * Ce que donne le saut.
     *
     * @param state     carte dont les condensateurs lents sont chargés
     * @param slowestS  la plus longue constante de temps trouvée, en secondes ; 0 si rien n'est lent
     * @param converged faux si la correction comptait encore à la dernière fenêtre
     */
    record Result(Trial.State state, double slowestS, boolean converged) {
    }

    /**
     * Amène les condensateurs lents à leur tension moyenne finale.
     *
     * @param trial  essai à part, qui n'enregistre rien du module : un saut peut malmener une jonction
     * @param rhythm rythme déjà régulier de ce circuit
     */
    static Result run(Trial trial, Rhythm rhythm) {
        DriftSkip skip = new DriftSkip(trial, rhythm);
        boolean converged = false;
        for (int window = 0; window < MAX_WINDOWS && !converged; window++) {
            double[] jumpV = skip.observe(window == 0);
            converged = Arrays.stream(jumpV).allMatch(volts -> Math.abs(volts) <= DONE_REL * rhythm.amplitudeV());
            if (!converged) {
                skip.jump(jumpV, window == 0);
            }
        }
        return new Result(trial.state(), skip.slowestS, converged);
    }

    private void jump(double[] jumpV, boolean first) {
        double[] beforeV = voltages();
        trial.charge(jumpV);
        advance(SETTLING_PERIODS, () -> { });
        if (first) {
            double[] afterV = voltages();
            for (int i = 0; i < jumpV.length; i++) {
                follows[i] = jumpV[i] == 0.0 || (afterV[i] - beforeV[i]) / jumpV[i] < KEPT_SHARE;
            }
        }
    }

    /**
     * Regarde une fenêtre.
     *
     * @param first vrai s'il n'y a pas encore de point précédent
     * @return ce qui manque à chaque condensateur lent, en volts
     */
    private double[] observe(boolean first) {
        double[] startV = voltages();
        double[] lowestV = startV.clone();
        double[] highestV = startV.clone();
        double windowS = advance(WINDOW_PERIODS, () -> {
            double[] nowV = voltages();
            for (int i = 0; i < nowV.length; i++) {
                lowestV[i] = Math.min(lowestV[i], nowV[i]);
                highestV[i] = Math.max(highestV[i], nowV[i]);
            }
        });
        double[] endV = voltages();
        double[] jumpV = new double[endV.length];
        for (int i = 0; i < endV.length; i++) {
            double driftV = endV[i] - startV[i];
            if (follows[i] || Math.abs(driftV) <= SLOW_REL * (highestV[i] - lowestV[i])) {
                continue;
            }
            double middleV = (startV[i] + endV[i]) / 2.0;
            double slope = (driftV - lastDriftV[i]) / (middleV - lastV[i]); // −fenêtre/τ, sans unité
            if (first) {
                double limitV = FIRST_JUMP_REL * rhythm.amplitudeV();
                jumpV[i] = Math.clamp(FIRST_JUMP_WINDOWS * driftV, -limitV, limitV);
            } else if (slope < 0.0) {
                jumpV[i] = Math.clamp(-driftV / slope - driftV / 2.0, -MAX_JUMP_V, MAX_JUMP_V);
                slowestS = Math.max(slowestS, -windowS / slope);
            }
            lastV[i] = middleV;
            lastDriftV[i] = driftV;
        }
        return jumpV;
    }

    /** Avance d'un nombre entier de périodes. @return cette durée, en secondes */
    private double advance(int periods, Runnable afterStep) {
        double durationS = periods * rhythm.periodS();
        double endS = trial.timeS() + durationS;
        while (endS - trial.timeS() > Trial.JUMP_S) {
            trial.step(Math.min(rhythm.periodS() / STEPS_PER_PERIOD, endS - trial.timeS()));
            afterStep.run();
        }
        return durationS;
    }

    /** @return la tension de chaque condensateur, en volts ; 0 pour les autres composants */
    private double[] voltages() {
        List<Component> components = trial.components();
        double[] volts = new double[components.size()];
        for (int i = 0; i < volts.length; i++) {
            volts[i] = components.get(i) instanceof Capacitor capacitor ? capacitor.voltageV() : 0.0;
        }
        return volts;
    }
}
