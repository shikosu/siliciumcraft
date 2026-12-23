package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BlobStoreTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("Aller-retour, doublon gratuit, quota du monde et taille maximale")
    void storesWithinQuota() {
        BlobStore store = new BlobStore(folder, 100);
        byte[] first = new byte[60];
        BlobRef ref = store.put(first, "un").orElseThrow();
        assertEquals(60, ref.size());
        assertTrue(store.put(first.clone(), "copie").isPresent(), "même contenu");
        assertTrue(store.put(new byte[41], "trop").isEmpty(), "quota");
        assertTrue(store.put(new byte[40], "juste").isPresent());
        assertTrue(store.put(new byte[BlobStore.MAX_BLOB_BYTES + 1], "énorme").isEmpty());

        BlobStore reopened = new BlobStore(folder, 100);
        assertArrayEquals(first, reopened.read(ref).orElseThrow());
        assertTrue(reopened.put(new byte[1], "plein").isEmpty(), "quota mesuré à la réouverture");
    }

    @Test
    @DisplayName("Fichier abîmé ou absent : rien, et pas une exception")
    void rejectsDamagedFiles() throws IOException {
        BlobRef ref = new BlobStore(folder).put(new byte[] {1, 2, 3}, "").orElseThrow();
        Files.write(folder.resolve(ref.sha256()), new byte[] {1, 2, 4});
        assertTrue(new BlobStore(folder).read(ref).isEmpty());
        Files.delete(folder.resolve(ref.sha256()));
        assertTrue(new BlobStore(folder).read(ref).isEmpty());
    }

    @Test
    @DisplayName("Une empreinte ne peut pas désigner un autre dossier")
    void rejectsPaths() {
        assertThrows(IllegalArgumentException.class, () -> new BlobRef("../".repeat(21) + "a", 1, ""));
        assertThrows(IllegalArgumentException.class, () -> new BlobRef("A".repeat(64), 1, ""));
    }
}
