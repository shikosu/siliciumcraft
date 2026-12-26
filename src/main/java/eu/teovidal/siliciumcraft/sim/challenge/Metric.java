package eu.teovidal.siliciumcraft.sim.challenge;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Grandeur sur laquelle les circuits d'un défi se comparent. Chaque grandeur a son record et son classement :
 * il n'y a pas de note globale, qui mélangerait des picosecondes et des transistors.
 *
 * <p>Deux mesures sont comparées après arrondi ({@link #round}) : un écart plus petit que la précision du
 * banc n'est pas un progrès, et deux circuits équivalents sont à égalité.
 */
public enum Metric {
    /** Composants à souder ; pour une porte CMOS, ce sont ses transistors. Sans unité. */
    PARTS(false, 1.0, "", 1.0),
    /** Chemin critique d'un circuit combinatoire, en secondes. */
    DELAY(false, 1.0e-12, "s", 1.0),
    /** Plus haute fréquence d'horloge d'un circuit séquentiel, en hertz. */
    FREQUENCY(true, 1.0e-3, "Hz", 1.0),
    /** Énergie moyenne d'une opération (un calcul, ou un cycle d'horloge), en joules. */
    ENERGY(false, 1.0e-15, "J", 1.0),
    /**
     * Plus grand écart relatif à la valeur demandée, toutes conditions confondues. Le plancher de 0,01 %
     * est la précision du solveur : au-dessous, deux montages sont aussi justes l'un que l'autre.
     */
    ERROR(false, 1.0e-4, "%", 100.0),
    /** Affaiblissement de ce qu'un filtre doit couper, en décibels. */
    REJECTION(true, 0.1, "dB", 1.0),
    /** Puissance fournie par l'alimentation, en watts. */
    POWER(false, 1.0e-9, "W", 1.0);

    /** Chiffres significatifs gardés pour comparer deux mesures. */
    private static final MathContext PRECISION = new MathContext(3, RoundingMode.HALF_EVEN);

    private final boolean higherIsBetter;
    private final double floor;
    private final String unit;
    private final double displayFactor;

    Metric(boolean higherIsBetter, double floor, String unit, double displayFactor) {
        this.higherIsBetter = higherIsBetter;
        this.floor = floor;
        this.unit = unit;
        this.displayFactor = displayFactor;
    }

    public boolean higherIsBetter() {
        return higherIsBetter;
    }

    /** @return l'unité affichée, vide pour un nombre de composants */
    public String unit() {
        return unit;
    }

    /** @return par quoi multiplier la mesure (en unité SI) pour l'afficher dans {@link #unit()} */
    public double displayFactor() {
        return displayFactor;
    }

    /**
     * @param raw mesure du banc, en unité SI
     * @return la valeur enregistrée : 3 chiffres significatifs, jamais sous le plancher de la grandeur ;
     *         un nombre de composants reste exact
     */
    public double round(double raw) {
        if (!Double.isFinite(raw)) {
            throw new IllegalArgumentException(this + " : mesure impossible, " + raw);
        }
        if (raw <= floor) {
            return floor;
        }
        return this == PARTS ? Math.rint(raw) : new BigDecimal(raw).round(PRECISION).doubleValue();
    }

    /** @return négatif si {@code a} est meilleur que {@code b}, 0 à égalité */
    public int compare(double a, double b) {
        return higherIsBetter ? Double.compare(b, a) : Double.compare(a, b);
    }

    public boolean isBetter(double candidate, double than) {
        return compare(candidate, than) < 0;
    }
}
