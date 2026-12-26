package eu.teovidal.siliciumcraft.sim.scope;

import java.util.Arrays;

import eu.teovidal.siliciumcraft.sim.scope.ScopeCapture.State;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings.Mode;

/**
 * Déclenchement de l'oscilloscope : choisit, dans la mémoire, la fenêtre de temps à montrer. Le
 * déclenchement est placé au cinquième de l'écran, pour voir aussi ce qui le précède.
 *
 * <p>N'est utilisée que par le fil de calcul.
 */
public final class Acquisition {

    /** Place du déclenchement, en fraction de l'écran (sans unité). */
    public static final double PRETRIGGER = 0.2;
    /** En automatique, au-delà de cet âge du dernier déclenchement, l'écran défile ; en écrans. */
    private static final double AUTO_HOLD_WINDOWS = 2.0;
    /** Durée qui fixe le niveau automatique, en écrans. */
    private static final double LEVEL_WINDOWS = 2.0;
    /** En dessous de cette tension crête à crête, le signal est plat : rien ne déclenche. */
    private static final double MIN_SWING_V = 1.0e-3;
    /** De même pour un courant : les montages du jeu travaillent en microampères et en milliampères. */
    private static final double MIN_SWING_A = 1.0e-6;

    private TriggerSettings settings = TriggerSettings.DEFAULT;
    private double armedSinceS;
    /** Dernière trace déclenchée. */
    private ScopeCapture held;

    /** Change le réglage ; la trace gardée est alors oubliée, et le monocoup réarmé à {@code nowS}. */
    public void configure(TriggerSettings changed, double nowS) {
        // Un record compare ses double bit à bit : un niveau NaN égale bien un niveau NaN.
        if (!settings.equals(changed)) {
            settings = changed;
            reset(nowS);
        }
    }

    /** Oublie la trace gardée. */
    public void reset(double nowS) {
        held = null;
        armedSinceS = nowS;
    }

    /**
     * @param memory  points enregistrés
     * @param current {@code true} pour une voie en ampères
     * @param windowS durée de l'écran, en secondes
     */
    public ScopeCapture capture(SampleBuffer memory, boolean[] current, double windowS) {
        double nowS = memory.newestS();
        if (memory.channels() == 0) {
            return window(memory, current, Math.max(0.0, nowS - windowS), windowS, Double.NaN, Double.NaN,
                    State.ROLL);
        }
        if (settings.mode() == Mode.SINGLE && held != null) {
            return held;
        }
        int channel = Math.clamp(settings.channel(), 0, memory.channels() - 1);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int i = memory.indexAt(nowS - LEVEL_WINDOWS * windowS); i < memory.size(); i++) {
            double value = memory.value(channel, i);
            if (!Double.isNaN(value)) {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
        }
        double swing = max > min ? max - min : 0.0;
        boolean fixed = !Double.isNaN(settings.level());
        double level = fixed ? settings.level() : max >= min ? (min + max) / 2.0 : Double.NaN;
        double edgeS = Double.NaN;
        double minSwing = current[channel] ? MIN_SWING_A : MIN_SWING_V;
        if (fixed || swing >= minSwing) {
            edgeS = findEdge(memory, channel, level,
                    Math.max(settings.hysteresisShare() * swing, minSwing / 10.0), windowS);
        }

        State waiting = State.WAITING;
        if (!Double.isNaN(edgeS)) {
            double startS = edgeS - PRETRIGGER * windowS;
            State state = settings.mode() == Mode.SINGLE ? State.STOPPED : State.TRIGGERED;
            if (held == null || edgeS > held.triggerS()) {
                held = window(memory, current, startS, windowS, edgeS, level, state);
            }
        }
        double rollStartS = Math.max(0.0, nowS - windowS);
        switch (settings.mode()) {
            case AUTO -> {
                if (held != null && nowS - held.triggerS() <= AUTO_HOLD_WINDOWS * windowS) {
                    return held;
                }
                waiting = State.ROLL;
            }
            case NORMAL, SINGLE -> {
                if (held != null) {
                    return held;
                }
            }
        }
        return window(memory, current, rollStartS, windowS, Double.NaN, level, waiting);
    }

    /**
     * Le dernier front dont l'écran est complet ; en monocoup, le premier depuis l'armement.
     *
     * @return sa date, ou {@code NaN}
     */
    private double findEdge(SampleBuffer memory, int channel, double level, double hysteresis,
                            double windowS) {
        EdgeDetector detector = new EdgeDetector(level, hysteresis, settings.edge());
        double lastCompleteS = memory.newestS() - (1.0 - PRETRIGGER) * windowS;
        double found = Double.NaN;
        for (int i = 0; i < memory.size(); i++) {
            double edgeS = detector.feed(memory.timeS(i), memory.value(channel, i));
            if (edgeS > lastCompleteS) {
                break;
            }
            if (!Double.isNaN(edgeS)) {
                if (settings.mode() != Mode.SINGLE) {
                    found = edgeS;
                } else if (edgeS >= armedSinceS) {
                    return edgeS;
                }
            }
        }
        return found;
    }

    private static ScopeCapture window(SampleBuffer memory, boolean[] current, double startS, double windowS,
                                       double triggerS, double level, State state) {
        // Un point de plus de chaque côté : la trace va ainsi jusqu'aux bords.
        int first = Math.max(0, memory.indexAt(startS) - 1);
        int end = Math.min(memory.size(), memory.indexAt(startS + windowS) + 1);
        int length = Math.max(0, end - first);
        double[] times = new double[length];
        double[][] values = new double[memory.channels()][length];
        for (int i = 0; i < length; i++) {
            times[i] = memory.timeS(first + i);
            for (int channel = 0; channel < values.length; channel++) {
                values[channel][i] = memory.value(channel, first + i);
            }
        }
        return new ScopeCapture(times, values, Arrays.copyOf(current, memory.channels()), startS, windowS,
                triggerS, level, state);
    }
}
