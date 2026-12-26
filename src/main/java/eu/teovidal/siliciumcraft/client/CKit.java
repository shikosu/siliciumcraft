package eu.teovidal.siliciumcraft.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Le kit C livré avec le mod : de quoi compiler un programme avec GCC ou Clang. Il s'écrit dans un
 * sous-dossier de {@code siliciumcraft/programs}, et son Makefile remonte le résultat d'un cran, là où
 * « Importer » regarde.
 */
public final class CKit {

    public static final String FOLDER = "c-kit";
    public static final List<String> FILES = List.of("LISEZMOI.md", "README.md", "Makefile", "crt0.s", "link.ld",
            "siliciumcraft.h", "runtime.c", "main.c");
    private static final String RESOURCES = "/assets/siliciumcraft/ckit/";

    private CKit() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param written fichiers créés
     * @param kept    fichiers déjà là et différents de l'original, laissés tels quels
     */
    public record Result(int written, int kept) {
    }

    /** @return le contenu d'origine d'un fichier du kit */
    public static byte[] original(String name) throws IOException {
        try (InputStream stream = CKit.class.getResourceAsStream(RESOURCES + name)) {
            if (stream == null) {
                throw new IOException("Fichier absent du mod : " + name);
            }
            return stream.readAllBytes();
        }
    }

    /**
     * Écrit les fichiers qui manquent. Un fichier présent n'est <b>jamais</b> réécrit : le joueur y a
     * peut-être travaillé.
     *
     * @param programs dossier des programmes, créé s'il manque
     */
    public static Result write(Path programs) throws IOException {
        Path folder = Files.createDirectories(programs.resolve(FOLDER));
        int written = 0;
        int kept = 0;
        for (String name : FILES) {
            Path file = folder.resolve(name);
            byte[] content = original(name);
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    Files.write(file, content, StandardOpenOption.CREATE_NEW);
                    written++;
                    continue;
                } catch (FileAlreadyExistsException appeared) {
                    // Créé entre-temps : traité comme les autres fichiers présents.
                }
            }
            if (!Files.isRegularFile(file) || Files.size(file) != content.length
                    || !java.util.Arrays.equals(Files.readAllBytes(file), content)) {
                kept++;
            }
        }
        return new Result(written, kept);
    }
}
