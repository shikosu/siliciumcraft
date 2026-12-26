package eu.teovidal.siliciumcraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgramDraftTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("Écrit, relu à l'identique, remplacé puis effacé")
    void roundTrip() throws IOException {
        Path drafts = folder.resolve("drafts");
        assertTrue(ProgramDraft.read(drafts).isEmpty());
        ProgramDraft draft = new ProgramDraft("essai.s", "# répond\n\n    nop\n");
        new ProgramDraft("ancien", "x").write(drafts);
        draft.write(drafts);
        assertEquals(Optional.of(draft), ProgramDraft.read(drafts));
        try (var files = Files.list(drafts)) {
            assertEquals(1, files.count(), "fichier partiel oublié");
        }
        ProgramDraft.delete(drafts);
        ProgramDraft.delete(drafts);
        assertTrue(ProgramDraft.read(drafts).isEmpty());
    }

    @Test
    @DisplayName("Nom vide et texte vide restent distincts d'une absence")
    void empty() throws IOException {
        new ProgramDraft("", "").write(folder);
        assertEquals(Optional.of(new ProgramDraft("", "")), ProgramDraft.read(folder));
    }
}
