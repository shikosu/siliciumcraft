package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BlobStoreTest {

    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final long HOUR_MS = 3_600_000;

    @TempDir
    private Path folder;

    private final AtomicLong clock = new AtomicLong(1_000 * HOUR_MS);

    private BlobStore store(long perOwner, long total) {
        return new BlobStore(folder, perOwner, total, clock::get);
    }

    private static byte[] content(int value, int size) {
        byte[] data = new byte[size];
        Arrays.fill(data, (byte) value);
        return data;
    }

    private BlobRef put(BlobStore store, UUID owner, int value, int size) {
        clock.addAndGet(1_000);
        return store.put(owner, content(value, size), "f" + value).orElseThrow();
    }

    private boolean kept(UUID owner, BlobRef ref) {
        return Files.exists(folder.resolve(owner.toString()).resolve(ref.sha256()));
    }

    @Test
    @DisplayName("Quota plein : les fichiers les moins récemment utilisés du joueur partent")
    void evictsLeastRecentlyUsed() {
        BlobStore store = store(100, 1_000);
        BlobRef first = put(store, ALICE, 1, 40);
        BlobRef second = put(store, ALICE, 2, 40);
        clock.addAndGet(2 * HOUR_MS);
        assertTrue(store.read(first).isPresent()); // le premier redevient le plus récent
        BlobRef third = put(store, ALICE, 3, 40);
        assertTrue(kept(ALICE, first) && kept(ALICE, third));
        assertTrue(!kept(ALICE, second) && store.read(second).isEmpty(), "ancien gardé");
        // Un fichier plus gros que le quota est refusé sans rien effacer.
        assertTrue(store.put(ALICE, content(4, 101), "").isEmpty());
        assertTrue(kept(ALICE, first) && kept(ALICE, third));
    }

    @Test
    @DisplayName("Un joueur ne peut jamais faire effacer le fichier d'un autre")
    void isolatesPlayers() {
        BlobStore store = store(100, 1_000);
        BlobRef precious = put(store, BOB, 9, 100);
        for (int i = 0; i < 20; i++) {
            put(store, ALICE, i + 10, 60);
        }
        assertTrue(kept(BOB, precious));
        assertArrayEquals(content(9, 100), store.read(precious).orElseThrow());
    }

    @Test
    @DisplayName("Fichier commun à deux joueurs : effacé chez l'un seulement, toujours lisible")
    void sharedContent() {
        BlobStore store = store(100, 1_000);
        BlobRef shared = put(store, ALICE, 1, 60);
        assertEquals(shared.sha256(), put(store, BOB, 1, 60).sha256());
        put(store, ALICE, 2, 60);
        assertTrue(!kept(ALICE, shared) && kept(BOB, shared));
        assertTrue(store.contains(shared));
        assertArrayEquals(content(1, 60), store.read(shared).orElseThrow());
        assertArrayEquals(content(1, 60), store(100, 1_000).read(shared).orElseThrow());
    }

    @Test
    @DisplayName("Le dossier rechargé garde les quotas et l'ordre d'ancienneté")
    void reloads() throws IOException {
        BlobStore store = store(100, 1_000);
        BlobRef old = put(store, ALICE, 1, 40);
        BlobRef recent = put(store, ALICE, 2, 40);
        Files.write(folder.resolve(ALICE.toString()).resolve("draft123.tmp"), new byte[500]);

        BlobStore reopened = store(100, 1_000);
        BlobRef next = put(reopened, ALICE, 3, 40);
        assertTrue(!kept(ALICE, old) && kept(ALICE, recent) && kept(ALICE, next));
        assertArrayEquals(content(2, 40), reopened.read(recent).orElseThrow());
        assertTrue(Files.notExists(folder.resolve(ALICE.toString()).resolve("draft123.tmp")));
    }

    @Test
    @DisplayName("Plafond du monde : refus, sans rien effacer")
    void totalLimit() {
        BlobStore store = store(100, 150);
        BlobRef first = put(store, ALICE, 1, 90);
        assertTrue(store.put(BOB, content(2, 61), "").isEmpty());
        BlobRef second = put(store, BOB, 3, 60);
        // Remplacer son propre fichier reste possible quand le monde est plein.
        BlobRef third = put(store, ALICE, 4, 90);
        assertTrue(!kept(ALICE, first) && kept(BOB, second) && kept(ALICE, third));
        assertTrue(kept(ALICE, third));
    }

    @Test
    @DisplayName("Fichier abîmé ou absent : rien, et pas une exception")
    void rejectsDamagedFiles() throws IOException {
        BlobRef ref = new BlobStore(folder).put(ALICE, new byte[] {1, 2, 3}, "").orElseThrow();
        Path file = folder.resolve(ALICE.toString()).resolve(ref.sha256());
        Files.write(file, new byte[] {1, 2, 4});
        assertTrue(new BlobStore(folder).read(ref).isEmpty());
        BlobStore store = new BlobStore(folder);
        assertTrue(store.put(ALICE, new byte[] {1, 2, 3}, "").isPresent());
        assertTrue(new BlobStore(folder).read(ref).isPresent(), "non réparé");
        Files.delete(file);
        BlobStore empty = new BlobStore(folder);
        assertTrue(empty.read(ref).isEmpty() && !empty.contains(ref));
    }

    @Test
    @DisplayName("Une empreinte ne peut pas désigner un autre dossier")
    void rejectsPaths() {
        assertThrows(IllegalArgumentException.class, () -> new BlobRef("../".repeat(21) + "a", 1, ""));
        assertThrows(IllegalArgumentException.class, () -> new BlobRef("A".repeat(64), 1, ""));
    }

    @Test
    @DisplayName("Des milliers de fichiers minuscules : leur nombre aussi est plafonné")
    void boundsTheNumberOfFiles() throws IOException {
        BlobStore store = store(1 << 20, 1 << 20);
        for (int i = 0; i < BlobStore.MAX_OWNER_FILES + 40; i++) {
            clock.addAndGet(1_000);
            store.put(ALICE, new byte[]{(byte) i, (byte) (i >> 8)}, "").orElseThrow();
        }
        try (Stream<Path> files = Files.list(folder.resolve(ALICE.toString()))) {
            assertEquals(BlobStore.MAX_OWNER_FILES, files.count());
        }
    }
}
