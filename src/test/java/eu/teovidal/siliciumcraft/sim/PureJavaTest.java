package eu.teovidal.siliciumcraft.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Règle n° 1 de CLAUDE.md : les moteurs de simulation ne dépendent jamais de Minecraft. */
class PureJavaTest {

    /** Gradle lance les tests depuis la racine du projet. */
    private static final Path SIM = Path.of("src/main/java/eu/teovidal/siliciumcraft/sim");

    @Test
    @DisplayName("Aucun fichier de sim ne mentionne net.minecraft ni net.neoforged")
    void simNeverImportsMinecraft() throws IOException {
        try (Stream<Path> files = Files.walk(SIM)) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")).toList();
            assertTrue(sources.size() > 50, "le dossier de sim a-t-il été déplacé ?");
            List<Path> guilty = sources.stream().filter(PureJavaTest::mentionsMinecraft).toList();
            assertEquals(List.of(), guilty);
        }
    }

    private static boolean mentionsMinecraft(Path file) {
        try {
            String source = Files.readString(file);
            return source.contains("net.minecraft") || source.contains("net.neoforged");
        } catch (IOException unreadable) {
            throw new IllegalStateException(unreadable);
        }
    }
}
