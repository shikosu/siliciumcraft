package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Choix, déplacement et validité d'un brochage. */
class PinoutEditorTest {

    private static final BoardPort A = new BoardPort("A", 8, true);
    private static final BoardPort B = new BoardPort("B", 1, true);
    private static final BoardPort Y = new BoardPort("Y", 8, false);

    private static PinoutEditor editor() {
        return PinoutEditor.of(new Pinout(Map.of("A", new PinSlot(BoardFace.FRONT, 0),
                "B", new PinSlot(BoardFace.FRONT, 8), "Y", new PinSlot(BoardFace.TOP, 0))),
                List.of(A, B, Y)).orElseThrow();
    }

    @Test
    @DisplayName("Déplacement accepté, puis refus des chevauchements et des dépassements")
    void movesAndRefuses() {
        PinoutEditor editor = editor();
        assertTrue(editor.move(B, BoardFace.FRONT, 31));
        assertEquals(new PinSlot(BoardFace.FRONT, 31), editor.slot(B));
        Pinout before = editor.pinout();
        assertFalse(editor.move(B, BoardFace.FRONT, 7), "deux entrées");
        assertFalse(editor.move(A, BoardFace.FRONT, 25), "dépasse le rang 31");
        assertFalse(editor.move(A, BoardFace.FRONT, -1), "avant le rang 0");
        assertFalse(editor.move(A, BoardFace.FRONT, 40), "hors de la face");
        assertEquals(before, editor.pinout());
        assertTrue(editor.move(A, BoardFace.FRONT, 3), "un port peut recouvrir son ancienne place");
        assertTrue(editor.move(A, BoardFace.LEFT, 24), "jusqu'au rang 31 compris");
    }

    @Test
    @DisplayName("Une entrée et une sortie partagent un conducteur")
    void sharesAConductorBothWays() {
        PinoutEditor editor = editor();
        assertFalse(editor.isBidirectional(BoardFace.FRONT, 4));
        assertTrue(editor.move(Y, BoardFace.FRONT, 4));
        assertTrue(editor.isBidirectional(BoardFace.FRONT, 4));
        assertFalse(editor.isBidirectional(BoardFace.FRONT, 3));
        assertEquals(A, editor.portAt(BoardFace.FRONT, 4, true).orElseThrow());
        assertEquals(Y, editor.portAt(BoardFace.FRONT, 4, false).orElseThrow());
        assertTrue(editor.portAt(BoardFace.FRONT, 12, true).isEmpty());
    }

    @Test
    @DisplayName("Automatique, port choisi et brochage périmé complété")
    void automaticSelectionAndStaleNames() {
        PinoutEditor editor = editor();
        assertTrue(editor.selected().isEmpty());
        editor.select(Y);
        assertEquals(Y, editor.selected().orElseThrow());
        editor.automatic();
        assertEquals(Pinout.EMPTY.complete(List.of(A, B, Y)).orElseThrow(), editor.pinout());

        PinoutEditor stale = PinoutEditor.of(new Pinout(Map.of("OLD", new PinSlot(BoardFace.TOP, 0))),
                List.of(A)).orElseThrow();
        assertTrue(stale.pinout().fits(List.of(A)));
    }

    @Test
    @DisplayName("Trop de ports : pas d'éditeur")
    void refusesTooManyPorts() {
        List<BoardPort> ports = IntStream.range(0, 6)
                .mapToObj(i -> new BoardPort("I" + i, 32, true)).toList();
        assertTrue(PinoutEditor.of(Pinout.EMPTY, ports).isEmpty());
    }
}
