package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChunkAssemblerTest {

    private static final int MAX = 1 << 20;

    @Test
    @DisplayName("Les morceaux recollés redonnent le fichier")
    void reassembles() {
        byte[] file = new byte[3 * ChunkAssembler.CHUNK_BYTES + 5];
        new Random(1).nextBytes(file);
        ChunkAssembler chunks = ChunkAssembler.start(file.length, MAX, 0).orElseThrow();
        assertThrows(IllegalStateException.class, chunks::data);
        for (int offset = 0; offset < file.length; offset += ChunkAssembler.CHUNK_BYTES) {
            assertTrue(chunks.append(offset,
                    Arrays.copyOfRange(file, offset, Math.min(file.length, offset + ChunkAssembler.CHUNK_BYTES)), 1));
        }
        assertArrayEquals(file, chunks.data());
    }

    @Test
    @DisplayName("Une taille impossible est refusée avant toute allocation")
    void sizes() {
        assertTrue(ChunkAssembler.start(0, MAX, 0).isEmpty());
        assertTrue(ChunkAssembler.start(-1, MAX, 0).isEmpty());
        assertTrue(ChunkAssembler.start(MAX + 1, MAX, 0).isEmpty());
        assertTrue(ChunkAssembler.start(Integer.MAX_VALUE, MAX, 0).isEmpty());
    }

    @Test
    @DisplayName("Morceau déplacé, vide, trop gros ou débordant : refusé")
    void badChunks() {
        ChunkAssembler chunks = ChunkAssembler.start(10, MAX, 0).orElseThrow();
        assertFalse(chunks.append(1, new byte[2], 0));
        assertFalse(chunks.append(-1, new byte[2], 0));
        assertFalse(chunks.append(0, new byte[0], 0));
        assertFalse(chunks.append(0, new byte[11], 0));
        assertTrue(chunks.append(0, new byte[6], 0));
        assertFalse(chunks.append(0, new byte[4], 0)); // rejoué
        assertFalse(chunks.append(6, new byte[5], 0));
        ChunkAssembler big = ChunkAssembler.start(MAX, MAX, 0).orElseThrow();
        assertFalse(big.append(0, new byte[ChunkAssembler.CHUNK_BYTES + 1], 0));
    }

    @Test
    @DisplayName("Sans nouveau morceau, l'envoi expire ; chaque morceau relance le délai")
    void expiry() {
        ChunkAssembler chunks = ChunkAssembler.start(3, MAX, 100).orElseThrow();
        assertTrue(chunks.append(0, new byte[1], 100 + ChunkAssembler.TIMEOUT_TICKS));
        long last = 100 + ChunkAssembler.TIMEOUT_TICKS;
        assertFalse(chunks.expired(last + ChunkAssembler.TIMEOUT_TICKS));
        assertTrue(chunks.expired(last + ChunkAssembler.TIMEOUT_TICKS + 1));
        assertFalse(chunks.append(1, new byte[2], last + ChunkAssembler.TIMEOUT_TICKS + 1));
    }

    @Test
    @DisplayName("Envois : un fichier entier en rafale, puis un morceau par 50 ms réelles")
    void uploadBudget() {
        TokenBucket bucket = ChunkAssembler.uploadBucket();
        long now = 1_700_000_000_000L;
        for (int i = 0; i < MAX / ChunkAssembler.CHUNK_BYTES; i++) {
            assertTrue(bucket.tryTake(now, ChunkAssembler.CHUNK_BYTES), "morceau " + i);
        }
        assertFalse(bucket.tryTake(now, ChunkAssembler.CHUNK_BYTES));
        assertFalse(bucket.tryTake(now + 49, ChunkAssembler.CHUNK_BYTES));
        assertTrue(bucket.tryTake(now + 50, ChunkAssembler.CHUNK_BYTES));
    }

    @Test
    @DisplayName("Le seau laisse passer une rafale puis le débit prévu")
    void bucket() {
        TokenBucket bucket = new TokenBucket(10, 2);
        assertTrue(bucket.tryTake(0, 10));
        assertFalse(bucket.tryTake(0, 1));
        assertTrue(bucket.tryTake(1, 2));
        assertFalse(bucket.tryTake(1, 1));
        assertTrue(bucket.tryTake(1_000, 10));
        assertFalse(bucket.tryTake(1_000, 11));
    }
}
