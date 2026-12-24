package eu.teovidal.siliciumcraft.sim.audio.engine;

/** Garde-fous des échantillons : valeurs non finies, rails, dénormaux. */
final class SampleGuard {

    /** Au-delà, un signal s'arrondit avant les rails, en volts : juste après la butée d'un AOP audio, 10,67 V. */
    private static final double KNEE_V = 11.0;
    private static final double ROOM_V = ModuleVoice.RAIL_V - KNEE_V;
    /**
     * Mémoire de filtre remise à zéro, en volts : −600 dB. Une mémoire qui s'éteint finit sinon par des nombres
     * dénormaux (sous 10⁻³⁰⁸), que le processeur calcule des dizaines de fois plus lentement.
     */
    private static final double NOTHING_V = 1.0e-30;

    private SampleGuard() {
    }

    /** @return la tension d'un cordon : 0 V si elle n'est pas finie, et jamais au-delà des rails */
    static double jack(double volts) {
        return Double.isFinite(volts) ? clampToRails(flush(volts)) : 0.0;
    }

    static double clampToRails(double volts) {
        return Math.max(-ModuleVoice.RAIL_V, Math.min(ModuleVoice.RAIL_V, volts));
    }

    /** @return la valeur, ou 0 si elle ne compte plus */
    static double flush(double state) {
        return Math.abs(state) < NOTHING_V ? 0.0 : state;
    }

    /** Arrondit les crêtes : identité jusqu'à {@link #KNEE_V}, puis courbe de même pente qui tend vers le rail. */
    static void softLimit(double[] volts, int count) {
        for (int i = 0; i < count; i++) {
            double kept = Math.max(-KNEE_V, Math.min(KNEE_V, volts[i]));
            double excess = volts[i] - kept;
            volts[i] = kept + excess / (1.0 + Math.abs(excess) / ROOM_V);
        }
    }
}
