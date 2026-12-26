package eu.teovidal.siliciumcraft.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Largeur d'un texte dans la police du jeu, sans lancer le jeu. Un caractère va jusqu'à sa dernière colonne non vide,
 * plus un pixel de blanc : la règle des polices en image. Les autres viennent d'Unifont, comptés à leur largeur maximale.
 */
public final class GameFont {

    private static final String ASSETS = "/assets/minecraft/";
    private static final int UNIFONT_WIDTH = 9;
    private static final Map<Integer, Integer> WIDTHS = load();

    /** Les deux langues du mod. */
    public static final List<Locale> LANGUAGES = List.of(Locale.US, Locale.FRANCE);

    private GameFont() {
    }

    private static InputStream open(String path) {
        InputStream stream = GameFont.class.getResourceAsStream(ASSETS + path);
        if (stream == null) {
            throw new IllegalStateException("Ressource du jeu absente du classpath de test : " + path);
        }
        return stream;
    }

    private static Map<Integer, Integer> load() {
        Map<Integer, Integer> widths = new HashMap<>();
        try (InputStreamReader reader = new InputStreamReader(open("font/include/default.json"),
                StandardCharsets.UTF_8)) {
            JsonArray providers = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("providers");
            for (JsonElement element : providers) {
                JsonObject provider = element.getAsJsonObject();
                BufferedImage image;
                try (InputStream png = open("textures/" + provider.get("file").getAsString()
                        .replace("minecraft:", ""))) {
                    image = ImageIO.read(png);
                }
                JsonArray rows = provider.getAsJsonArray("chars");
                int cellHeight = image.getHeight() / rows.size();
                for (int row = 0; row < rows.size(); row++) {
                    int[] letters = rows.get(row).getAsString().codePoints().toArray();
                    int cellWidth = image.getWidth() / letters.length;
                    for (int column = 0; column < letters.length; column++) {
                        widths.putIfAbsent(letters[column],
                                lastColumn(image, column * cellWidth, row * cellHeight, cellWidth, cellHeight) + 1);
                    }
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        widths.put((int) ' ', 4);
        return widths;
    }

    /** @return le nombre de colonnes jusqu'à la dernière qui n'est pas transparente */
    private static int lastColumn(BufferedImage image, int left, int top, int width, int height) {
        for (int x = width - 1; x >= 0; x--) {
            for (int y = 0; y < height; y++) {
                if (image.getRGB(left + x, top + y) >>> 24 != 0) {
                    return x + 1;
                }
            }
        }
        return 0;
    }

    /** @return la largeur du texte, en pixels d'interface */
    public static int width(String text) {
        return text.codePoints().map(letter -> WIDTHS.getOrDefault(letter, UNIFONT_WIDTH)).sum();
    }

    /** @return le nombre de lignes du texte coupé aux espaces, comme le fait le jeu */
    public static int lines(String text, int maxWidth) {
        int lines = 0;
        for (String paragraph : text.split("\n")) {
            int used = 0;
            lines++;
            for (String word : paragraph.split(" ")) {
                int wide = width(word);
                if (wide > maxWidth) {
                    throw new IllegalArgumentException("Mot plus large que la ligne : " + word);
                }
                if (used > 0 && used + width(" ") + wide > maxWidth) {
                    lines++;
                    used = 0;
                }
                used += (used > 0 ? width(" ") : 0) + wide;
            }
        }
        return lines;
    }

    /** @return le texte traduit de cette clé, ses arguments en place, comme à l'écran */
    public static String translate(Locale language, String key, Object... arguments) {
        String text = Translations.of(language).get(key).getAsString();
        return String.format(language, text, arguments);
    }

    /** Fichiers de langue générés. */
    private static final class Translations {
        private static final Map<Locale, JsonObject> LOADED = new HashMap<>();

        static JsonObject of(Locale language) {
            return LOADED.computeIfAbsent(language, each -> {
                Path file = Path.of("src/generated/resources/assets/siliciumcraft/lang",
                        each.toString().toLowerCase(Locale.ROOT) + ".json");
                try {
                    return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            });
        }
    }
}
