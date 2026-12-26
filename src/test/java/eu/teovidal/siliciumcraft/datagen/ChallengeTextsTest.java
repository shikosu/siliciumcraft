package eu.teovidal.siliciumcraft.datagen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogSpec;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;

/** Les clés des défis sont composées à l'exécution : la recherche de {@code TranslationsTest} ne les voit pas. */
class ChallengeTextsTest {

    private static final String SCREEN = "screen.siliciumcraft.challenges.";

    private static void each(List<String> keys, String prefix, Enum<?>[] values) {
        for (Enum<?> value : values) {
            keys.add(SCREEN + prefix + value.name().toLowerCase(Locale.ROOT));
        }
    }

    @Test
    @DisplayName("Chaque défi, grandeur, règle et vérification a son texte")
    void everythingHasAText() {
        List<String> keys = new ArrayList<>();
        for (Challenge challenge : ChallengeCatalog.all()) {
            keys.add("challenge.siliciumcraft." + challenge.id());
            keys.add("challenge.siliciumcraft." + challenge.id() + ".goal");
            if (challenge.spec() instanceof AnalogSpec analog) {
                keys.add(SCREEN + "plan." + analog.supply().name().toLowerCase(Locale.ROOT));
            }
        }
        each(keys, "level.", Challenge.Level.values());
        each(keys, "metric.", Metric.values());
        each(keys, "rule.", ChallengeFailure.Rule.values());
        each(keys, "check.", ChallengeFailure.Check.values());
        each(keys, "not_started.", ChallengeOutcome.NotStarted.Reason.values());
        for (Metric metric : Metric.values()) {
            keys.add(SCREEN + "metric." + metric.name().toLowerCase(Locale.ROOT) + ".help");
        }
        Set<String> missing = new TreeSet<>(keys);
        missing.removeAll(ChallengeTexts.ALL.stream().map(ChallengeTexts.Text::key).collect(Collectors.toSet()));
        assertEquals(Set.of(), missing);
    }

    /** « 12 V » et « A + B » restent d'un seul tenant : l'espace y est insécable. */
    @Test
    @DisplayName("Aucune ligne ne peut couper une formule, ni un nombre de son unité")
    void formulasHoldTogether() {
        Pattern breakable = Pattern.compile("\\d (%|(ms|mA|dB|[mk]?(V|Hz|Ω))(?!\\w))|[=+<>-] | [=+<>:;!?»]");
        for (ChallengeTexts.Text text : ChallengeTexts.ALL) {
            if (text.key().startsWith("challenge.") && !text.key().endsWith(".goal")) {
                continue; // un nom tient toujours sur une ligne
            }
            assertFalse(breakable.matcher(text.french()).find(), text.french());
            assertFalse(breakable.matcher(text.english()).find(), text.english());
        }
    }
}
