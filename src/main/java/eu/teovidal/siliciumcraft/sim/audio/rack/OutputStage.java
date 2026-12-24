package eu.teovidal.siliciumcraft.sim.audio.rack;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;

/**
 * La prise de sortie du rack, jusqu'aux échantillons de 16 bits :
 *
 * <pre>
 *   module ─► raccord ─► passe-haut 20 Hz ─► × volume ─► × marche ─► ÷ 10 V ─► écrêtage doux ─► 16 bits
 * </pre>
 */
final class OutputStage {

    /** Tension de la pleine échelle : un signal normal de ±5 V en prend la moitié. */
    private static final double FULL_SCALE_V = 10.0;
    /** L'écrêtage commence un peu avant la pleine échelle, sans unité : à ±10 V tout juste, il n'aurait plus de place. */
    private static final double KNEE = 0.9;
    private static final double ROOM = 1.0 - KNEE;

    /** Le condensateur d'un vrai haut-parleur arrête le continu. */
    private static final double HIGH_PASS_HZ = 20.0;
    private static final double HIGH_PASS_KEEP = Math.exp(-2.0 * Math.PI * HIGH_PASS_HZ / ModuleVoice.RATE_HZ);
    /** En dessous, en volts, un signal éteint finirait en nombres dénormalisés, très lents. */
    private static final double NOTHING_V = 1.0e-15;
    /** Constante de temps du bouton de volume, en secondes : celle des autres boutons. */
    private static final double VOLUME_S = 5.0e-3;
    private static final double VOLUME_STEP = 1.0 - Math.exp(-1.0 / (VOLUME_S * ModuleVoice.RATE_HZ));
    /** Constante de temps de l'afficheur de niveau quand le son baisse, en secondes. */
    private static final double LEVEL_FALL_S = 0.15;
    private static final double LEVEL_KEEP =
            Math.exp(-ModuleVoice.MAX_BLOCK / (LEVEL_FALL_S * ModuleVoice.RATE_HZ));

    private final Splice splice = new Splice();
    /** Module branché à la prise, ou {@code null}. */
    private SlotVoice source;
    private double before;
    private double passed;
    private double volume;
    /** Avancement de la mise en route, de 0 (muet) à {@link Splice#SAMPLES}. */
    private int presence;
    private double level;

    /** @return vrai si plus rien ne sort tant que le rack reste arrêté : inutile de calculer ses modules */
    boolean isSilent() {
        return presence == 0;
    }

    double level() {
        return level;
    }

    /** @param next module branché à la prise à partir de ce bloc, ou {@code null} */
    void plug(SlotVoice next) {
        if (next != source) {
            source = next;
            splice.start();
        }
    }

    /**
     * Sort un bloc.
     *
     * @param volts   sortie du module branché ; des zéros s'il n'y en a pas
     * @param playing faux pour s'éteindre en 10 ms
     */
    void process(double[] volts, double wantedVolume, boolean playing, short[] target, int offset) {
        if (presence == 0) { // à la mise en route, le condensateur est déjà chargé et le bouton déjà en place
            before = volts[0];
            passed = 0.0;
            volume = wantedVolume;
        }
        double peak = 0.0;
        for (int i = 0; i < ModuleVoice.MAX_BLOCK; i++) {
            double now = splice.next(volts[i]);
            passed = HIGH_PASS_KEEP * (passed + now - before);
            before = now;
            volume += VOLUME_STEP * (wantedVolume - volume);
            presence = playing ? Math.min(presence + 1, Splice.SAMPLES) : Math.max(presence - 1, 0);
            double sample = limited(passed * volume * Splice.rise(presence) / FULL_SCALE_V);
            peak = Math.max(peak, Math.abs(sample));
            target[offset + i] = (short) Math.round(sample * Short.MAX_VALUE);
        }
        if (Math.abs(passed) < NOTHING_V) {
            passed = 0.0;
        }
        level = Math.max(peak, level * LEVEL_KEEP);
    }

    /** Un bloc de silence, sans rien calculer. */
    void rest() {
        level *= LEVEL_KEEP;
    }

    /** @return l'échantillon, arrondi au-delà de {@link #KNEE} : il tend vers 1 sans l'atteindre */
    private static double limited(double sample) {
        double excess = Math.abs(sample) - KNEE;
        return excess <= 0.0 ? sample : Math.copySign(KNEE + excess / (1.0 + excess / ROOM), sample);
    }
}
