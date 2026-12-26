package eu.teovidal.siliciumcraft.sim.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.board.BusWord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DisplayTest {

    /** Un mot dont ces conducteurs valent 1 et tous les autres 0. */
    private static BusWord driven(int ones) {
        return new BusWord(~ones, ones, 0);
    }

    private static int matrixWord(int data, int row, int write, int select) {
        return data | row << LedMatrix.ROW | write << LedMatrix.WRITE | select << LedMatrix.SELECT;
    }

    @Test
    @DisplayName("Seul un conducteur franchement à 1 compte : Z, X et conflit valent 0")
    void onlyCleanOnes() {
        BusWord word = new BusWord(0b0110, 0b1110, 0b1000);
        assertEquals(0, Conductors.ones(word) & 1, "Z");
        assertEquals(0b0000, Conductors.ones(word), "conflit sur 1 et 2, X sur 3");
        assertEquals(0b0001, Conductors.ones(new BusWord(0, 1, 0)));
    }

    @Test
    @DisplayName("Chaque afficheur 7 segments lit ses 8 conducteurs, à partir de 0, 8, 16 ou 24")
    void segmentsFollowTheOffset() {
        BusWord word = driven(0x5B4F_663F);
        assertEquals(0x3F, SevenSegment.segments(word, 0));
        assertEquals(0x66, SevenSegment.segments(word, 8));
        assertEquals(0x4F, SevenSegment.segments(word, 16));
        assertEquals(0x5B, SevenSegment.segments(word, 24));
        assertEquals(8, SevenSegment.nextOffset(0));
        assertEquals(0, SevenSegment.nextOffset(24));
        assertEquals(8, SevenSegment.checkedOffset(11));
        assertEquals(24, SevenSegment.checkedOffset(-8));
    }

    @Test
    @DisplayName("La ligne visée est mémorisée tant que l'écriture vaut 1, et garde sa valeur ensuite")
    void rowLatch() {
        long image = LedMatrix.write(0L, driven(matrixWord(0x81, 2, 1, 0)), 0);
        assertEquals(0x81L << 16, image);
        assertTrue(LedMatrix.dot(image, 2, 0), "bit 7 à gauche");
        assertTrue(LedMatrix.dot(image, 2, 7), "bit 0 à droite");
        assertFalse(LedMatrix.dot(image, 2, 1));
        assertEquals(image, LedMatrix.write(image, driven(matrixWord(0xFF, 2, 0, 0)), 0), "écriture à 0");
        assertEquals(image, LedMatrix.write(image, BusWord.NONE, 0), "bus en l'air");
        // Le verrou est transparent : la donnée suit tant que l'écriture reste à 1.
        image = LedMatrix.write(image, driven(matrixWord(0x0F, 2, 1, 0)), 0);
        assertEquals(0x0FL << 16, image);
        image = LedMatrix.write(image, driven(matrixWord(0xAA, 7, 1, 0)), 0);
        assertEquals(0xAAL << 56 | 0x0FL << 16, image, "les autres lignes restent");
    }

    @Test
    @DisplayName("Une matrice ignore les écritures destinées à un autre numéro")
    void addressSelects() {
        BusWord word = driven(matrixWord(0xFF, 0, 1, 5));
        assertEquals(0L, LedMatrix.write(0L, word, 0));
        assertEquals(0xFFL, LedMatrix.write(0L, word, 5));
    }

    @Test
    @DisplayName("Le courant suit I = (VCC − Vf) / R par LED, plus la veille")
    void supplyCurrent() {
        assertEquals(0.005, LedSupply.currentA(0, LedSupply.SEGMENT_OHM), 1e-12);
        assertEquals(0.085, LedSupply.currentA(8, LedSupply.SEGMENT_OHM), 1e-12);
        assertEquals(0.325, LedSupply.currentA(64, LedSupply.DOT_OHM), 1e-12);
        assertEquals(12.0 / 0.085, LedSupply.loadOhm(8, LedSupply.SEGMENT_OHM), 1e-9);
    }

    @Test
    @DisplayName("La charge monte tout de suite, par paliers, et ne redescend qu'après un moment")
    void loadSteps() {
        LoadSteps load = new LoadSteps(2);
        assertTrue(load.update(3));
        assertEquals(4, load.declared());
        // Un compteur qui défile reste sous le palier atteint : aucun recalcul.
        assertTrue(load.update(7));
        for (int tick = 0; tick < 200; tick++) {
            assertFalse(load.update(tick % 20 < 10 ? 2 : 7), "tick " + tick);
        }
        assertEquals(8, load.declared());
        for (int tick = 1; tick < LoadSteps.HOLD_TICKS; tick++) {
            assertFalse(load.update(tick == 5 ? 4 : 1), "attente, tick " + tick);
        }
        assertTrue(load.update(0));
        assertEquals(4, load.declared(), "le plus haut palier vu pendant l'attente");
    }
}
