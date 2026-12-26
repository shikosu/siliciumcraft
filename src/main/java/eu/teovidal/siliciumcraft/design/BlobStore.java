package eu.teovidal.siliciumcraft.design;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Programmes et textes sources du monde, dans {@code <monde>/data/siliciumcraft/blobs/<UUID du joueur>}. Un
 * fichier porte le nom de son empreinte : un fichier abîmé se reconnaît à la lecture, et la lecture le
 * cherche dans tous les dossiers.
 *
 * <p>Chaque joueur a son quota. Quand il est plein, <b>ses</b> fichiers les moins récemment utilisés (date du
 * fichier) sont effacés ; ceux des autres ne le sont jamais, même à contenu égal, car chacun a sa copie. Un
 * plafond pour le monde entier fait refuser tout nouveau fichier au-delà.
 *
 * <p>À n'utiliser que sur le fil du serveur.
 */
public final class BlobStore {

    public static final int MAX_BLOB_BYTES = 1 << 20;
    /** 8 Mio par joueur. */
    private static final long MAX_OWNER_BYTES = 8L << 20;
    /** Fichiers par joueur : un fichier de quelques octets occupe quand même un bloc du disque. */
    static final int MAX_OWNER_FILES = 512;
    /** 256 Mio pour tout le monde. */
    private static final long MAX_TOTAL_BYTES = 256L << 20;
    /** La date d'un fichier lu n'est réécrite qu'au bout d'une heure, pour épargner le disque. */
    private static final long TOUCH_PERIOD_MS = 3_600_000;
    /** Fichiers gardés en mémoire : un châssis relit le même programme à chaque chargement de chunk. */
    private static final int CACHED = 16;
    private static final String DRAFT = "draft";
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private static final class Entry {
        private final long size;
        private long usedMs;

        private Entry(long size, long usedMs) {
            this.size = size;
            this.usedMs = usedMs;
        }
    }

    private final Path folder;
    private final long maxOwnerBytes;
    private final long maxTotalBytes;
    private final LongSupplier clockMs;
    private final Map<String, byte[]> cache = new LinkedHashMap<>(CACHED, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
            return size() > CACHED;
        }
    };
    /**
     * Les fichiers de chaque dossier, par empreinte ; {@code null} tant que le disque n'a pas été parcouru.
     * La racine y figure aussi, pour les fichiers rangés avant les dossiers par joueur : lus, jamais effacés.
     */
    private Map<Path, Map<String, Entry>> index;
    private long totalBytes;

    public BlobStore(Path folder) {
        this(folder, MAX_OWNER_BYTES, MAX_TOTAL_BYTES, System::currentTimeMillis);
    }

    /** Quotas et horloge choisis : pour les tests. */
    public BlobStore(Path folder, long maxOwnerBytes, long maxTotalBytes, LongSupplier clockMs) {
        this.folder = folder;
        this.maxOwnerBytes = maxOwnerBytes;
        this.maxTotalBytes = maxTotalBytes;
        this.clockMs = clockMs;
    }

    /** @return les fichiers de ce monde ; il n'y en a qu'un exemplaire, rangé dans le monde principal */
    public static BlobStore get(MinecraftServer server) {
        return server.overworld().getData(ModAttachments.BLOB_STORE);
    }

    /** Pour {@link ModAttachments} seulement. */
    public static BlobStore open(MinecraftServer server) {
        return new BlobStore(server.getWorldPath(LevelResource.ROOT)
                .resolve("data").resolve(SiliciumCraft.MODID).resolve("blobs"));
    }

    /**
     * Range un contenu dans le dossier d'un joueur, en effaçant au besoin ses fichiers les plus anciens.
     *
     * @param owner joueur dont le quota est utilisé
     * @param data  contenu ; à ne plus modifier ensuite
     * @return son renvoi ; vide s'il est trop gros, si le plafond du monde est atteint, ou si le disque
     *         refuse. Rien n'est alors effacé.
     */
    public Optional<BlobRef> put(UUID owner, byte[] data, String name) {
        if (data.length > MAX_BLOB_BYTES || data.length > maxOwnerBytes) {
            return Optional.empty();
        }
        BlobRef ref = new BlobRef(RomImage.sha256(data), data.length, name);
        Path directory = folder.resolve(owner.toString());
        Path file = directory.resolve(ref.sha256());
        try {
            Map<String, Entry> owned = index().computeIfAbsent(directory, path -> new HashMap<>());
            Entry known = owned.get(ref.sha256());
            if (known != null && Files.isRegularFile(file)) {
                if (!read(ref).isPresent()) {
                    write(directory, file, data); // abîmé : réécrit
                }
                touch(file, known);
            } else {
                if (known != null) { // effacé à la main pendant la partie
                    owned.remove(ref.sha256());
                    totalBytes -= known.size;
                }
                List<String> victims = victims(owned, data.length);
                long freed = victims.stream().mapToLong(hash -> owned.get(hash).size).sum();
                if (totalBytes - freed + data.length > maxTotalBytes) {
                    return Optional.empty();
                }
                for (String hash : victims) {
                    Files.deleteIfExists(directory.resolve(hash));
                    totalBytes -= owned.remove(hash).size;
                    if (!indexed(hash)) {
                        cache.remove(hash);
                    }
                }
                write(directory, file, data);
                Entry added = new Entry(data.length, clockMs.getAsLong());
                Files.setLastModifiedTime(file, FileTime.fromMillis(added.usedMs));
                owned.put(ref.sha256(), added);
                totalBytes += data.length;
            }
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.error("Impossible d'enregistrer {}", file, failure);
            return Optional.empty();
        }
        cache.put(ref.sha256(), data);
        return Optional.of(ref);
    }

    /**
     * Les fichiers à effacer, du moins récemment utilisé au plus récent, pour qu'un fichier de plus, de
     * {@code bytes} octets, tienne dans les deux quotas.
     */
    private List<String> victims(Map<String, Entry> owned, int bytes) {
        long used = owned.values().stream().mapToLong(entry -> entry.size).sum();
        List<String> victims = new ArrayList<>();
        List<Map.Entry<String, Entry>> oldestFirst = owned.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, Entry> file) -> file.getValue().usedMs)
                        .thenComparing(Map.Entry::getKey))
                .toList();
        for (Map.Entry<String, Entry> file : oldestFirst) {
            if (used + bytes <= maxOwnerBytes && owned.size() - victims.size() < MAX_OWNER_FILES) {
                break;
            }
            victims.add(file.getKey());
            used -= file.getValue().size;
        }
        return victims;
    }

    /** Écrit à côté puis renommé : une coupure ne laisse jamais un fichier à moitié écrit. */
    private static void write(Path directory, Path file, byte[] data) throws IOException {
        Files.createDirectories(directory);
        Path draft = Files.createTempFile(directory, DRAFT, null);
        Files.write(draft, data);
        Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** @return le contenu, à ne pas modifier ; vide si le fichier manque ou ne correspond plus à son empreinte */
    public Optional<byte[]> read(BlobRef ref) {
        byte[] known = cache.get(ref.sha256());
        if (known != null) {
            use(ref.sha256());
            return Optional.of(known);
        }
        try {
            for (Path directory : holders(ref.sha256())) {
                Path file = directory.resolve(ref.sha256());
                if (!Files.isRegularFile(file) || Files.size(file) > MAX_BLOB_BYTES) {
                    continue;
                }
                byte[] data = Files.readAllBytes(file);
                if (!RomImage.sha256(data).equals(ref.sha256())) {
                    SiliciumCraft.LOGGER.warn("Fichier abîmé, ignoré : {}", file);
                    continue;
                }
                cache.put(ref.sha256(), data);
                use(ref.sha256());
                return Optional.of(data);
            }
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.error("Impossible de lire {}", ref.sha256(), failure);
        }
        return Optional.empty();
    }

    /** @return {@code true} si le fichier est là, sans le lire ; il compte comme utilisé */
    public boolean contains(BlobRef ref) {
        if (cache.containsKey(ref.sha256())) {
            use(ref.sha256());
            return true;
        }
        try {
            boolean found = holders(ref.sha256()).stream()
                    .anyMatch(directory -> Files.isRegularFile(directory.resolve(ref.sha256())));
            if (found) {
                use(ref.sha256());
            }
            return found;
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.error("Impossible de parcourir {}", folder, failure);
            return false;
        }
    }

    /** Rajeunit toutes les copies : on ne sait pas de qui vient le renvoi qui les fait lire. */
    private void use(String hash) {
        if (index == null) {
            return;
        }
        index.forEach((directory, files) -> {
            Entry entry = files.get(hash);
            if (entry != null && clockMs.getAsLong() - entry.usedMs >= TOUCH_PERIOD_MS) {
                touch(directory.resolve(hash), entry);
            }
        });
    }

    private void touch(Path file, Entry entry) {
        entry.usedMs = clockMs.getAsLong();
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(entry.usedMs));
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.warn("Date non mise à jour : {}", file, failure);
        }
    }

    private boolean indexed(String hash) {
        return index.values().stream().anyMatch(files -> files.containsKey(hash));
    }

    private List<Path> holders(String hash) throws IOException {
        return index().entrySet().stream().filter(owner -> owner.getValue().containsKey(hash))
                .map(Map.Entry::getKey).toList();
    }

    private Map<Path, Map<String, Entry>> index() throws IOException {
        if (index == null) {
            Map<Path, Map<String, Entry>> found = new HashMap<>();
            long sum = 0;
            if (Files.isDirectory(folder)) {
                List<Path> directories = new ArrayList<>(List.of(folder));
                try (Stream<Path> children = Files.list(folder)) {
                    children.filter(Files::isDirectory).forEach(directories::add);
                }
                for (Path directory : directories) {
                    Map<String, Entry> files = new HashMap<>();
                    try (Stream<Path> children = Files.list(directory)) {
                        for (Path file : children.filter(Files::isRegularFile).toList()) {
                            String name = file.getFileName().toString();
                            if (HASH.matcher(name).matches()) {
                                long size = Files.size(file);
                                files.put(name, new Entry(size, Files.getLastModifiedTime(file).toMillis()));
                                sum += size;
                            } else if (name.startsWith(DRAFT)) {
                                Files.delete(file); // écriture interrompue
                            }
                        }
                    }
                    // La racine ne sert qu'à lire : aucun joueur ne l'a pour dossier.
                    found.put(directory, files);
                }
            }
            totalBytes = sum;
            index = found;
        }
        return index;
    }
}
