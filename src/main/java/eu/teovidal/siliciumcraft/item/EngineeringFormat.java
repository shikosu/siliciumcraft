package eu.teovidal.siliciumcraft.item;

import java.util.Locale;

/**
 * Affichage d'une grandeur en notation ingénieur, comme sur un multimètre : trois chiffres
 * significatifs et un préfixe (p, n, µ, m, k, M). Exemples : 480 mA, 11,2 V, 1,50 kW.
 *
 * <p>Classe sans import Minecraft, donc testable directement en JUnit.
 */
public final class EngineeringFormat {

    private static final String[] PREFIXES = {"p", "n", "µ", "m", "", "k", "M"};

    /** En dessous de 1 µ, on affiche 0 : ce ne sont que des arrondis de calcul. */
    private static final double SMALLEST_SHOWN = 1.0e-6;

    /** Seuil de {@link #formatFine} : t_pd et fuites d'une porte descendent en ns, nW ou pW. */
    private static final double SMALLEST_FINE = 1.0e-12;

    private EngineeringFormat() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param value  valeur en unité SI
     * @param unit   symbole de l'unité (« V », « A », « W »)
     * @param locale langue du lecteur : elle décide du séparateur décimal (virgule ou point)
     * @return la valeur mise en forme
     */
    public static String format(double value, String unit, Locale locale) {
        return format(value, unit, locale, SMALLEST_SHOWN);
    }

    /** Comme {@link #format(double, String, Locale)}, mais jusqu'au pico (fiche d'invention). */
    public static String formatFine(double value, String unit, Locale locale) {
        return format(value, unit, locale, SMALLEST_FINE);
    }

    private static String format(double value, String unit, Locale locale, double smallestShown) {
        if (Double.isNaN(value)) {
            return "— " + unit;
        }
        double magnitude = Math.abs(value);
        if (magnitude < smallestShown) {
            return "0 " + unit;
        }
        // Ramène la valeur entre 1 et 1000. Le seuil est 999,5 et non 1000 : 999,7 mA
        // s'arrondirait à « 1000 mA », on veut « 1,00 A ».
        double scaled = magnitude * 1.0e12;
        int prefix = 0;
        while (scaled >= 999.5 && prefix < PREFIXES.length - 1) {
            scaled /= 1000.0;
            prefix++;
        }
        // Trois chiffres significatifs ; 9,995 et 99,95 sont les seuils d'arrondi vers 10,0 et 100.
        int decimals = scaled < 9.995 ? 2 : scaled < 99.95 ? 1 : 0;
        String number = String.format(locale, "%." + decimals + "f", scaled);
        return (value < 0 ? "-" : "") + number + " " + PREFIXES[prefix] + unit;
    }
}
