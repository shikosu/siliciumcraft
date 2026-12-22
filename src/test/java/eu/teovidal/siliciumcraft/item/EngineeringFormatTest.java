package eu.teovidal.siliciumcraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests de l'affichage du multimètre. */
class EngineeringFormatTest {

    private static String french(double value, String unit) {
        return EngineeringFormat.format(value, unit, Locale.FRANCE);
    }

    @Test
    @DisplayName("Trois chiffres significatifs et le bon préfixe")
    void threeSignificantDigits() {
        assertEquals("11,2 V", french(11.2208, "V"));
        assertEquals("779 mA", french(0.77922, "A"));
        assertEquals("8,74 W", french(8.7435, "W"));
        assertEquals("1,50 kW", french(1500.0, "W"));
        assertEquals("2,00 MW", french(2.0e6, "W"));
        assertEquals("230 V", french(230.0, "V"));
        assertEquals("35,0 µA", french(35.0e-6, "A"));
    }

    @Test
    @DisplayName("L'arrondi change de préfixe : 999,7 mA s'affiche 1,00 A")
    void roundingCrossesPrefix() {
        assertEquals("999 mA", french(0.9994, "A"));
        assertEquals("1,00 A", french(0.9997, "A"));
        assertEquals("10,0 V", french(9.996, "V"));
        assertEquals("100 V", french(99.96, "V"));
    }

    @Test
    @DisplayName("Zéro, bruit de calcul, valeur négative et NaN")
    void specialValues() {
        assertEquals("0 V", french(0.0, "V"));
        assertEquals("0 A", french(-3.0e-13, "A"));
        assertEquals("-8,00 A", french(-8.0, "A"));
        assertEquals("— W", french(Double.NaN, "W"));
    }

    @Test
    @DisplayName("Séparateur décimal selon la langue du joueur")
    void decimalSeparatorFollowsLocale() {
        assertEquals("11.2 V", EngineeringFormat.format(11.2208, "V", Locale.forLanguageTag("en-us")));
        assertEquals("11,2 V", EngineeringFormat.format(11.2208, "V", Locale.forLanguageTag("fr-fr")));
    }
}
