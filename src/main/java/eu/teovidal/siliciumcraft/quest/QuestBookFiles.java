package eu.teovidal.siliciumcraft.quest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Pose les fichiers du livre de quêtes dans le dossier de configuration, et les met à jour avec le mod.
 *
 * <p>Le lecteur de quêtes ne lit que ce dossier, et son éditeur y écrit. Le livre d'un joueur ou d'un modpack ne
 * doit donc jamais être écrasé : on ne remplace que des fichiers auxquels personne n'a touché. Pour le savoir, leurs
 * empreintes sont gardées à côté, avec l'édition du livre dont ils viennent.
 *
 * <p>Le lecteur réécrit lui-même tout livre qu'il charge, dans sa propre mise en forme. Ce n'est pas une
 * modification : {@link #seal} relève les empreintes après son passage.
 */
public final class QuestBookFiles {

    /** Ce qu'est devenu le livre. */
    public enum Outcome {
        INSTALLED,
        UPDATED,
        UP_TO_DATE,
        /** Un autre livre, ou le nôtre modifié : on n'y touche pas. */
        KEPT
    }

    /**
     * Ce que le mod sait des fichiers posés.
     *
     * @param edition empreinte du livre du mod dont ils viennent
     * @param files   empreinte de chaque fichier, par chemin relatif
     */
    private record Seal(String edition, Map<String, String> files) {
    }

    /** Entre l'empreinte et le chemin, comme dans la commande {@code sha256sum}. */
    private static final String SEPARATOR = "  ";

    /** Fins de nom des dossiers de passage, trop particulières pour être la copie de quelqu'un. */
    private static final String NEW = ".siliciumcraft-new";
    private static final String OLD = ".siliciumcraft-old";

    private final Path shipped;
    private final Path target;
    private final Path manifest;

    /**
     * @param shipped  dossier des quêtes dans le mod
     * @param target   dossier lu par le lecteur de quêtes
     * @param manifest fichier où garder les empreintes de ce que le mod a posé
     */
    public QuestBookFiles(Path shipped, Path target, Path manifest) {
        this.shipped = shipped;
        this.target = target;
        this.manifest = manifest;
    }

    public Outcome install() throws IOException {
        if (Files.isSymbolicLink(target)) {
            return Outcome.KEPT; // un dossier rangé ailleurs par son propriétaire : ce n'est pas le nôtre
        }
        Map<String, String> wanted = fingerprints(shipped);
        String edition = sha256(listing(wanted).getBytes(StandardCharsets.UTF_8));
        Map<String, String> present = fingerprints(target);
        Seal seal = read();
        boolean ours = present.equals(seal.files());
        if (present.equals(wanted) || ours && seal.edition().equals(edition)) {
            write(new Seal(edition, present));
            return Outcome.UP_TO_DATE;
        }
        if (!present.isEmpty() && !ours) {
            return Outcome.KEPT;
        }
        // On prépare tout dans un dossier voisin, puis on échange les noms : une coupure, ou un fichier que Windows
        // garde ouvert, laisse l'ancien livre entier ou aucun livre, jamais une moitié. Le prochain lancement répare.
        Path fresh = target.resolveSibling(target.getFileName() + NEW);
        Path old = target.resolveSibling(target.getFileName() + OLD);
        delete(fresh);
        delete(old);
        for (String file : wanted.keySet()) {
            Path to = fresh.resolve(file);
            Files.createDirectories(to.getParent());
            Files.copy(shipped.resolve(file), to);
        }
        if (Files.exists(target)) {
            Files.move(target, old);
        }
        Files.move(fresh, target);
        write(new Seal(edition, wanted));
        delete(old);
        return present.isEmpty() ? Outcome.INSTALLED : Outcome.UPDATED;
    }

    /**
     * Laisse le lecteur réécrire le livre à sa façon, puis relève les empreintes.
     *
     * @param rewriting ce que fait le lecteur ; pas appelé si quelqu'un a déjà modifié le livre
     * @return vrai si le livre est toujours celui du mod
     */
    public boolean seal(Runnable rewriting) throws IOException {
        Seal seal = read();
        if (!fingerprints(target).equals(seal.files())) {
            return false;
        }
        rewriting.run();
        write(new Seal(seal.edition(), fingerprints(target)));
        return true;
    }

    /** @return l'empreinte SHA-256 de chaque fichier, par chemin relatif ; vide si le dossier n'existe pas */
    private static Map<String, String> fingerprints(Path folder) throws IOException {
        Map<String, String> found = new TreeMap<>();
        if (!Files.isDirectory(folder)) {
            return found;
        }
        for (Path file : filesIn(folder)) {
            // Le mod peut être lu dans son jar : ses chemins n'ont pas le séparateur du système.
            String name = folder.relativize(file).toString().replace('\\', '/');
            found.put(name, sha256(Files.readAllBytes(file)));
        }
        return found;
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fait partie de toute machine virtuelle Java", e);
        }
    }

    private static String listing(Map<String, String> fingerprints) {
        return fingerprints.entrySet().stream().map(entry -> entry.getValue() + SEPARATOR + entry.getKey() + "\n")
                .collect(Collectors.joining());
    }

    /** Première ligne : l'édition. Ensuite, une ligne par fichier. */
    private Seal read() throws IOException {
        if (!Files.exists(manifest)) {
            return new Seal("", Map.of());
        }
        List<String> lines = Files.readAllLines(manifest);
        return new Seal(lines.isEmpty() ? "" : lines.getFirst(), lines.stream()
                .filter(line -> line.contains(SEPARATOR))
                .collect(Collectors.toMap(line -> line.substring(line.indexOf(SEPARATOR) + SEPARATOR.length()),
                        line -> line.substring(0, line.indexOf(SEPARATOR)), (first, second) -> first)));
    }

    private void write(Seal seal) throws IOException {
        String text = seal.edition() + "\n" + listing(seal.files());
        if (Files.exists(manifest) && Files.readString(manifest).equals(text)) {
            return;
        }
        Files.createDirectories(manifest.getParent());
        Path fresh = manifest.resolveSibling(manifest.getFileName() + ".new");
        Files.writeString(fresh, text, StandardCharsets.UTF_8);
        Files.move(fresh, manifest, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) { // le contenu avant le dossier
                Files.delete(file);
            }
        }
    }
}
