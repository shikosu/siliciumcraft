package eu.teovidal.siliciumcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;

class TableLayoutTest {

    /** On voit un pixel de plus : la largeur d'un texte compte le blanc qui suit sa dernière lettre. */
    private static final int MIN_GAP = 3;

    @Test
    @DisplayName("Un même écart partout, le plus grand qui tienne, et un plafond")
    void spreadsTheRoom() {
        // 90 − (30 + 20) − 20 = 20 de libre, pour deux écarts.
        assertEquals(new TableLayout(10, List.of(60, 90)), TableLayout.of(90, List.of(new int[] {30, 20, 20})));
        // Une valeur large à côté d'un intitulé court ne prend rien aux autres lignes.
        assertEquals(new TableLayout(10, List.of(60, 90)),
                TableLayout.of(90, List.of(new int[] {30, 20, 20}, new int[] {10, 40, 5})));
        assertEquals(new TableLayout(TableLayout.MAX_GAP, List.of(500 - 20 - TableLayout.MAX_GAP, 500)),
                TableLayout.of(500, List.of(new int[] {30, 20, 20})));
        assertEquals(0, TableLayout.of(50, List.of(new int[] {30, 20, 20})).gap());
    }

    /** Les plus larges valeurs de chaque grandeur ; les chiffres ont tous la même largeur, le point et la virgule aussi. */
    private static String widest(Metric metric) {
        return switch (metric) {
            case PARTS -> "122880";
            case DELAY -> "88,8 ns";
            case FREQUENCY -> "8,88 MHz";
            case ENERGY -> "88,8 nJ";
            case ERROR -> "0,0888 %";
            case REJECTION -> "88,8 dB";
            case POWER -> "88,8 mW";
        };
    }

    @Test
    @DisplayName("Tableau des résultats dans une fenêtre de 320 pixels : les colonnes ne se touchent pas")
    void resultsFitTheNarrowestWindow() throws IOException {
        VanillaFont font = new VanillaFont();
        for (String language : List.of("fr_fr", "en_us")) {
            JsonObject texts = JsonParser.parseReader(new InputStreamReader(
                    open("siliciumcraft/lang/" + language + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Challenge challenge : ChallengeCatalog.all()) {
                List<int[]> rows = new ArrayList<>();
                rows.add(Stream.of("measure", "obtained", "reference", "before")
                        .mapToInt(column -> font.width(text(texts, "column." + column))).toArray());
                for (Metric metric : challenge.metrics()) {
                    int value = font.width(widest(metric));
                    rows.add(new int[] {font.width(text(texts, "metric." + metric.name().toLowerCase(Locale.ROOT))),
                            value, value, value});
                }
                int gap = TableLayout.of(ChallengeScreen.NARROWEST_TEXT, rows).gap();
                assertTrue(gap >= MIN_GAP, language + ", " + challenge.id() + " : écart de " + gap);
            }
        }
    }

    private static String text(JsonObject texts, String key) {
        return texts.get("screen.siliciumcraft.challenges." + key).getAsString();
    }

    private static InputStream open(String asset) {
        return TableLayoutTest.class.getResourceAsStream("/assets/" + asset);
    }

    /** Largeurs de la police du jeu, lues dans son image comme il le fait : la dernière colonne peinte, plus un blanc. */
    private static final class VanillaFont {

        private static final int CELL = 8;
        private static final int SPACE = 4;
        private final BufferedImage image;

        VanillaFont() throws IOException {
            image = ImageIO.read(open("minecraft/textures/font/ascii.png"));
        }

        /** Une lettre accentuée a la largeur de sa lettre nue. */
        int width(String text) {
            return Normalizer.normalize(text, Normalizer.Form.NFD).chars().filter(c -> Character.getType(c)
                    != Character.NON_SPACING_MARK).map(this::advance).sum();
        }

        private int advance(int character) {
            if (character == ' ') {
                return SPACE;
            }
            for (int x = CELL - 1; x >= 0; x--) {
                for (int y = 0; y < CELL; y++) {
                    if (image.getRGB(character % 16 * CELL + x, character / 16 * CELL + y) >>> 24 != 0) {
                        return x + 2;
                    }
                }
            }
            throw new IllegalArgumentException("caractère vide : " + (char) character);
        }
    }
}
