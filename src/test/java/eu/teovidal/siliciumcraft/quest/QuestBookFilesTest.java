package eu.teovidal.siliciumcraft.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.quest.QuestBookFiles.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Le livre s'installe et se met à jour, mais n'écrase jamais le travail de quelqu'un. */
class QuestBookFilesTest {

    @TempDir
    private Path folder;
    private Path shipped;
    private Path target;
    private Path manifest;

    @BeforeEach
    void shipABook() throws IOException {
        shipped = folder.resolve("mod");
        target = folder.resolve("config/ftbquests/quests");
        manifest = folder.resolve("config/ftbquests/installed.sha256");
        put(shipped, "data.snbt", "{ version: 13 }");
        put(shipped, "chapters/start.snbt", "{ quests: [] }");
    }

    private static void put(Path root, String name, String text) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private QuestBookFiles files() {
        return new QuestBookFiles(shipped, target, manifest);
    }

    private Outcome install() throws IOException {
        return files().install();
    }

    private String installed(String name) throws IOException {
        return Files.readString(target.resolve(name));
    }

    @Test
    void installsOnce() throws IOException {
        assertEquals(Outcome.INSTALLED, install());
        assertEquals("{ quests: [] }", installed("chapters/start.snbt"));
        assertEquals(Outcome.UP_TO_DATE, install());
        assertOnlyTheBookRemains();
    }

    @Test
    void followsTheModWhenUntouched() throws IOException {
        install();
        put(shipped, "chapters/start.snbt", "{ quests: [1] }");
        put(shipped, "chapters/new.snbt", "{ }");
        Files.delete(shipped.resolve("data.snbt"));
        assertEquals(Outcome.UPDATED, install());
        assertEquals("{ quests: [1] }", installed("chapters/start.snbt"));
        assertTrue(Files.exists(target.resolve("chapters/new.snbt")));
        assertFalse(Files.exists(target.resolve("data.snbt")), "un fichier retiré du mod disparaît");
        assertOnlyTheBookRemains();
    }

    private void assertOnlyTheBookRemains() throws IOException {
        try (Stream<Path> files = Files.list(target.getParent())) {
            assertEquals(Set.of(target, manifest), files.collect(Collectors.toSet()), "dossiers de passage oubliés");
        }
    }

    /** Un joueur range son livre dans un autre dossier, suivi par git par exemple, et pose un lien. */
    @Test
    void neverReplacesALink() throws IOException {
        Path elsewhere = folder.resolve("my-quests");
        put(elsewhere, "chapters/mine.snbt", "{ mine: true }");
        Files.createDirectories(target.getParent());
        Files.createSymbolicLink(target, elsewhere);
        assertEquals(Outcome.KEPT, install());
        assertTrue(Files.isSymbolicLink(target));
        assertEquals("{ mine: true }", installed("chapters/mine.snbt"));
    }

    /** Coupure entre les deux changements de nom : plus de livre, mais des dossiers de passage. */
    @Test
    void recoversFromACutInTheMiddle() throws IOException {
        install();
        Files.move(target, target.resolveSibling("quests.siliciumcraft-old"));
        put(target.resolveSibling("quests.siliciumcraft-new"), "data.snbt", "{ version");
        assertEquals(Outcome.INSTALLED, install());
        assertEquals("{ version: 13 }", installed("data.snbt"));
        assertOnlyTheBookRemains();
    }

    @Test
    void neverTouchesAnEditedBook() throws IOException {
        install();
        put(target, "chapters/start.snbt", "{ mine: true }");
        put(shipped, "chapters/start.snbt", "{ quests: [1] }");
        assertEquals(Outcome.KEPT, install());
        assertEquals("{ mine: true }", installed("chapters/start.snbt"));
    }

    @Test
    void anAddedChapterCountsAsAnEdit() throws IOException {
        install();
        put(target, "chapters/mine.snbt", "{ }");
        put(shipped, "chapters/start.snbt", "{ quests: [1] }");
        assertEquals(Outcome.KEPT, install());
    }

    @Test
    void neverTouchesTheBookOfAModpack() throws IOException {
        put(target, "chapters/pack.snbt", "{ pack: true }");
        assertEquals(Outcome.KEPT, install());
        assertEquals("{ pack: true }", installed("chapters/pack.snbt"));
        assertFalse(Files.exists(target.resolve("data.snbt")));
    }

    /** Coupure entre la pose des fichiers et celle des empreintes : le livre reste reconnu comme le nôtre. */
    @Test
    void recoversALostManifest() throws IOException {
        install();
        Files.delete(manifest);
        assertEquals(Outcome.UP_TO_DATE, install());
        put(shipped, "data.snbt", "{ version: 14 }");
        assertEquals(Outcome.UPDATED, install());
    }

    /** Le lecteur réécrit ce qu'il lit : le livre reste le nôtre, et suit toujours le mod. */
    @Test
    void aRewrittenBookStillFollowsTheMod() throws IOException {
        install();
        assertTrue(files().seal(() -> rewrite("{\tquests: [ ]\t}")));
        assertEquals(Outcome.UP_TO_DATE, install());
        assertEquals("{\tquests: [ ]\t}", installed("chapters/start.snbt"), "sans nouvelle édition, on n'y touche pas");
        put(shipped, "chapters/start.snbt", "{ quests: [1] }");
        assertEquals(Outcome.UPDATED, install());
        assertEquals("{ quests: [1] }", installed("chapters/start.snbt"));
    }

    @Test
    void anEditBeforeTheRewritingIsNotSealed() throws IOException {
        install();
        put(target, "chapters/start.snbt", "{ mine: true }");
        assertFalse(files().seal(() -> rewrite("{ }")));
        assertEquals("{ mine: true }", installed("chapters/start.snbt"));
        assertEquals(Outcome.KEPT, install());
    }

    private void rewrite(String text) {
        try {
            put(target, "chapters/start.snbt", text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void anEmptyFolderIsFilled() throws IOException {
        Files.createDirectories(target.resolve("chapters"));
        assertEquals(Outcome.INSTALLED, install());
        assertTrue(Files.exists(target.resolve("data.snbt")));
    }
}
