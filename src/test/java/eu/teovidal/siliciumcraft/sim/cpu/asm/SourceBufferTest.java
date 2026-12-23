package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.asm.SourceBuffer.Move;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceBufferTest {

    private static SourceBuffer of(String text) {
        SourceBuffer buffer = new SourceBuffer();
        assertTrue(buffer.setText(text));
        return buffer;
    }

    private static void assertCursor(SourceBuffer buffer, int line, int column) {
        assertEquals(line, buffer.cursorLine(), "ligne");
        assertEquals(column, buffer.cursorColumn(), "colonne");
    }

    @Test
    void normalizesItsInput() {
        SourceBuffer buffer = of("a\r\nb\rc\td\u0001😀 # é");
        assertEquals("a\nb\nc   d # é", buffer.text());
        assertEquals(List.of("a", "b", "c   d # é"), buffer.lines());
        assertEquals(3, buffer.lineCount());
        assertEquals(buffer.text().getBytes(StandardCharsets.UTF_8).length, buffer.utf8Length());
    }

    @Test
    void movesByCharacterWordAndLine() {
        SourceBuffer buffer = of("    li a0, 10\nx\n    ret # fin");
        buffer.move(Move.WORD_RIGHT, false);
        assertCursor(buffer, 0, 6);
        buffer.move(Move.WORD_RIGHT, false);
        assertCursor(buffer, 0, 9);
        buffer.move(Move.WORD_RIGHT, false);
        assertCursor(buffer, 0, 10);
        buffer.move(Move.WORD_LEFT, false);
        assertCursor(buffer, 0, 9);
        buffer.move(Move.LINE_END, false);
        buffer.move(Move.RIGHT, false);
        assertCursor(buffer, 1, 0);
        buffer.move(Move.LEFT, false);
        assertCursor(buffer, 0, 13);
        buffer.move(Move.DOWN, false);
        assertCursor(buffer, 1, 1);
        buffer.move(Move.DOWN, false);
        assertCursor(buffer, 2, 13); // la colonne visée survit à une ligne courte
        buffer.moveLines(-20, false);
        assertCursor(buffer, 0, 0);
        buffer.move(Move.TEXT_END, false);
        assertCursor(buffer, 2, 13);
        buffer.setCursor(1, 99, false);
        assertCursor(buffer, 1, 1);
        buffer.setCursor(99, 2, false);
        assertCursor(buffer, 2, 2);
    }

    @Test
    void selectsCopiesAndPastes() {
        SourceBuffer buffer = of("abc\ndef");
        buffer.setCursor(0, 1, false);
        buffer.setCursor(1, 1, true);
        assertEquals("bc\nd", buffer.copy());
        assertEquals("bc\nd", buffer.cut());
        assertEquals("aef", buffer.text());
        buffer.move(Move.TEXT_END, false);
        buffer.insert("bc\nd");
        assertEquals("aefbc\nd", buffer.text());
        buffer.selectAll();
        buffer.insert("z");
        assertEquals("z", buffer.text());
        assertFalse(buffer.hasSelection());
    }

    @Test
    void deletes() {
        SourceBuffer buffer = of("add a0, a1\nret");
        buffer.setCursor(1, 0, false);
        buffer.backspace();
        assertEquals("add a0, a1ret", buffer.text());
        buffer.deleteForward();
        assertEquals("add a0, a1et", buffer.text());
        buffer.deleteWordLeft();
        assertEquals("add a0, et", buffer.text());
        buffer.setCursor(0, 0, false);
        buffer.deleteWordRight();
        assertEquals(" a0, et", buffer.text());
        buffer.backspace();
        assertEquals(" a0, et", buffer.text());
    }

    @Test
    @DisplayName("Annuler regroupe la frappe mot par mot")
    void undoesAndRedoes() {
        SourceBuffer buffer = of("");
        for (char c : "li a0".toCharArray()) {
            buffer.insert(String.valueOf(c));
        }
        assertTrue(buffer.undo());
        assertEquals("li", buffer.text());
        assertCursor(buffer, 0, 2);
        assertTrue(buffer.undo());
        assertEquals("", buffer.text());
        assertFalse(buffer.undo());
        assertTrue(buffer.redo());
        assertTrue(buffer.redo());
        assertEquals("li a0", buffer.text());
        assertFalse(buffer.redo());
        buffer.undo();
        buffer.insert("x");
        assertFalse(buffer.redo());
    }

    @Test
    void indents() {
        SourceBuffer buffer = of("ab\n\ncd\nef");
        buffer.setCursor(0, 1, false);
        buffer.tab();
        assertEquals("a   b\n\ncd\nef", buffer.text());
        buffer.undo();
        buffer.setCursor(3, 0, true); // « ef » n'est pas touchée
        buffer.tab();
        assertEquals("    ab\n\n    cd\nef", buffer.text());
        buffer.unindent();
        assertEquals("ab\n\ncd\nef", buffer.text());
        buffer.unindent();
        assertEquals("ab\n\ncd\nef", buffer.text());
        buffer.setCursor(3, 1, false);
        buffer.tab();
        buffer.unindent();
        assertEquals("ab\n\ncd\nf", buffer.text().replace("e   ", ""));
    }

    @Test
    void refusesToGrowBeyondTheLimit() {
        SourceBuffer buffer = of("a".repeat(Assembler.MAX_SOURCE_BYTES - 1));
        assertFalse(buffer.insert("é"));
        assertTrue(buffer.insert("b"));
        assertFalse(buffer.insert("c"));
        assertFalse(buffer.tab());
        assertEquals(Assembler.MAX_SOURCE_BYTES, buffer.utf8Length());
        assertFalse(buffer.setText("é".repeat(40_000)));
        assertEquals(Assembler.MAX_SOURCE_BYTES, buffer.utf8Length());
    }

    @Test
    @DisplayName("Opérations aléatoires : annuler tout rend le texte d'origine")
    void staysConsistent() {
        Random random = new Random(3);
        for (int run = 0; run < 200; run++) {
            SourceBuffer buffer = of("start:\n    nop # é\n    ret\n");
            String original = buffer.text();
            for (int step = 0; step < 60; step++) {
                switch (random.nextInt(11)) {
                    case 0 -> buffer.insert(random.nextBoolean() ? "x" : " ");
                    case 1 -> buffer.insert("é\n\tz");
                    case 2 -> buffer.backspace();
                    case 3 -> buffer.deleteWordRight();
                    case 4 -> buffer.move(Move.values()[random.nextInt(Move.values().length)], random.nextBoolean());
                    case 5 -> buffer.tab();
                    case 6 -> buffer.unindent();
                    case 7 -> buffer.cut();
                    case 8 -> buffer.undo();
                    case 9 -> buffer.redo();
                    default -> buffer.setCursor(random.nextInt(6), random.nextInt(12), random.nextBoolean());
                }
                assertEquals(buffer.text().getBytes(StandardCharsets.UTF_8).length, buffer.utf8Length());
                assertTrue(buffer.selectionEnd() <= buffer.text().length());
            }
            while (buffer.undo()) {
                // jusqu'au début
            }
            assertEquals(original, buffer.text());
        }
    }
}
