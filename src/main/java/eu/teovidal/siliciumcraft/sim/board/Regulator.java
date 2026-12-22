package eu.teovidal.siliciumcraft.sim.board;

/**
 * Régulateur linéaire présent sur chaque carte : il fabrique 5 V à partir du réseau (6 à 24 V).
 *
 * <pre>
 *   réseau ──►[ régulateur ]──► VCC = 5 V        I_réseau = I_carte + I_repos
 * </pre>
 *
 * Un régulateur linéaire laisse passer le même courant des deux côtés. La différence de tension part
 * en chaleur : à 24 V, une carte consomme 4 fois plus de puissance qu'à 6 V.
 */
public final class Regulator {

    /** Tension de sortie, en volts : celle des familles logiques TTL et CMOS du mod. */
    public static final double OUTPUT_V = 5.0;
    /** Chute minimale entre l'entrée et la sortie, en volts (régulateur à faible chute). */
    static final double DROPOUT_V = 0.5;
    /** Au-delà, il se coupe pour se protéger, en volts : 24 V, avec une marge. */
    public static final double MAX_INPUT_V = 26.0;
    /** Courant de repos, en ampères : la carte consomme un peu même quand rien ne bouge. */
    static final double QUIESCENT_A = 5.0e-3;

    private Regulator() {
    }

    /** @return la tension donnée à la carte, en volts */
    public static double outputV(double inputV) {
        return inputV > MAX_INPUT_V ? 0.0 : Math.clamp(inputV - DROPOUT_V, 0.0, OUTPUT_V);
    }

    /**
     * Résistance qui absorbe le même courant que la carte : le réseau d'énergie reste linéaire.
     *
     * @param inputV tension du réseau, en volts
     * @param powerW puissance consommée par la carte sous {@link #OUTPUT_V}, en watts
     */
    public static double inputOhm(double inputV, double powerW) {
        double currentA = powerW / OUTPUT_V + QUIESCENT_A;
        return Math.max(inputV, OUTPUT_V) / currentA; // 0 V avant le premier calcul du réseau
    }
}
