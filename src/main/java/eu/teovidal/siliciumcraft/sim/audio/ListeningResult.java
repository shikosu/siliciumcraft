package eu.teovidal.siliciumcraft.sim.audio;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;

/**
 * Son prêt à jouer : 16 bits signés, une voie, {@link #RATE_HZ}.
 *
 * @param samples   échantillons, de −32 767 à 32 767
 * @param peak      valeur crête du signal du circuit, sans sa composante continue, dans l'unité {@code unit}
 * @param fullScale valeur crête de la pleine échelle, dans la même unité
 * @param unit      « V » ou « A »
 * @param ending    pourquoi le calcul s'est arrêté
 */
public record ListeningResult(short[] samples, double peak, double fullScale, String unit, Ending ending) {

    /** Cadence du son, en hertz. */
    public static final int RATE_HZ = Resampler.RATE_HZ;

    /** L'oreille n'entend pas le continu : passe-haut du premier ordre à cette fréquence, en hertz. */
    private static final double HIGH_PASS_HZ = 20.0;
    /**
     * Durée sur laquelle on mesure la composante continue du début, en secondes : cinq périodes de 20 Hz, donc
     * presque rien d'un son audible ne reste dans la moyenne.
     */
    private static final double SETTLING_S = 0.25;
    /** Durée du fondu à chaque bout, en secondes : un son coupé net claque. */
    private static final double FADE_S = 5.0e-3;
    /** En dessous de cette fraction de la pleine échelle (−60 dB), on considère qu'il n'y a pas de son. */
    private static final double SILENCE_REL = 1.0e-3;
    /** Dépassement de la pleine échelle que l'oreille ne remarque pas (sans unité) : on ne le signale pas. */
    private static final double LOUD_MARGIN = 1.01;

    /** Fin du calcul. Le son calculé jusque-là est toujours gardé. */
    public sealed interface Ending {

        /** Toute la durée demandée. */
        record Complete() implements Ending {
        }

        /** Temps de calcul ou nombre de pas épuisé. */
        record TooSlow() implements Ending {
        }

        /** Un composant a grillé. */
        record Burnt(Part part) implements Ending {
        }

        /** Le solveur a échoué. */
        record Failed(ErcIssue issue) implements Ending {
        }
    }

    /**
     * Met un signal au niveau : passe-haut, fondus, puis pleine échelle.
     *
     * <p>Un signal faible n'est jamais amplifié : on doit entendre qu'il est faible. Un signal trop fort est
     * réduit plutôt qu'écrêté : l'écrêtage ajouterait une distorsion que le circuit n'a pas.
     *
     * <p>Limités à la bande audible, les paliers d'un créneau ondulent et dépassent de 18 % (phénomène de Gibbs). Le
     * gain en tient compte, mais pas la crête annoncée : c'est celle qu'on lit à l'oscilloscope.
     *
     * @param signal      échantillons à {@link #RATE_HZ}, dans l'unité de {@code listened}
     * @param circuitPeak plus grand écart du signal à sa moyenne avant filtrage, dans la même unité
     */
    static ListeningResult of(double[] signal, double circuitPeak, ListenedSignal listened, Ending ending) {
        double[] sound = withoutDc(signal);
        fade(sound);
        double soundPeak = 0.0;
        for (double value : sound) {
            soundPeak = Math.max(soundPeak, Math.abs(value));
        }
        double gain = Short.MAX_VALUE / Math.max(soundPeak, listened.fullScale());
        short[] samples = new short[sound.length];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) Math.round(sound[i] * gain);
        }
        // Une variation trop lente ou trop rapide pour l'oreille est dans le circuit, mais pas dans le son.
        double peak = Math.min(circuitPeak, soundPeak);
        return new ListeningResult(samples, peak, listened.fullScale(), listened.unit(), ending);
    }

    /**
     * Passe-haut du premier ordre : un condensateur de liaison suivi d'une résistance. Le condensateur part déjà
     * chargé à la valeur moyenne du début ; vide, ou chargé à la première valeur, il ferait un grand « poc » que le
     * circuit ne fait pas. Une tension continue donne donc exactement zéro.
     */
    private static double[] withoutDc(double[] signal) {
        int settling = Math.min((int) (SETTLING_S * RATE_HZ), signal.length);
        double before = 0.0;
        for (int i = 0; i < settling; i++) {
            before += (signal[i] - signal[0]) / settling;
        }
        before = settling == 0 ? 0.0 : signal[0] + before;
        double keep = Math.exp(-2.0 * Math.PI * HIGH_PASS_HZ / RATE_HZ); // part gardée d'un échantillon à l'autre
        double[] out = new double[signal.length];
        double last = 0.0;
        for (int i = 0; i < out.length; i++) {
            last = keep * (last + signal[i] - before);
            before = signal[i];
            out[i] = last;
        }
        return out;
    }

    /** Monte et descend en demi-période de cosinus. */
    private static void fade(double[] sound) {
        int length = Math.min((int) (FADE_S * RATE_HZ), sound.length / 2);
        for (int i = 0; i < length; i++) {
            double level = 0.5 - 0.5 * Math.cos(Math.PI * i / length);
            sound[i] *= level;
            sound[sound.length - 1 - i] *= level;
        }
    }

    /** @return la durée du son, en secondes */
    public double durationS() {
        return samples.length / (double) RATE_HZ;
    }

    /** @return vrai si le signal dépassait la pleine échelle : son niveau a été réduit */
    public boolean isLoud() {
        return peak > LOUD_MARGIN * fullScale;
    }

    /** @return vrai s'il n'y a rien à entendre */
    public boolean isSilent() {
        return peak < SILENCE_REL * fullScale;
    }
}
