package eu.teovidal.siliciumcraft.sim.audio.rack;

import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;

/**
 * Raccord entre deux signaux qui se suivent sur une même ligne. À l'instant du changement, la dernière valeur de
 * l'ancien est tenue et s'efface en 10 ms, pendant que le nouveau monte :
 *
 * <pre>
 *   sortie = tenue·(1 − g) + nouveau·g          g : demi-période de cosinus, de 0 à 1
 * </pre>
 *
 * La ligne ne saute donc jamais, et l'ancien signal n'a pas besoin de continuer.
 */
public final class Splice {

    /** Durée d'un fondu, en échantillons : 10 ms. */
    public static final int SAMPLES = ModuleVoice.RATE_HZ / 100;

    private static final double[] RISE = new double[SAMPLES + 1];

    static {
        for (int i = 0; i <= SAMPLES; i++) {
            RISE[i] = 0.5 - 0.5 * Math.cos(Math.PI * i / SAMPLES);
        }
    }

    private int at = SAMPLES;
    private double held;
    private double last;

    /**
     * @param sample rang dans le fondu, de 0 à {@link #SAMPLES}
     * @return la part du nouveau signal, de 0 à 1
     */
    static double rise(int sample) {
        return RISE[sample];
    }

    /** Le signal change de source à partir de l'échantillon suivant. */
    public void start() {
        held = last;
        at = 0;
    }

    /** @return l'échantillon à jouer ; celui qu'on donne, une fois le raccord fini */
    public double next(double value) {
        last = at < SAMPLES ? held + RISE[++at] * (value - held) : value;
        return last;
    }

    /** @return la ligne à lire : celle qu'on donne, ou {@code spliced} pendant un raccord */
    double[] process(double[] line, double[] spliced, int count) {
        if (at == SAMPLES) {
            last = line[count - 1];
            return line;
        }
        for (int i = 0; i < count; i++) {
            spliced[i] = next(line[i]);
        }
        return spliced;
    }
}
