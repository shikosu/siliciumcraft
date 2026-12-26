package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Fonctions lisses des macromodèles : un {@code max} ou un {@code min} francs ont un angle, où la
 * tangente de Newton saute d'un côté à l'autre sans jamais converger.
 */
final class Smooth {

    /** Au-delà, ln(1 + eˣ) = x à la précision d'un double. */
    private static final double LINEAR_X = 40.0;
    /** Premier pas d'un écart de commande, en volts, puis facteur de croissance. */
    private static final double FIRST_REACH_V = 0.1;
    private static final double REACH_GROWTH = 2.0;
    /** Écart en deçà duquel un changement de signe n'est pas freiné, en volts. */
    private static final double FREE_CROSSING_V = 1.0e-2;

    private Smooth() {
    }

    /** @return max(0, x) arrondi sur une largeur {@code width} : {@code width·ln(1 + e^(x/width))} */
    static double ramp(double x, double width) {
        double u = x / width;
        return u > LINEAR_X ? x : width * Math.log1p(Math.exp(u));
    }

    /** @return la pente de {@link #ramp}, de 0 à 1 ; aussi un échelon arrondi */
    static double step(double x, double width) {
        return 1.0 / (1.0 + Math.exp(-x / width));
    }

    /** @return min(a, b) arrondi, pour a et b positifs : {@code a·b / √(a² + b²)} */
    static double min(double a, double b) {
        double norm = Math.hypot(a, b);
        return norm == 0.0 ? 0.0 : a / norm * b;
    }

    /** @return la dérivée de {@link #min} par rapport à {@code a} (par symétrie, {@code minSlope(b, a)} pour b) */
    static double minSlope(double a, double b) {
        double norm = Math.hypot(a, b);
        if (norm == 0.0) {
            return 0.0;
        }
        double share = b / norm;
        return share * share * share;
    }

    /** @return x borné à ±1 en douceur : {@code x / √(1 + x²)} ; sa pente est {@code (1 + x²)^(−3/2)} */
    static double sign(double x) {
        return x / Math.hypot(1.0, x);
    }

    /** @return la pente de {@link #sign} */
    static double signSlope(double x) {
        double norm = Math.hypot(1.0, x);
        return 1.0 / (norm * norm * norm);
    }

    /**
     * Limitation de Newton pour l'écart qui commande un étage à grand gain. Loin de zéro l'étage est
     * saturé, sa pente est presque nulle et Newton saute d'une saturation à l'autre : un changement de
     * signe s'arrête donc d'abord à zéro, là où la pente est franche.
     */
    static double limitErrorV(double fromV, double toV) {
        if (fromV * toV < 0.0 && Math.abs(fromV) > FREE_CROSSING_V) {
            return 0.0;
        }
        double reachV = FIRST_REACH_V + REACH_GROWTH * Math.abs(fromV);
        return Math.clamp(toV, fromV - reachV, fromV + reachV);
    }

    /** Limitation de Newton d'une tension ordinaire : elle bouge au plus de 1 V + |v| par itération. */
    static double limitVoltageV(double fromV, double toV) {
        double reachV = 1.0 + Math.abs(fromV);
        return Math.clamp(toV, fromV - reachV, fromV + reachV);
    }
}
