package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TerminalBufferTest {

    private static final String ESC = "\u001B[";
    /** Un peu de tout : couleurs, déplacements, effacements, retour à la ligne, séquences douteuses. */
    private static final String SCRIPT = "Bonjour é à ÿ € ┌─┐\n" + ESC + "1;31mrouge" + ESC + "0m\tfin\r>"
            + ESC + "5;10Hici" + ESC + "K" + ESC + "2A^" + ESC + "3B_" + ESC + "4C>" + ESC + "2D<" + ESC + "7m!"
            + ESC + "?25l\u001B(B\u001B" + "7" + ESC + "99;99H" + "0123456789" + ESC + "H\b\u0007x" + ESC
            + "123456789012345678901234567890123456789mz" + ESC + "1;2;3;4;5;6;7;8;9;10mw" + ESC + "2J*";

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static TerminalBuffer typed(String text) {
        TerminalBuffer buffer = new TerminalBuffer();
        buffer.write(bytes(text));
        return buffer;
    }

    private static void assertCursor(TerminalBuffer buffer, int row, int column) {
        assertEquals(row + "," + column, buffer.cursorRow() + "," + buffer.cursorColumn());
    }

    @Test
    @DisplayName("Texte accentué, CR, LF, retour arrière, tabulation et BEL")
    void controls() {
        TerminalBuffer buffer = typed("abc\rX\nfi\bn\té\u0007\u0085\u007F");
        assertEquals("Xbc", buffer.line(0));
        assertEquals("fn      é", buffer.line(1));
        assertCursor(buffer, 1, 9);
        assertEquals(1, buffer.bells());
        // La tabulation s'arrête à la dernière colonne.
        assertCursor(typed("\t".repeat(30)), 0, 79);
    }

    private static TerminalBuffer received(int... bytes) {
        TerminalBuffer buffer = new TerminalBuffer();
        byte[] data = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            data[i] = (byte) bytes[i];
        }
        buffer.write(data);
        return buffer;
    }

    @Test
    @DisplayName("UTF-8 : accents, euro et cadres, une case par caractère")
    void utf8() {
        TerminalBuffer buffer = typed("répond €\n┌─┐\n漢字|\u0085\u009B2J.");
        assertEquals("répond €", buffer.line(0));
        assertEquals("┌─┐", buffer.line(1));
        // Un caractère large ne prend qu'une case ; les contrôles U+0080 à U+009F sont ignorés.
        assertEquals("漢字|2J.", buffer.line(2));
    }

    @Test
    @DisplayName("Un caractère coupé entre deux envois, et même sauvegardé entre les deux")
    void utf8Cut() {
        byte[] text = bytes("é€┌");
        for (int cut = 0; cut <= text.length; cut++) {
            TerminalBuffer first = new TerminalBuffer();
            first.write(Arrays.copyOfRange(text, 0, cut));
            TerminalBuffer second = TerminalBuffer.load(first.save());
            second.write(Arrays.copyOfRange(text, cut, text.length));
            assertEquals("é€┌", second.line(0), "coupure à " + cut);
        }
    }

    @Test
    @DisplayName("Suites invalides, trop longues ou hors du plan de base : U+FFFD, et la suite reste lisible")
    void utf8Invalid() {
        assertEquals("\uFFFDA", received(0xC3, 'A').line(0));
        assertEquals("\uFFFDA", received(0xE2, 0x82, 'A').line(0));
        assertEquals("\uFFFDA", received(0xA9, 'A').line(0));
        assertEquals("\uFFFDA", received(0xFF, 'A').line(0));
        // Formes trop longues de « / » : jamais lues comme lui.
        assertEquals("\uFFFD\uFFFDA", received(0xC0, 0xAF, 'A').line(0));
        assertEquals("\uFFFD\uFFFD\uFFFDA", received(0xE0, 0x80, 0xAF, 'A').line(0));
        // Un surrogate encodé, puis un émoji : quatre octets, un seul remplacement.
        assertEquals("\uFFFD\uFFFD\uFFFDA", received(0xED, 0xA0, 0x80, 'A').line(0));
        assertEquals("\uFFFDA", received(0xF0, 0x9F, 0x98, 0x80, 'A').line(0));
        // Une séquence d'échappement interrompt un caractère sans se perdre.
        assertEquals("\uFFFDB", received(0xC3, 0x1B, '[', '1', 'm', 'B').line(0));
    }

    @Test
    @DisplayName("Passage à la ligne différé après la colonne 80, puis défilement")
    void wrapAndScroll() {
        TerminalBuffer buffer = typed("a".repeat(80));
        assertCursor(buffer, 0, 79);
        buffer.write(bytes("\n"));
        assertCursor(buffer, 1, 0); // pas de ligne vide en trop
        buffer.write(bytes("b".repeat(81)));
        assertEquals("b", buffer.line(2));

        TerminalBuffer scrolled = new TerminalBuffer();
        for (int i = 0; i < 30; i++) {
            scrolled.write(bytes("ligne " + i + (i < 29 ? "\n" : "")));
        }
        assertEquals("ligne 6", scrolled.line(0));
        assertEquals("ligne 29", scrolled.line(TerminalBuffer.ROWS - 1));
    }

    @Test
    @DisplayName("Séquences VT100 : position, déplacements, effacements, couleurs")
    void sequences() {
        TerminalBuffer buffer = typed(ESC + "3;5HX");
        assertEquals('X', buffer.charAt(2, 4));
        buffer.write(bytes(ESC + "A" + ESC + "2D"));
        assertCursor(buffer, 1, 3);
        buffer.write(bytes(ESC + "99B" + ESC + "999C"));
        assertCursor(buffer, 23, 79);
        buffer.write(bytes(ESC + "H"));
        assertCursor(buffer, 0, 0);
        buffer.write(bytes("abcdef" + ESC + "1;3H" + ESC + "K"));
        assertEquals("ab", buffer.line(0));
        buffer.write(bytes(ESC + "2J"));
        assertEquals("", buffer.line(2));
        assertCursor(buffer, 0, 2); // ESC[2J ne déplace pas le curseur

        buffer.write(bytes(ESC + "1;7;32mA" + ESC + "mB" + ESC + "34;1mC" + ESC + "39mD"));
        assertEquals(TerminalBuffer.BOLD | TerminalBuffer.INVERSE | 2, buffer.attributeAt(0, 2));
        assertEquals(TerminalBuffer.DEFAULT_COLOR, buffer.attributeAt(0, 3));
        assertEquals(TerminalBuffer.BOLD | 4, buffer.attributeAt(0, 4));
        assertEquals(TerminalBuffer.BOLD | TerminalBuffer.DEFAULT_COLOR, buffer.attributeAt(0, 5));
    }

    @Test
    @DisplayName("Une séquence inconnue ou démesurée disparaît sans casser la suite")
    void junk() {
        assertEquals("ok", typed(ESC + "?1049h" + ESC + "200~\u001B(B\u001B7o" + ESC + "5qk").line(0));
        assertEquals("ok", typed(ESC + "1".repeat(100_000) + "Hok").line(0));
        assertEquals("ok", typed(ESC + ";".repeat(100_000) + "mok").line(0));
        // Des nombres énormes sont bornés ; un contrôle au milieu agit ; CAN abandonne.
        assertCursor(typed(ESC + "99999999999999C"), 0, 79);
        assertEquals("b", typed("a" + ESC + "\r2Kb").line(0).substring(0, 1));
        assertEquals("ok", typed(ESC + "12\u0018ok").line(0));
    }

    @Test
    @DisplayName("Coupé à n'importe quelle position, et même sauvegardé entre les deux, le résultat est le même")
    void cutAnywhere() {
        byte[] script = bytes(SCRIPT);
        byte[] expected = typed(SCRIPT).save();
        for (int cut = 0; cut <= script.length; cut++) {
            TerminalBuffer first = new TerminalBuffer();
            first.write(Arrays.copyOfRange(script, 0, cut));
            TerminalBuffer second = TerminalBuffer.load(first.save());
            second.write(Arrays.copyOfRange(script, cut, script.length));
            assertArrayEquals(expected, second.save(), "coupure à " + cut);
        }
    }

    @Test
    @DisplayName("Des octets au hasard (graine fixe) ne font jamais sortir le curseur de l'écran")
    void randomInput() {
        Random random = new Random(20261223L);
        byte[] favourites = bytes("\u001B[;0123456789HABCDJKm?\n\r\b\t");
        TerminalBuffer whole = new TerminalBuffer();
        TerminalBuffer relayed = new TerminalBuffer();
        for (int round = 0; round < 3_000; round++) {
            byte[] data = new byte[1 + random.nextInt(80)];
            random.nextBytes(data);
            for (int i = 0; i < data.length; i++) {
                if (random.nextInt(3) != 0) {
                    data[i] = favourites[random.nextInt(favourites.length)];
                }
            }
            whole.write(data);
            relayed = TerminalBuffer.load(relayed.save());
            relayed.write(data);
            assertTrue(whole.cursorRow() >= 0 && whole.cursorRow() < TerminalBuffer.ROWS
                    && whole.cursorColumn() >= 0 && whole.cursorColumn() < TerminalBuffer.COLUMNS);
        }
        assertArrayEquals(whole.save(), relayed.save());
    }

    @Test
    @DisplayName("Une sauvegarde abîmée donne un écran vierge ou borné, sans exception")
    void damagedSave() {
        byte[] blank = new TerminalBuffer().save();
        assertArrayEquals(blank, TerminalBuffer.load(new byte[0]).save());
        assertArrayEquals(blank, TerminalBuffer.load(new byte[12]).save());
        Random random = new Random(7);
        for (int round = 0; round < 500; round++) {
            byte[] noise = new byte[TerminalBuffer.SAVED_BYTES];
            random.nextBytes(noise);
            noise[0] = blank[0];
            TerminalBuffer buffer = TerminalBuffer.load(noise);
            buffer.write(bytes("42;7Hm\nabc" + ESC + "K"));
        }
    }
}
