package eu.teovidal.siliciumcraft.sim.audio.engine;

/**
 * Forme d'une cellule de filtre analogique, du premier ou du second ordre. Son gain au carré est un quotient de deux
 * polynômes en u = f² :
 *
 * <pre>
 *   premier ordre  :  P(u) = f_0² + u
 *   second ordre   :  P(u) = (f_0² − u)² + (f_0²/Q²)·u
 *
 *   passe-bas : f_0² / P  ou  f_0⁴ / P          passe-haut : u / P  ou  u² / P
 *   passe-bande : (f_0²/Q²)·u / P               libre : P_z / P, avec ses propres zéros
 * </pre>
 *
 * <p>Sa phase en découle, puisque pôles et zéros sont tous dans le demi-plan gauche.
 *
 * <p>Les réglages sont des logarithmes : ln f_0 (Hz), ln Q. Les zéros des formes libres viennent après.
 */
enum CellShape {
    LOW_1(1, false), HIGH_1(1, false),
    /** Plateau : un pôle et un zéro. */
    SHELF_1(1, true),
    LOW_2(2, false), HIGH_2(2, false), BAND_2(2, false),
    /** Coupe-bande, ou tout autre second ordre qui a deux zéros. */
    FREE_2(2, true);

    private final int order;
    private final boolean hasZeros;

    CellShape(int order, boolean hasZeros) {
        this.order = order;
        this.hasZeros = hasZeros;
    }

    int order() {
        return order;
    }

    boolean hasZeros() {
        return hasZeros;
    }

    int parameterCount() {
        return hasZeros ? 2 * order : order;
    }

    /** @return vrai si ce réglage est le logarithme d'une fréquence, faux si c'est celui d'un facteur de qualité */
    boolean isFrequency(int parameter) {
        return parameter % order == 0;
    }

    /** @return les coefficients du polynôme des pôles, en u⁰, u¹ et u² */
    double[] poles(double[] parameters, int at) {
        return order == 1 ? new double[] {square(parameters[at]), 1.0, 0.0}
                : quadratic(parameters[at], parameters[at + 1]);
    }

    /** @return les coefficients du numérateur, en u⁰, u¹ et u² */
    double[] zeros(double[] parameters, int at) {
        double squareHz = square(parameters[at]);
        return switch (this) {
            case LOW_1 -> new double[] {squareHz, 0.0, 0.0};
            case HIGH_1 -> new double[] {0.0, 1.0, 0.0};
            case SHELF_1 -> new double[] {square(parameters[at + 1]), 1.0, 0.0};
            case LOW_2 -> new double[] {squareHz * squareHz, 0.0, 0.0};
            case HIGH_2 -> new double[] {0.0, 0.0, 1.0};
            case BAND_2 -> new double[] {0.0, squareHz / square(parameters[at + 1]), 0.0};
            case FREE_2 -> quadratic(parameters[at + 2], parameters[at + 3]);
        };
    }

    /** @return la phase de la cellule à cette fréquence, en radians */
    double phase(double[] parameters, int at, double hz) {
        double ahead = switch (this) { // d'un numérateur en (jf)⁰, (jf)¹ ou (jf)², ou de zéros libres
            case LOW_1, LOW_2 -> 0.0;
            case HIGH_1, BAND_2 -> Math.PI / 2.0;
            case HIGH_2 -> Math.PI;
            case SHELF_1, FREE_2 -> angle(parameters, at + order, hz);
        };
        return ahead - angle(parameters, at, hz);
    }

    /** @return l'argument de 1 + jx, ou de 1 + jx/Q − x² au second ordre, avec x = f/f_0 */
    private double angle(double[] parameters, int at, double hz) {
        double x = hz / Math.exp(parameters[at]);
        return order == 1 ? Math.atan(x) : Math.atan2(x / Math.exp(parameters[at + 1]), 1.0 - x * x);
    }

    private static double square(double logarithm) {
        return Math.exp(2.0 * logarithm);
    }

    private static double[] quadratic(double logHz, double logQ) {
        double squareHz = square(logHz);
        return new double[] {squareHz * squareHz, squareHz / square(logQ) - 2.0 * squareHz, 1.0};
    }

    /**
     * Ajoute ln|H|² de la cellule à chaque fréquence, et ses dérivées selon chaque réglage.
     *
     * @param u      carrés des fréquences, en Hz²
     * @param logs   ln|H|² déjà accumulé
     * @param slopes une ligne par réglage du modèle ; seules celles de la cellule sont écrites. Vide pour s'en passer
     */
    void accumulate(double[] parameters, int at, double[] u, double[] logs, double[][] slopes) {
        boolean derive = slopes.length > 0;
        double[] zeros = zeros(parameters, at);
        double[] poles = poles(parameters, at);
        for (int i = 0; i < u.length; i++) {
            double top = zeros[0] + u[i] * (zeros[1] + u[i] * zeros[2]);
            double bottom = poles[0] + u[i] * (poles[1] + u[i] * poles[2]);
            logs[i] += Math.log(Math.max(Double.MIN_NORMAL, top) / Math.max(Double.MIN_NORMAL, bottom));
            if (!derive) {
                continue;
            }
            if (order == 1) {
                slopes[at][i] = (this == LOW_1 ? 2.0 : 0.0) - 2.0 * poles[0] / bottom;
                if (hasZeros) {
                    slopes[at + 1][i] = 2.0 * zeros[0] / top;
                }
                continue;
            }
            double ownHz = switch (this) { // dérivée du numérateur, quand il dépend des réglages des pôles
                case LOW_2 -> 4.0;
                case BAND_2 -> 2.0;
                default -> 0.0;
            };
            slopes[at][i] = ownHz - byHz(poles, u[i], bottom);
            slopes[at + 1][i] = (this == BAND_2 ? -2.0 : 0.0) - byQ(poles, u[i], bottom);
            if (hasZeros) {
                slopes[at + 2][i] = byHz(zeros, u[i], top);
                slopes[at + 3][i] = byQ(zeros, u[i], top);
            }
        }
    }

    /** @return d(ln P)/d(ln f_0) : f_0⁴ varie quatre fois plus vite que f_0, le terme en u deux fois */
    private static double byHz(double[] quadratic, double u, double value) {
        return (4.0 * quadratic[0] + 2.0 * quadratic[1] * u) / Math.max(Double.MIN_NORMAL, value);
    }

    /** @return d(ln P)/d(ln Q) : seul f_0²·u/Q² en dépend */
    private static double byQ(double[] quadratic, double u, double value) {
        double damping = quadratic[1] + 2.0 * Math.sqrt(quadratic[0]);
        return -2.0 * damping * u / Math.max(Double.MIN_NORMAL, value);
    }
}
