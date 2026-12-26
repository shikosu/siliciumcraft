package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Tranche d'un bus : les bits {@code high} à {@code low}, bit de poids fort d'abord, comme en Verilog.
 *
 * <p>Sa broche a autant de bits qu'elle, ou un seul si elle est <b>liée</b> ({@code tied}) : tous les
 * bits de la tranche sont alors reliés à ce même fil. C'est l'extension de signe (« 31:12×1 ») et le
 * zéro d'un décalage constant.
 */
public record Slice(int high, int low, boolean tied) {

    /** Autant de tranches au plus que de bits dans le plus large des bus. */
    public static final int MAX_SLICES = LogicLimits.MAX_WIDTH;
    /** Texte le plus long que l'on lise : {@value #MAX_SLICES} tranches « 31:31×1, » et de la marge. */
    public static final int MAX_TEXT = 12 * MAX_SLICES;

    /** « 7 », « 31:20 » ou « 31:12×1 » ; « x » et « * » valent « × », plus faciles à taper. */
    private static final Pattern TOKEN =
            Pattern.compile("(\\d{1,2})(?:\\s*:\\s*(\\d{1,2}))?(\\s*[×xX*]\\s*1)?");

    /** Pourquoi un texte est refusé. */
    public enum Fault {
        /** Ni « n », ni « haut:bas », suivi au plus de « ×1 ». */
        SYNTAX,
        /** Le bit de poids fort s'écrit en premier. */
        ORDER,
        /** Bit qui n'existe pas sur ce bus. */
        RANGE,
        /** Plus de {@value #MAX_SLICES} tranches. */
        TOO_MANY
    }

    /**
     * Résultat de la lecture d'un texte.
     *
     * @param slices tranches lues ; vide si le texte est vide ou refusé
     * @param fault  {@code null} si le texte est accepté
     * @param token  le morceau en cause
     */
    public record Parsed(List<Slice> slices, Fault fault, String token) {

        public Parsed {
            slices = List.copyOf(slices);
        }

        private static Parsed refused(Fault fault, String token) {
            return new Parsed(List.of(), fault, token);
        }
    }

    /** @return {@code true} si ces bits existent sur un bus de {@code busWidth} bits */
    public boolean fits(int busWidth) {
        return 0 <= low && low <= high && high < busWidth;
    }

    /** @return le nombre de bits du bus touchés */
    public int bits() {
        return high - low + 1;
    }

    /** @return la largeur de la broche */
    public int pinWidth() {
        return tied ? 1 : bits();
    }

    /** @return le texte de la tranche, tel que le joueur l'écrit */
    public String text() {
        return (high == low ? Integer.toString(high) : high + ":" + low) + (tied ? "×1" : "");
    }

    public static String format(List<Slice> slices) {
        return slices.stream().map(Slice::text).collect(Collectors.joining(", "));
    }

    /**
     * Lit une liste « 31:20, 19:15, 11:7 ». Un texte vide donne une liste vide, sans faute.
     *
     * @param busWidth largeur du bus découpé
     */
    public static Parsed parse(String text, int busWidth) {
        String body = text.strip();
        if (body.isEmpty()) {
            return new Parsed(List.of(), null, "");
        }
        if (body.length() > MAX_TEXT) {
            return Parsed.refused(Fault.TOO_MANY, "");
        }
        List<Slice> slices = new ArrayList<>();
        for (String raw : body.split(",", -1)) {
            String token = raw.strip();
            Matcher matcher = TOKEN.matcher(token);
            if (!matcher.matches()) {
                return Parsed.refused(Fault.SYNTAX, token);
            }
            int high = Integer.parseInt(matcher.group(1));
            int low = matcher.group(2) == null ? high : Integer.parseInt(matcher.group(2));
            if (high < low) {
                return Parsed.refused(Fault.ORDER, token);
            }
            if (high >= busWidth) {
                return Parsed.refused(Fault.RANGE, token);
            }
            if (slices.size() == MAX_SLICES) {
                return Parsed.refused(Fault.TOO_MANY, token);
            }
            slices.add(new Slice(high, low, matcher.group(3) != null));
        }
        return new Parsed(slices, null, "");
    }
}
