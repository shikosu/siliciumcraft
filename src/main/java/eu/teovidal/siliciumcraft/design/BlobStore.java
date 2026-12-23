package eu.teovidal.siliciumcraft.design;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Programmes et textes sources du monde, dans {@code <monde>/data/siliciumcraft/blobs}. Un fichier porte le
 * nom de son empreinte : deux copies d'un même programme n'occupent qu'une place, et un fichier abîmé se
 * reconnaît à la lecture. Rien n'est jamais effacé ; la taille totale est plafonnée.
 *
 * <p>À n'utiliser que sur le fil du serveur.
 */
public final class BlobStore {

    public static final int MAX_BLOB_BYTES = 1 << 20;
    /** 64 Mio pour tout le monde. */
    private static final long MAX_TOTAL_BYTES = 64L << 20;
    /** Fichiers gardés en mémoire : un châssis relit le même programme à chaque chargement de chunk. */
    private static final int CACHED = 16;

    private final Path folder;
    private final long maxTotalBytes;
    private final Map<String, byte[]> cache = new LinkedHashMap<>(CACHED, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
            return size() > CACHED;
        }
    };
    /** Négatif tant que le dossier n'a pas été mesuré. */
    private long totalBytes = -1;

    public BlobStore(Path folder) {
        this(folder, MAX_TOTAL_BYTES);
    }

    /** Quota choisi : pour les tests. */
    public BlobStore(Path folder, long maxTotalBytes) {
        this.folder = folder;
        this.maxTotalBytes = maxTotalBytes;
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
     * Range un contenu.
     *
     * @param data contenu ; à ne plus modifier ensuite
     * @return son renvoi ; vide s'il est trop gros, si le quota du monde est atteint, ou si le disque refuse
     */
    public Optional<BlobRef> put(byte[] data, String name) {
        if (data.length > MAX_BLOB_BYTES) {
            return Optional.empty();
        }
        BlobRef ref = new BlobRef(RomImage.sha256(data), data.length, name);
        Path file = folder.resolve(ref.sha256());
        try {
            if (!Files.exists(file)) {
                if (totalBytes() + data.length > maxTotalBytes) {
                    return Optional.empty();
                }
                Files.createDirectories(folder);
                // Écrit à côté puis renommé : une coupure ne laisse jamais un fichier à moitié écrit.
                Path draft = Files.createTempFile(folder, "draft", null);
                Files.write(draft, data);
                Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING);
                totalBytes += data.length;
            }
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.error("Impossible d'enregistrer {}", file, failure);
            return Optional.empty();
        }
        cache.put(ref.sha256(), data);
        return Optional.of(ref);
    }

    /** @return le contenu, à ne pas modifier ; vide si le fichier manque ou ne correspond plus à son empreinte */
    public Optional<byte[]> read(BlobRef ref) {
        byte[] known = cache.get(ref.sha256());
        if (known != null) {
            return Optional.of(known);
        }
        Path file = folder.resolve(ref.sha256());
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_BLOB_BYTES) {
                return Optional.empty();
            }
            byte[] data = Files.readAllBytes(file);
            if (!RomImage.sha256(data).equals(ref.sha256())) {
                SiliciumCraft.LOGGER.warn("Fichier abîmé, ignoré : {}", file);
                return Optional.empty();
            }
            cache.put(ref.sha256(), data);
            return Optional.of(data);
        } catch (IOException failure) {
            SiliciumCraft.LOGGER.error("Impossible de lire {}", file, failure);
            return Optional.empty();
        }
    }

    private long totalBytes() throws IOException {
        if (totalBytes < 0) {
            long sum = 0;
            if (Files.isDirectory(folder)) {
                try (Stream<Path> files = Files.list(folder)) {
                    for (Path file : files.toList()) {
                        sum += Files.size(file);
                    }
                }
            }
            totalBytes = sum;
        }
        return totalBytes;
    }
}
