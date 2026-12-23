package eu.teovidal.siliciumcraft.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Brouillon de l'éditeur de programme : le texte pas encore enregistré, gardé sur le disque du joueur pour
 * survivre à un écran fermé de force (dégâts, mort, déconnexion, plantage). Il n'y en a qu'un : l'éditeur ne
 * s'ouvre pas tant que le joueur n'a pas choisi de le reprendre ou de l'ignorer.
 *
 * <p>Fichier en UTF-8 : le nom sur la première ligne, puis le texte.
 *
 * <p>Classe sans import Minecraft, testée en JUnit.
 */
public record ProgramDraft(String name, String text) {

    private static final String FILE = "editor.draft";

    /** Écrit à côté puis renommé : une coupure laisse l'ancien brouillon entier. */
    public void write(Path folder) throws IOException {
        Files.createDirectories(folder);
        Path partial = folder.resolve(FILE + ".part");
        Files.writeString(partial, name.replace('\n', ' ') + "\n" + text, StandardCharsets.UTF_8);
        try {
            Files.move(partial, folder.resolve(FILE), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(partial, folder.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** @return le brouillon ; vide s'il n'y en a pas */
    public static Optional<ProgramDraft> read(Path folder) throws IOException {
        Path file = folder.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        String content = Files.readString(file, StandardCharsets.UTF_8);
        int end = content.indexOf('\n');
        return end < 0 ? Optional.empty()
                : Optional.of(new ProgramDraft(content.substring(0, end), content.substring(end + 1)));
    }

    public static void delete(Path folder) throws IOException {
        Files.deleteIfExists(folder.resolve(FILE));
    }
}
