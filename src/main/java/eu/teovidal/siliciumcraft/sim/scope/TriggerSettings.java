package eu.teovidal.siliciumcraft.sim.scope;

/**
 * Réglage du déclenchement de l'oscilloscope. Immuable : l'écran en publie un nouveau, le fil de
 * calcul le lit.
 *
 * @param mode             quand l'écran est rafraîchi
 * @param channel          voie observée, à partir de 0
 * @param edge             sens du front
 * @param level            niveau de déclenchement en volts ou en ampères ; {@code NaN} : au milieu du
 *                         signal
 * @param hysteresisShare  hystérésis, en fraction de la tension crête à crête (sans unité) : le signal
 *                         doit repasser d'autant sous le niveau avant un nouveau déclenchement
 * @param arming           compteur de réarmement : le changer relance un monocoup
 */
public record TriggerSettings(Mode mode, int channel, Edge edge, double level, double hysteresisShare,
                              int arming) {

    /** Modes d'un oscilloscope. */
    public enum Mode {
        /** Déclenché quand c'est possible, sinon l'écran défile. */
        AUTO,
        /** L'écran garde la dernière trace déclenchée. */
        NORMAL,
        /** Un seul déclenchement, puis la trace est figée. */
        SINGLE
    }

    /** Sens du front qui déclenche. */
    public enum Edge { RISING, FALLING }

    /** Hystérésis de départ : 5 % de la tension crête à crête (sans unité). */
    public static final double DEFAULT_HYSTERESIS = 0.05;
    /** Automatique, voie 1, front montant, au milieu du signal. */
    public static final TriggerSettings DEFAULT =
            new TriggerSettings(Mode.AUTO, 0, Edge.RISING, Double.NaN, DEFAULT_HYSTERESIS, 0);

    public TriggerSettings withMode(Mode newMode) {
        return new TriggerSettings(newMode, channel, edge, level, hysteresisShare, arming);
    }

    public TriggerSettings withChannel(int newChannel) {
        return new TriggerSettings(mode, newChannel, edge, level, hysteresisShare, arming);
    }

    public TriggerSettings withEdge(Edge newEdge) {
        return new TriggerSettings(mode, channel, newEdge, level, hysteresisShare, arming);
    }

    public TriggerSettings withLevel(double newLevel) {
        return new TriggerSettings(mode, channel, edge, newLevel, hysteresisShare, arming);
    }

    public TriggerSettings withHysteresis(double share) {
        return new TriggerSettings(mode, channel, edge, level, share, arming);
    }

    /** @return le même réglage, réarmé */
    public TriggerSettings rearmed() {
        return new TriggerSettings(mode, channel, edge, level, hysteresisShare, arming + 1);
    }
}
