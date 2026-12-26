package eu.teovidal.siliciumcraft.client.canvas;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valeurs saisies avec un préfixe SI : « 4.7k », « 10n », « 1 µF », « 2,2meg ». Comme en SI, « m » vaut
 * milli et « M » méga (« meg » est aussi accepté, comme dans LTspice). Sans import Minecraft.
 */
public final class SiValue {

    private static final Pattern NUMBER = Pattern.compile(
            "([+-]?(?:\\d+(?:[.,]\\d*)?|[.,]\\d+)(?:[eE][+-]?\\d+)?)\\s*((?i:meg)|[pnuµμmkKMG])?");
    private static final String PREFIXES = "fpnµm kMG";
    /** Rang de l'unité sans préfixe dans {@link #PREFIXES}. */
    private static final int NO_PREFIX = 5;
    private static final int DIGITS = 4;

    private SiValue() {
    }

    /**
     * @param text saisie du joueur
     * @param unit unité du paramètre, tolérée après le nombre (peut être vide)
     * @return la valeur en unité SI ; vide si la saisie est illisible
     */
    public static OptionalDouble parse(String text, String unit) {
        String body = text.strip();
        if (!unit.isEmpty() && body.toLowerCase(Locale.ROOT).endsWith(unit.toLowerCase(Locale.ROOT))) {
            body = body.substring(0, body.length() - unit.length()).strip();
        } else if (unit.equals("Ω") && body.toLowerCase(Locale.ROOT).endsWith("ohm")) {
            body = body.substring(0, body.length() - 3).strip();
        }
        Matcher match = NUMBER.matcher(body);
        if (!match.matches()) {
            return OptionalDouble.empty();
        }
        int exponent = 0;
        String prefix = match.group(2);
        if (prefix != null) {
            exponent = switch (prefix) {
                case "p" -> -12;
                case "n" -> -9;
                case "u", "µ", "μ" -> -6;
                case "m" -> -3;
                case "k", "K" -> 3;
                case "M" -> 6;
                case "G" -> 9;
                default -> 6; // « meg », quelle que soit la casse
            };
        }
        // BigDecimal : « 10n » donne exactement le double 1.0E-8.
        return OptionalDouble.of(new BigDecimal(match.group(1).replace(',', '.'))
                .scaleByPowerOfTen(exponent).doubleValue());
    }

    /** @return la valeur avec son préfixe, sur 4 chiffres significatifs au plus : « 4.7k » */
    public static String format(double value) {
        if (value == 0.0 || !Double.isFinite(value)) {
            return "0";
        }
        BigDecimal rounded = BigDecimal.valueOf(value).round(new MathContext(DIGITS));
        int magnitude = rounded.precision() - rounded.scale() - 1;
        int group = Math.clamp(Math.floorDiv(magnitude, 3), -NO_PREFIX, PREFIXES.length() - 1 - NO_PREFIX);
        String number = rounded.scaleByPowerOfTen(-3 * group).stripTrailingZeros().toPlainString();
        return group == 0 ? number : number + PREFIXES.charAt(group + NO_PREFIX);
    }
}
