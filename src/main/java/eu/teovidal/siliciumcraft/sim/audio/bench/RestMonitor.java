package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.ReactiveComponent;

/**
 * Reconnaît un circuit au repos : ni sa sortie ni aucun de ses états ne bouge plus pendant une fenêtre qui dure
 * autant que tout ce qui la précède.
 *
 * <pre>
 *   temps écoulé   0 ────── w ─────────── 2w ──────────────────────── 4w
 *                           │ 1re fenêtre │        2e fenêtre         │  …
 * </pre>
 *
 * La durée d'attente s'adapte ainsi au circuit, de la microseconde à l'heure. Pour une charge RC, le repos à 1/1000
 * près est reconnu entre 14·R·C et 28·R·C.
 */
final class RestMonitor {

    /** Durée minimale d'observation, en secondes : en dessous, un circuit lent n'a pas encore eu le temps de bouger. */
    private static final double MIN_OBSERVATION_S = 5.0e-2;
    /** Le courant d'une bobine se compare à une tension à travers cette résistance courante, en ohms. */
    private static final double CURRENT_SCALE_OHM = 1.0e3;
    /** Pas maximal, en fraction du temps écoulé : au moins huit points par fenêtre. */
    private static final double MAX_STEP_REL = 1.0 / 8.0;
    /** Marge d'arrondi sur la fin d'une fenêtre (sans unité). */
    private static final double ROUNDING = 1.0e-9;

    private final double toleranceV;
    private final double startS;
    private double windowS;
    private double[] lowest;
    private double[] highest;

    /**
     * @param toleranceV variation admise pendant une fenêtre, en volts
     * @param startS     début de l'observation, en secondes
     */
    RestMonitor(double toleranceV, double startS) {
        this(toleranceV, startS, MIN_OBSERVATION_S);
    }

    /** @param minObservationS durée minimale d'observation, en secondes, quand on s'attend à un mouvement très lent */
    RestMonitor(double toleranceV, double startS, double minObservationS) {
        this.toleranceV = toleranceV;
        this.startS = startS;
        this.windowS = minObservationS / 2.0;
    }

    /** @return le pas à ne pas dépasser à partir de cet instant, en secondes */
    double maxStepS(double timeS) {
        double elapsedS = timeS - startS;
        double nextS = elapsedS < windowS ? windowS : 2.0 * windowS;
        return Math.min(Math.max(Trial.JUMP_S, MAX_STEP_REL * elapsedS), Math.max(Trial.JUMP_S, nextS - elapsedS));
    }

    /**
     * Ajoute un pas.
     *
     * @return vrai si une fenêtre se termine sans que rien n'ait bougé
     */
    boolean isResting(double timeS, List<Component> components, double outputV) {
        double elapsedS = (timeS - startS) * (1.0 + ROUNDING);
        if (elapsedS < windowS) {
            return false;
        }
        if (lowest == null) {
            lowest = new double[components.size() + 1];
            highest = new double[components.size() + 1];
            Arrays.fill(lowest, Double.POSITIVE_INFINITY);
            Arrays.fill(highest, Double.NEGATIVE_INFINITY);
        }
        double widestV = 0.0;
        for (int i = 0; i < lowest.length; i++) {
            double volts;
            if (i == components.size()) {
                volts = outputV;
            } else if (components.get(i) instanceof ReactiveComponent reactive) {
                volts = reactive.state() * (reactive instanceof Capacitor ? 1.0 : CURRENT_SCALE_OHM);
            } else {
                continue;
            }
            lowest[i] = Math.min(lowest[i], volts);
            highest[i] = Math.max(highest[i], volts);
            widestV = Math.max(widestV, highest[i] - lowest[i]);
        }
        if (elapsedS < 2.0 * windowS) {
            return false;
        }
        windowS *= 2.0;
        lowest = null;
        return widestV <= toleranceV;
    }
}
