package eu.teovidal.siliciumcraft.sim.display;

/**
 * Consommation d'un afficheur : chaque LED allumée prend I = (VCC − Vf) / R, et l'électronique du bloc un petit courant
 * fixe. Vu du réseau, l'afficheur est la résistance qui absorbe cette puissance à la tension nominale.
 */
public final class LedSupply {

    /** Tension nominale, en volts : celle des autres appareils du réseau. */
    public static final double NOMINAL_V = 12.0;
    /** Tension en dessous de laquelle l'afficheur s'éteint, en volts (comme le rack de synthé). */
    public static final double MIN_V = 9.0;
    /** Seuil direct d'une LED rouge, en volts (fiches usuelles : 1,8 à 2,2 V). */
    public static final double LED_FORWARD_V = 2.0;
    /** Résistance série d'un segment, en ohms : 10 mA sous 12 V. */
    public static final double SEGMENT_OHM = 1000.0;
    /** Résistance série d'un point de matrice, en ohms : 5 mA sous 12 V. */
    public static final double DOT_OHM = 2000.0;
    /** Courant de l'électronique du bloc (registre, commande), en ampères. */
    public static final double IDLE_A = 0.005;

    private LedSupply() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le courant absorbé à la tension nominale, en ampères */
    public static double currentA(int litLeds, double seriesOhm) {
        return IDLE_A + litLeds * (NOMINAL_V - LED_FORWARD_V) / seriesOhm;
    }

    /** @return la résistance équivalente présentée au réseau, en ohms */
    public static double loadOhm(int litLeds, double seriesOhm) {
        return NOMINAL_V / currentA(litLeds, seriesOhm);
    }
}
