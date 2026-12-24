package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.Signal;

/** Tests du mot de bus : réunion, conflits, texte de la sonde. */
class BusWordTest {

    /** @return un mot complètement piloté */
    private static BusWord word(int value) {
        return new BusWord(~value, value, 0);
    }

    @Test
    @DisplayName("Deux sorties d'accord gardent leur niveau, deux sorties opposées donnent X")
    void mergeDetectsConflicts() {
        BusWord merged = new BusWord(0b0011, 0b0100, 0).merge(new BusWord(0b0001, 0b0010, 0b1000));

        assertEquals(Signal.LOW, merged.signal(0));
        assertEquals(Signal.X, merged.signal(1));
        assertEquals(Signal.HIGH, merged.signal(2));
        assertEquals(Signal.X, merged.signal(3));
        assertEquals(Signal.Z, merged.signal(4));
        assertEquals(0b0010, merged.conflicts());
    }

    @Test
    @DisplayName("Un câble étroit ne voit que les premiers conducteurs, un câble de 32 les voit tous")
    void firstRanksCutsTheWord() {
        assertEquals(new BusWord(0x5A, 0xA5, 0), word(0xFFFFFFA5).firstRanks(8));
        assertEquals(new BusWord(0, 1, 0), word(-1).firstRanks(1));
        assertEquals(word(0x80000001), word(0x80000001).firstRanks(32));
    }

    @Test
    @DisplayName("Texte : hexadécimal, X si un bit est inconnu ou en conflit, Z si personne ne pilote")
    void textShowsUnknownDigits() {
        assertEquals("0xA5", word(0xA5).text(0, 8));
        assertEquals("0xDEADBEEF", word(0xDEADBEEF).text(0, 32));
        assertEquals("0xZZ", BusWord.NONE.text(0, 8));
        assertEquals("0xZX", new BusWord(0b0001, 0, 0).text(0, 8), "chiffre piloté en partie");
        assertEquals("0x0X", word(0).firstRanks(8).merge(new BusWord(0, 1, 0)).text(0, 8), "conflit");
        assertEquals("1", word(1).text(0, 1));
        assertEquals("Z", BusWord.NONE.text(0, 1));
        assertEquals("0x1F", new BusWord(0, 0x1F << 8, 0).text(8, 5), "bus dont la largeur n'est pas un multiple de 4");
        assertEquals("0x8", word(0x80000000).text(28, 4), "derniers conducteurs");
    }
}
