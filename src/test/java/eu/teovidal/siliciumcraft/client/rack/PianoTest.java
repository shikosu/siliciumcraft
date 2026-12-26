package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

class PianoTest {

    @Test
    void trackerRows() {
        assertEquals(OptionalInt.of(0), Piano.keyOfCode(GLFW.GLFW_KEY_Z));
        assertEquals(OptionalInt.of(1), Piano.keyOfCode(GLFW.GLFW_KEY_S));
        assertEquals(OptionalInt.of(12), Piano.keyOfCode(GLFW.GLFW_KEY_COMMA));
        assertEquals(OptionalInt.of(16), Piano.keyOfCode(GLFW.GLFW_KEY_SLASH));
        assertEquals(OptionalInt.of(12), Piano.keyOfCode(GLFW.GLFW_KEY_Q));
        assertEquals(OptionalInt.of(13), Piano.keyOfCode(GLFW.GLFW_KEY_2));
        assertEquals(OptionalInt.of(28), Piano.keyOfCode(GLFW.GLFW_KEY_P));
        assertEquals(OptionalInt.empty(), Piano.keyOfCode(GLFW.GLFW_KEY_A));
        assertEquals(List.of(GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_Q), Piano.codes(12));
        for (int key = 0; key < Piano.KEYS; key++) {
            for (int code : Piano.codes(key)) {
                assertEquals(OptionalInt.of(key), Piano.keyOfCode(code));
            }
            assertTrue(!Piano.codes(key).isEmpty());
        }
        assertEquals(29, Piano.KEYS);
        assertEquals(17, Piano.WHITE_KEYS);
    }

    @Test
    void blackKeysComeBeforeWhiteOnes() {
        Piano.Board board = Piano.board(10, 20, 18, 90);
        Box cSharp = board.keys().get(1);
        // La noire recouvre les deux blanches voisines.
        assertTrue(cSharp.intersects(board.keys().get(0)) && cSharp.intersects(board.keys().get(2)));
        assertEquals(OptionalInt.of(1), board.keyAt(cSharp.x() + 1, cSharp.y() + 1));
        assertEquals(OptionalInt.of(1), board.keyAt(cSharp.right() - 1, cSharp.y() + 1));
        assertEquals(OptionalInt.of(0), board.keyAt(cSharp.x() + 1, cSharp.bottom() + 1));
        assertEquals(OptionalInt.of(2), board.keyAt(cSharp.right() - 1, cSharp.bottom() + 1));
        assertEquals(OptionalInt.empty(), board.keyAt(9, 30));
        assertEquals(OptionalInt.empty(), board.keyAt(10 + 17 * 18, 30));
    }

    @Test
    void notesStayWithinFiveVolts() {
        assertEquals(OptionalInt.of(0), Piano.semitone(0, 0));
        assertEquals(OptionalInt.of(-48), Piano.semitone(0, Piano.LOWEST_OCTAVE));
        assertEquals(OptionalInt.of(60), Piano.semitone(12, Piano.HIGHEST_OCTAVE));
        assertEquals(OptionalInt.empty(), Piano.semitone(13, Piano.HIGHEST_OCTAVE));
    }
}
