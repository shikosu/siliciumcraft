package eu.teovidal.siliciumcraft.client.rack;

/** Forme d'un cordon qui pend entre deux prises : une parabole, y vers le bas. */
public final class CableCurve {

    private static final int SEGMENTS = 24;

    private CableCurve() {
    }

    /**
     * @param sag   flèche au milieu, sous la corde
     * @param floor ordonnée que le cordon ne dépasse pas
     * @return les points {x, y} le long du cordon
     */
    public static double[][] points(double x0, double y0, double x1, double y1, double sag, double floor) {
        double[] xs = new double[SEGMENTS + 1];
        double[] ys = new double[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            double t = (double) i / SEGMENTS;
            xs[i] = x0 + (x1 - x0) * t;
            ys[i] = Math.min(y0 + (y1 - y0) * t + 4 * sag * t * (1 - t), floor);
        }
        return new double[][] {xs, ys};
    }

    /** @return la distance d'un point au cordon */
    public static double distance(double[][] curve, double x, double y) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < curve[0].length; i++) {
            double ax = curve[0][i - 1];
            double ay = curve[1][i - 1];
            double dx = curve[0][i] - ax;
            double dy = curve[1][i] - ay;
            double length = dx * dx + dy * dy;
            double t = length == 0.0 ? 0.0 : Math.clamp(((x - ax) * dx + (y - ay) * dy) / length, 0.0, 1.0);
            best = Math.min(best, Math.hypot(x - ax - t * dx, y - ay - t * dy));
        }
        return best;
    }
}
