package eu.teovidal.siliciumcraft.datagen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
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
}
