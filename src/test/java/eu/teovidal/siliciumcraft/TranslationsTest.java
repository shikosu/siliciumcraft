package eu.teovidal.siliciumcraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Une clé oubliée s'affiche telle quelle à l'écran : ce test la trouve sans lancer le jeu. */
class TranslationsTest {

    private static final Path SOURCES = Path.of("src/main/java/eu/teovidal/siliciumcraft");
    private static final Path LANG = Path.of("src/generated/resources/assets/siliciumcraft/lang");
    /** Clé écrite dans le code ; finie par un point, c'est un préfixe complété à l'exécution. */
    private static final Pattern KEY =
            Pattern.compile("\"((?:screen|message|tooltip)\\.siliciumcraft\\.[a-z0-9_.]*)\"");

    private static Set<String> keys(String language) throws IOException {
        String json = Files.readString(LANG.resolve(language + ".json"));
        return new TreeSet<>(JsonParser.parseString(json).getAsJsonObject().keySet());
    }

    @Test
    @DisplayName("Les deux langues ont les mêmes clés, et toutes celles du code sont traduites")
    void everyKeyIsTranslated() throws IOException {
        Set<String> french = keys("fr_fr");
        assertEquals(french, keys("en_us"));

        Set<String> missing = new TreeSet<>();
        int found = 0;
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")
                    && !path.toString().contains("datagen")).toList()) {
                Matcher matcher = KEY.matcher(Files.readString(file));
                while (matcher.find()) {
                    String key = matcher.group(1);
                    found++;
                    if (key.endsWith(".") ? french.stream().noneMatch(k -> k.startsWith(key))
                            : !french.contains(key)) {
                        missing.add(key);
                    }
                }
            }
        }
        assertTrue(found > 0, "aucune clé trouvée : le motif ne correspond plus au code");
        assertEquals(Set.of(), missing);
    }
}
