package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Valeurs successives d'une grandeur balayée.
 *
 * @param from        première valeur ; peut être plus grande que la dernière
 * @param to          dernière valeur
 * @param points      nombre de valeurs, les deux extrémités comprises
 * @param logarithmic vrai pour des rapports égaux entre deux valeurs, utile pour une résistance ; faux pour des écarts
 *                    égaux
 */
public record SweepAxis(double from, double to, int points, boolean logarithmic) {

    /** Plafond de points par courbe. */
    public static final int MAX_POINTS = 1_000;

    public SweepAxis {
        if (!Double.isFinite(from) || !Double.isFinite(to) || from == to) {
            throw new IllegalArgumentException("Plage de balayage invalide : " + from + " à " + to);
        }
        if (points < 2 || points > MAX_POINTS) {
            throw new IllegalArgumentException("Nombre de points hors limites : " + points);
        }
        if (logarithmic && !(from > 0.0 && to > 0.0)) {
            throw new IllegalArgumentException("Un balayage logarithmique veut des valeurs positives : " + from
                    + " à " + to);
        }
    }

    /** Balayage à pas constant. */
    public SweepAxis(double from, double to, int points) {
        this(from, to, points, false);
    }

    /** @return les valeurs, dans l'ordre de l'aller, extrémités comprises */
    public double[] values() {
        double[] values = new double[points];
        for (int i = 0; i < points; i++) {
            double share = (double) i / (points - 1);
            values[i] = logarithmic ? from * Math.pow(to / from, share) : from + share * (to - from);
        }
        values[points - 1] = to;
        return values;
    }
}
