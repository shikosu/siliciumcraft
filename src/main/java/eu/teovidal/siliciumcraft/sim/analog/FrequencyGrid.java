package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Fréquences d'un diagramme de Bode, régulièrement réparties sur une échelle logarithmique.
 *
 * @param startHz         première fréquence, en hertz
 * @param stopHz          dernière fréquence, en hertz
 * @param pointsPerDecade nombre de points entre f et 10·f
 */
public record FrequencyGrid(double startHz, double stopHz, int pointsPerDecade) {

    /** Limites d'un balayage, en hertz. */
    public static final double MIN_HZ = 1.0e-3;
    public static final double MAX_HZ = 1.0e9;
    /** Plafond de points par décade, et donc de 2 401 points sur les douze décades. */
    public static final int MAX_POINTS_PER_DECADE = 200;

    public FrequencyGrid {
        if (!(startHz >= MIN_HZ && stopHz <= MAX_HZ && startHz < stopHz)) {
            throw new IllegalArgumentException("Plage de fréquences invalide : " + startHz + " à " + stopHz + " Hz");
        }
        if (pointsPerDecade < 1 || pointsPerDecade > MAX_POINTS_PER_DECADE) {
            throw new IllegalArgumentException("Points par décade hors limites : " + pointsPerDecade);
        }
    }

    /** @return les fréquences, première et dernière comprises, en hertz */
    public double[] hertz() {
        double decades = Math.log10(stopHz / startHz);
        int intervals = Math.max(1, (int) Math.ceil(decades * pointsPerDecade - 1.0e-9));
        double[] hertz = new double[intervals + 1];
        for (int i = 0; i < intervals; i++) {
            hertz[i] = startHz * Math.pow(10.0, decades * i / intervals);
        }
        hertz[intervals] = stopHz;
        return hertz;
    }
}
