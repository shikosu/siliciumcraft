package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Le jeu d'échecs {@code assets/siliciumcraft/programs/chess_rv32.s} sur un châssis de tier 1 : le vrai assembleur, le vrai
 * ordinateur, et un écran de terminal qui reçoit ce que le programme envoie.
 */
class ChessProgramTest {

    /** Un tick de jeu (50 ms), en picosecondes. */
    private static final long TICK_PS = 50_000_000_000L;
    private static final int PLENTY = 10_000_000;
    private static final int MAX_TICKS = 200;
    /** Une carte de quatre puces de tier 1. */
    private static final int ROM_BYTES = 16 * 1024;
    private static final int RAM_BYTES = 4 * 1024;
    private static final long ROM_ACCESS_PS = 450_000;
    private static final long RAM_ACCESS_PS = 200_000;

    private static final List<String> START = List.of(
            "8 r n b q k b n r",
            "7 p p p p p p p p",
            "6 . . . . . . . .",
            "5 . . . . . . . .",
            "4 . . . . . . . .",
            "3 . . . . . . . .",
            "2 P P P P P P P P",
            "1 R N B Q K B N R",
            "  a b c d e f g h");

    /** Ligne du message et de l'invite sur l'écran. */
    private static final int MESSAGE_ROW = 11;
    private static final int PROMPT_ROW = 12;

    private final TerminalBuffer screen = new TerminalBuffer();
    private Computer computer;
    private int sentBytes;

    private static byte[] image() throws IOException {
        try (InputStream stream = ChessProgramTest.class.getResourceAsStream("/assets/siliciumcraft/programs/chess_rv32.s")) {
            AsmResult result = Assembler.assemble(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(List.of(), result.errors());
            return result.image();
        }
    }

    /** @param gatePs délai de la porte NAND du joueur, {@code registerPs} celui de sa bascule */
    private static Computer chassis(long gatePs, long registerPs) throws IOException {
        byte[] image = image();
        assertTrue(image.length <= ROM_BYTES, "ROM : " + image.length);
        CpuSpec cpu = MacroSpec.cpu(gatePs, registerPs, 50_000_000).cpu(Lithography.T1);
        return new Computer(new ComputerSpec(cpu, RomImage.of(image), ROM_BYTES, RAM_BYTES, ROM_ACCESS_PS,
                RAM_ACCESS_PS, true));
    }

    private void start() throws IOException {
        computer = chassis(10_000, 20_000);
        ticks(2);
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            computer.run(TICK_PS, PLENTY);
            byte[] sent = computer.devices().takeSent();
            sentBytes += sent.length;
            screen.write(sent);
        }
        assertEquals(java.util.Optional.empty(), computer.stop(), "processeur arrêté en " + computer.pc());
    }

    /** Tape au clavier, puis laisse tourner jusqu'à ce que plus rien n'arrive. */
    private void type(String keys) {
        computer.devices().receive(keys.getBytes(StandardCharsets.UTF_8));
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            int before = sentBytes;
            ticks(1);
            if (sentBytes == before) {
                return;
            }
        }
        throw new AssertionError("le programme n'arrête pas d'écrire");
    }

    private void assertBoard(List<String> expected) {
        for (int row = 0; row < expected.size(); row++) {
            assertEquals(expected.get(row), screen.line(row), "ligne " + row);
        }
    }

    private String message() {
        return screen.line(MESSAGE_ROW);
    }

    private String rank(int number) {
        return screen.line(8 - number);
    }

    private void play(String move, String answer) {
        type(move + "\n");
        assertEquals(answer, message(), move);
        assertEquals(">", screen.line(PROMPT_ROW), move);
    }

    @Test
    @DisplayName("Échiquier de départ, e2e4, un coup illégal et une prise")
    void playsAGame() throws IOException {
        start();
        assertBoard(START);
        assertEquals(">", screen.line(PROMPT_ROW));
        play("e2e4", "PB");
        assertEquals("4 . . . . P . . .", rank(4));
        assertEquals("2 P P P P . P P P", rank(2));
        play("e4e6", "!!"); // deux cases hors de la rangée de départ
        play("a1a3", "!!"); // la tour ne saute pas son pion
        play("g1e2", "NB");
        play("d7d5", "pN");
        play("e4d5", "PB"); // prise par un pion
        assertEquals("5 . . . P . . . .", rank(5));
        play("d8d5", "qN"); // prise par la dame, en descendant tout droit
        assertEquals("5 . . . q . . . .", rank(5));
    }

    @Test
    @DisplayName("Fous et dames dans les quatre diagonales")
    void movesOnEveryDiagonal() throws IOException {
        start();
        play("e2e4", "PB");
        play("d7d6", "pN");
        play("c8g4", "bN"); // vers le bas à droite : faux dans l'original
        play("g4e6", "bN"); // vers le haut à gauche
        play("e6c4", "bN"); // vers le bas à gauche : faux dans l'original
        play("c4d5", "bN"); // vers le haut à droite
        play("d1g4", "QB");
        play("a1h8", "!!"); // pas un coup de tour
        play("h8a1", "!!"); // ni de tour, et la diagonale ne doit pas sortir du tableau
    }

    @Test
    @DisplayName("Un pion ne prend que sur les deux colonnes voisines")
    void pawnsCaptureOnlyNextDoor() throws IOException {
        start();
        play("e2e4", "PB");
        play("e4e5", "PB");
        play("d7d6", "pN");
        play("g7g6", "pN");
        play("e5g6", "!!"); // deux colonnes d'écart : accepté par l'original
        play("d6h5", "!!");
        play("d6e5", "pN");
        play("d2d4", "PB");
        play("e5d4", "pN"); // vers le bas à gauche
    }

    @Test
    @DisplayName("Saisies absurdes, ligne vide, ligne trop longue et cases hors de l'échiquier")
    void refusesNonsense() throws IOException {
        start();
        for (String nonsense : List.of("", "zz99", "e2", "e2e4x", "i2i4", "e0e4", "e2e9", "E2E4", "    ",
                "a1a1", "e3e4", "`2e4", "e2e4e2e4e2e4e2e4e2e4e2e4")) {
            play(nonsense, "!!");
        }
        assertBoard(START);
        assertTrue(screen.bells() > 0, "bip quand le tampon est plein");
        play("e2e4", "PB");
    }

    @Test
    @DisplayName("Écho, retour arrière, flèches et touches ignorées")
    void editsTheLine() throws IOException {
        start();
        type("e2e5");
        assertEquals("> e2e5", screen.line(PROMPT_ROW));
        type("\b");
        assertEquals("> e2e", screen.line(PROMPT_ROW));
        type("\u001B[A\u001B[D\u001B[3~\té");
        assertEquals("> e2e", screen.line(PROMPT_ROW));
        play("4", "PB");
        type("\b\b\b"); // rien à effacer : l'invite reste
        assertEquals(">", screen.line(PROMPT_ROW));
        type("e7e5abcdefghijklmnop" + "\b".repeat(12) + "\n");
        assertEquals("pN", message());
    }

    @Test
    @DisplayName("q : un message, puis reprise ou nouvelle partie")
    void offersANewGame() throws IOException {
        start();
        play("e2e4", "PB");
        type("q\n");
        assertTrue(screen.line(PROMPT_ROW + 1).startsWith("Impossible de quitter"), screen.line(PROMPT_ROW + 1));
        type("peut-être\n");
        type("n\n");
        assertEquals("4 . . . . P . . .", rank(4));
        assertEquals("", message());
        type("Q\n");
        type("o\n");
        assertBoard(START);
    }

    @Test
    @DisplayName("Plusieurs coups collés d'un coup : aucun octet perdu malgré la file d'émission pleine")
    void survivesAPaste() throws IOException {
        start();
        type("e2e4\ne7e5\ng1f3\nb8c6\nf1c4\ng8f6\n");
        assertEquals("nN", message());
        assertBoard(List.of(
                "8 r . b q k b . r",
                "7 p p p p . p p p",
                "6 . . n . . n . .",
                "5 . . . . p . . .",
                "4 . . B . P . . .",
                "3 . . . . . N . .",
                "2 P P P P . P P P",
                "1 R N B Q K . . R",
                "  a b c d e f g h"));
    }

    @Test
    @DisplayName("L'affichage après un coup prend moins d'une seconde")
    void redrawsFast() throws IOException {
        // Porte et bascule rapides, puis dix fois plus lentes.
        for (long[] delays : new long[][] {{10_000, 20_000}, {100_000, 200_000}}) {
            computer = chassis(delays[0], delays[1]);
            ticks(4);
            type("");
            computer.devices().receive("e2e4".getBytes(StandardCharsets.UTF_8));
            ticks(4);
            double hertz = computer.frequencyHz();
            long slicePs = Math.round(100 * 1.0e12 / hertz); // 100 cycles
            computer.devices().receive(new byte[] {'\n'});
            long cycles = 0;
            long lastOutput = 0;
            StringBuilder sent = new StringBuilder();
            for (int slice = 0; slice < 20_000; slice++) {
                cycles += computer.run(slicePs, PLENTY).cyclesQ8() / CycleCosts.ONE;
                byte[] bytes = computer.devices().takeSent();
                if (bytes.length > 0) {
                    sent.append(new String(bytes, StandardCharsets.ISO_8859_1));
                    lastOutput = cycles;
                }
                if (sent.toString().endsWith("\n> ")) {
                    break;
                }
            }
            assertTrue(sent.toString().endsWith("\n> "), "affichage inachevé");
            double seconds = lastOutput / hertz;
            System.out.printf("Échecs : %d cycles, %d octets, %.1f ms à %.0f kHz%n", lastOutput,
                    sent.length(), seconds * 1000, hertz / 1000);
            assertTrue(sent.length() <= Peripherals.TX_BYTES, "tient en un tick : " + sent.length());
            assertTrue(seconds < 1, seconds + " s");
        }
        System.out.println("Échecs : image de " + image().length + " octets");
    }
}
