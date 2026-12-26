package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.industry.Belt.Entry;
import java.util.List;
import org.junit.jupiter.api.Test;

class BeltTest {

    private static final double TOLERANCE = 1.0e-9;

    private static List<Double> positions(Belt<String> belt) {
        return belt.pieces().stream().map(Belt.Piece::position).toList();
    }

    @Test
    void aPieceCrossesTheSegment() {
        Belt<String> belt = new Belt<>();
        assertTrue(belt.add("a", Entry.BACK, 0));
        for (int tick = 0; tick < 19; tick++) {
            belt.advance(0.05);
        }
        assertFalse(belt.hasArrived());
        belt.advance(0.05);
        assertTrue(belt.hasArrived(), "1 bloc à 1 bloc/s : 20 ticks");
        assertEquals("a", belt.remove(0));
        assertTrue(belt.isEmpty());
    }

    /** Sortie bouchée : les pièces se rangent à un demi-bloc, et la suivante attend dehors. */
    @Test
    void blockedPiecesQueueUp() {
        Belt<String> belt = new Belt<>();
        belt.add("a", Entry.BACK, 0);
        assertFalse(belt.add("b", Entry.BACK, 0), "trop près de la première");
        belt.advance(0.5);
        assertTrue(belt.add("b", Entry.LEFT, 0));
        belt.advance(5);
        assertEquals(List.of(1.0, 0.5), positions(belt));
        assertFalse(belt.hasRoom(0), "la place 0 est le bout du segment précédent");
        belt.remove(0);
        belt.advance(0.25);
        assertEquals(0.75, belt.pieces().getFirst().position(), TOLERANCE);
        assertTrue(belt.hasRoom(0));
    }

    /** Une pièce posée au milieu garde l'ordre, et ne fait reculer personne. */
    @Test
    void droppedInTheMiddle() {
        Belt<String> belt = new Belt<>();
        belt.add("arrière", Entry.BACK, 0);
        assertTrue(belt.add("milieu", Entry.BACK, Belt.MIDDLE));
        assertEquals("milieu", belt.pieces().getFirst().load());
        belt.advance(0.1);
        assertEquals(0.6, positions(belt).getFirst(), TOLERANCE);
        assertEquals(0.1, positions(belt).getLast(), TOLERANCE);
    }

    /** Tunnel d'un four : trois panneaux, un tiers de longueur entre deux. */
    @Test
    void aLongTunnelHoldsThreePieces() {
        Belt<String> tunnel = new Belt<>(Belt.END / 3, 3);
        for (String piece : List.of("a", "b", "c")) {
            assertTrue(tunnel.add(piece, Entry.BACK, 0), piece);
            assertFalse(tunnel.hasRoom(0), "trop près");
            tunnel.advance(Belt.END / 3);
        }
        assertTrue(tunnel.hasArrived());
        assertFalse(tunnel.add("d", Entry.BACK, 0), "plein");
        assertEquals("a", tunnel.remove(0));
        assertTrue(tunnel.add("d", Entry.BACK, 0));
    }
}
