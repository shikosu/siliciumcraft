package eu.teovidal.siliciumcraft.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.minecraft.client.Minecraft;

/** Le dossier {@code siliciumcraft/programs} du jeu, où le joueur range ses programmes. */
public final class ProgramFolder {

    private static final int MAX_LISTED = 200;

    private ProgramFolder() {
        // Classe utilitaire : pas d'instance.
    }

    public static Path path() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(SiliciumCraft.MODID).resolve("programs");
    }

    /** Hors du dossier listé par l'import. */
    private static Path drafts() {
        return path().resolveSibling("drafts");
    }

    public static Optional<ProgramDraft> readDraft() {
        try {
            return ProgramDraft.read(drafts());
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Brouillon illisible", failure);
            return Optional.empty();
        }
    }

    /** @return {@code false} si le disque refuse */
    public static boolean writeDraft(ProgramDraft draft) {
        try {
            draft.write(drafts());
            return true;
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Brouillon non écrit", failure);
            return false;
        }
    }

    public static void deleteDraft() {
        try {
            ProgramDraft.delete(drafts());
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Brouillon non effacé", failure);
        }
    }

    /** @return les fichiers du dossier, créé s'il manque, par ordre alphabétique */
    public static List<Path> list() {
        try {
            Files.createDirectories(path());
            try (Stream<Path> files = Files.list(path())) {
                return files.filter(Files::isRegularFile).sorted().limit(MAX_LISTED).toList();
            }
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Dossier des programmes illisible", failure);
            return List.of();
        }
    }

    /** Un texte source se reconnaît à son extension ; tout autre fichier est un programme compilé. */
    public static boolean isSource(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".s") || name.endsWith(".asm") || name.endsWith(".txt");
    }
}
