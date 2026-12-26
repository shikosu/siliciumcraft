package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Diagramme de Bode : gain et phase à chaque fréquence. Les fréquences sont celles de la {@link FrequencyGrid}, plus
 * quelques-unes ajoutées là où la courbe tourne vite.
 *
 * <p>La phase est dépliée : elle ne saute jamais de 360° d'un point au suivant. Elle part de ]−180°, +180°]. Là où la
 * sortie est nulle, elle n'existe pas : elle vaut NaN.
 *
 * @param hertz    fréquences croissantes, en hertz
 * @param gainDb   gain en décibels, jamais sous {@link #FLOOR_DB}
 * @param phaseDeg phase en degrés, ou NaN
 */
public record BodeCurve(double[] hertz, double[] gainDb, double[] phaseDeg) {

    /** Gain affiché pour une sortie rigoureusement nulle, en décibels. */
    public static final double FLOOR_DB = -400.0;

    /** @return le nombre de points */
    public int size() {
        return hertz.length;
    }

    /** @return 20·log₁₀ du module, borné à {@link #FLOOR_DB} */
    static double decibels(double magnitude) {
        return Math.max(FLOOR_DB, 20.0 * Math.log10(magnitude));
    }
}
