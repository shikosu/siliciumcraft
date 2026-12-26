package eu.teovidal.siliciumcraft.client.screen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogSpec;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.LogicSpec;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Phrases et nombres des défis, dans la langue du joueur. */
public final class ChallengeWording {

    static final String PREFIX = "screen.siliciumcraft.challenges.";
    private static final String CHALLENGE = "challenge.siliciumcraft.";

    /** Unités sans préfixe : on n'écrit pas « 446 m% ». */
    private static final List<String> PLAIN_UNITS = List.of("", "%", "dB");
    /** Les mesures ont 3 chiffres significatifs ; le quatrième efface l'arrondi binaire. */
    private static final MathContext PLAIN_DIGITS = new MathContext(4);
    private static final Pattern DECIMAL_POINT = Pattern.compile("(?<=\\d)\\.(?=\\d)");
    private static final char NO_BREAK_SPACE = '\u00A0';

    private ChallengeWording() {
        // Classe utilitaire : pas d'instance.
    }

    static MutableComponent text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static MutableComponent name(Challenge challenge) {
        return Component.translatable(CHALLENGE + challenge.id());
    }

    static Component goal(Challenge challenge) {
        return Component.translatable(CHALLENGE + challenge.id() + ".goal");
    }

    static Component level(Challenge challenge) {
        return text("level." + key(challenge.level()));
    }

    /** @return le plan à présenter : logique, ou électronique dans la bonne technologie */
    static Component plan(Challenge challenge) {
        return switch (challenge.spec()) {
            case LogicSpec logic -> text(logic.behaviour() instanceof LogicSpec.Sequential
                    ? "plan.sequential" : "plan.combinational");
            case AnalogSpec analog -> text("plan." + key(analog.supply()));
        };
    }

    /** @return le nom court d'une grandeur : il tient dans une colonne */
    static Component metric(Metric metric) {
        return text("metric." + key(metric));
    }

    static Component metricHelp(Metric metric) {
        return text("metric." + key(metric) + ".help");
    }

    // ---- Nombres --------------------------------------------------------------------------------

    static String value(Metric metric, double value) {
        return metric == Metric.PARTS ? Long.toString(Math.round(value))
                : value(value * metric.displayFactor(), metric.unit());
    }

    /**
     * Un nombre dans une phrase, son unité avec lui : Minecraft ne coupe une ligne qu'aux espaces ordinaires. Une
     * virgule suivie d'une espace sépare deux nombres, et peut finir la ligne.
     */
    private static String tied(String text) {
        return text.replace(' ', NO_BREAK_SPACE).replace("," + NO_BREAK_SPACE, ", ");
    }

    private static String value(double value, String unit) {
        if (!Double.isFinite(value)) {
            return "—";
        }
        if (!PLAIN_UNITS.contains(unit)) {
            return EngineeringFormat.formatFine(value, unit, InventionReportScreen.locale());
        }
        String number = localized(new BigDecimal(value).round(PLAIN_DIGITS).stripTrailingZeros().toPlainString());
        return unit.isEmpty() ? number : number + " " + unit;
    }

    /** « VCC = 4.5 V » devient « VCC = 4,5 V » dans les langues à virgule. */
    private static String localized(String text) {
        char separator = DecimalFormatSymbols.getInstance(InventionReportScreen.locale()).getDecimalSeparator();
        return DECIMAL_POINT.matcher(text).replaceAll(Matcher.quoteReplacement(String.valueOf(separator)));
    }

    // ---- Réponses du banc --------------------------------------------------------------------------

    /** @return pourquoi l'essai a échoué, une ligne par idée */
    static List<Component> failure(ChallengeFailure failure) {
        List<Component> lines = new ArrayList<>();
        switch (failure) {
            case ChallengeFailure.Refused refused -> {
                lines.add(text("refused"));
                lines.add(InventionReportScreen.issueText(refused.issue()));
            }
            case ChallengeFailure.Broken broken -> {
                lines.add(text("rule." + key(broken.rule())));
                if (!broken.detail().isEmpty()) {
                    lines.add(text("detail", localized(broken.detail())));
                }
            }
            case ChallengeFailure.WrongOutput wrong -> {
                lines.add(text("wrong_output"));
                if (wrong.cycle() != ChallengeFailure.WrongOutput.NO_CYCLE) {
                    lines.add(text("cycle", wrong.cycle()));
                }
                lines.add(text("inputs", wrong.inputs()));
                lines.add(text("expected", wrong.expected()));
                lines.add(text("obtained", wrong.obtained()));
            }
            case ChallengeFailure.OutOfRange range -> {
                String unit = range.check().unit();
                lines.add(Double.isFinite(range.value())
                        ? text("measured", text("check." + key(range.check())), tied(value(range.value(), unit)))
                        : text("not_found", text("check." + key(range.check()))));
                lines.add(allowed(range, unit));
                condition(lines, range.condition());
            }
            case ChallengeFailure.Burnt burnt -> {
                lines.add(text("burnt", burnt.ref(), tied(value(burnt.value(), burnt.unit())),
                        tied(value(burnt.limit(), burnt.unit()))));
                condition(lines, burnt.condition());
            }
        }
        return lines;
    }

    private static Component allowed(ChallengeFailure.OutOfRange range, String unit) {
        if (Double.isInfinite(range.min())) {
            return text("at_most", tied(value(range.max(), unit)));
        }
        return Double.isInfinite(range.max()) ? text("at_least", tied(value(range.min(), unit)))
                : text("between", tied(value(range.min(), unit)), tied(value(range.max(), unit)));
    }

    private static void condition(List<Component> lines, String condition) {
        if (!condition.isEmpty()) {
            lines.add(text("condition", tied(localized(condition))));
        }
    }

    /** @return l'état d'un essai en une phrase */
    static Component verdict(ChallengeOutcome outcome) {
        return switch (outcome) {
            case ChallengeOutcome.Passed passed -> text("passed");
            case ChallengeOutcome.Failed failed -> text("failed");
            case ChallengeOutcome.Crashed crashed -> text("crashed");
            case ChallengeOutcome.NotStarted notStarted -> text("not_started." + key(notStarted.reason()));
        };
    }

    /** @return l'annonce d'un résultat arrivé quand l'écran était déjà fermé */
    public static Component notice(Challenge challenge, ChallengeOutcome outcome) {
        return text("notice", name(challenge), verdict(outcome));
    }
}
