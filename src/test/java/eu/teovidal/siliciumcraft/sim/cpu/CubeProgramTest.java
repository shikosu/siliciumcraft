package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Le cube en fil de fer {@code assets/siliciumcraft/programs/cube_rv32.s} sur un châssis de tier 1. L'écran est comparé à un
 * calcul de référence en {@code double}, qui reprend les formules du programme x86 d'origine.
 */
class CubeProgramTest {

    /** Un tick de jeu (50 ms), en picosecondes. */
    private static final long TICK_PS = 50_000_000_000L;
    private static final double TICKS_PER_SECOND = 20;
    private static final int PLENTY = 10_000_000;
    /** Une carte de quatre puces de tier 1. */
    private static final int ROM_BYTES = 16 * 1024;
    private static final int RAM_BYTES = 4 * 1024;
    private static final long ROM_ACCESS_PS = 450_000;
    private static final long RAM_ACCESS_PS = 200_000;
    /** Portes et bascules du joueur : rapides, puis dix fois plus lentes (picosecondes). */
    private static final long[] FAST = {10_000, 20_000};
    private static final long[] SLOW = {100_000, 200_000};

    /** Dernière séquence de chaque image : le curseur revient au repos. */
    private static final String END_OF_FRAME = "\u001B[24;80H";
    private static final int HELP_ROW = 23;

    // Valeurs de cube_mv.asm.
    private static final double FOCAL = 200;
    private static final double CAMERA = 3.5;
    private static final double INCREMENT = 0.005;
    private static final double DAMPING = 0.98;
    private static final double INITIAL_SPEED_Y = 0.02;
    private static final double[][] VERTICES = {{-1, -1, -1}, {1, -1, -1}, {1, 1, -1}, {-1, 1, -1},
            {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}};
    private static final int[][] EDGES = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    /** L'image de 256 pixels de côté occupe 46 colonnes (à partir de la 17e) et 23 lignes. */
    private static final double IMAGE_SIZE = 256;
    private static final double VIEW_COLUMNS = 46;
    private static final double VIEW_ROWS = 23;
    private static final double VIEW_LEFT = 17;
    /** Écart toléré entre une case dessinée et l'arête de référence, en cases. */
    private static final double EDGE_TOLERANCE = 1.5;

    /** Les angles et vitesses du programme d'origine, image par image. */
    private static final class Reference {
        private final double[] angles = new double[3];
        private final double[] speeds = {0, INITIAL_SPEED_Y, 0};

        void reset() {
            java.util.Arrays.fill(angles, 0);
            java.util.Arrays.fill(speeds, 0);
        }

        void push(int axis, int steps) {
            speeds[axis] += steps * INCREMENT;
        }

        void frame() {
            for (int axis = 0; axis < 3; axis++) {
                angles[axis] += speeds[axis];
                speeds[axis] *= DAMPING;
            }
        }

        /** @return les 8 sommets en cases : colonne puis ligne, sans arrondi */
        double[][] project() {
            double[][] result = new double[VERTICES.length][];
            for (int i = 0; i < VERTICES.length; i++) {
                double[] p = VERTICES[i].clone();
                rotate(p, 0, 1, angles[2]);
                rotate(p, 0, 2, angles[1]);
                rotate(p, 1, 2, angles[0]);
                double z = Math.max(0.1, p[2] + CAMERA);
                double x = p[0] / z * FOCAL + IMAGE_SIZE / 2;
                double y = p[1] / z * FOCAL + IMAGE_SIZE / 2;
                result[i] = new double[] {VIEW_LEFT + x * VIEW_COLUMNS / IMAGE_SIZE, y * VIEW_ROWS / IMAGE_SIZE};
            }
            return result;
        }

        private static void rotate(double[] p, int a, int b, double angle) {
            double first = p[a] * Math.cos(angle) - p[b] * Math.sin(angle);
            double second = p[a] * Math.sin(angle) + p[b] * Math.cos(angle);
            p[a] = first;
            p[b] = second;
        }
    }

    private final TerminalBuffer screen = new TerminalBuffer();
    private final StringBuilder pending = new StringBuilder();
    private Computer computer;
    private long sentBytes;
    private int frames;

    private static AsmResult assemble() throws IOException {
        try (InputStream stream = CubeProgramTest.class.getResourceAsStream("/assets/siliciumcraft/programs/cube_rv32.s")) {
            AsmResult result = Assembler.assemble(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(java.util.List.of(), result.errors());
            return result;
        }
    }

    private void start(long[] delays) throws IOException {
        byte[] image = assemble().image();
        assertTrue(image.length <= ROM_BYTES, "ROM : " + image.length);
        CpuSpec cpu = MacroSpec.cpu(delays[0], delays[1], 50_000_000).cpu(Lithography.T1);
        computer = new Computer(new ComputerSpec(cpu, RomImage.of(image), ROM_BYTES, RAM_BYTES, ROM_ACCESS_PS,
                RAM_ACCESS_PS, true));
    }

    /**
     * Un tick de jeu. L'écran reçoit les octets image par image ; {@code check} est appelé à la fin de
     * chacune.
     */
    private void tick(Runnable check) {
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.empty(), computer.stop(), "processeur arrêté en " + computer.pc());
        byte[] sent = computer.devices().takeSent();
        sentBytes += sent.length;
        pending.append(new String(sent, StandardCharsets.ISO_8859_1));
        int end;
        while ((end = pending.indexOf(END_OF_FRAME)) >= 0) {
            int length = end + END_OF_FRAME.length();
            screen.write(pending.substring(0, length).getBytes(StandardCharsets.ISO_8859_1));
            pending.delete(0, length);
            frames++;
            check.run();
        }
    }

    /** Laisse passer des images en suivant la référence ; la dernière est vérifiée, et une sur {@code every}. */
    private void runFrames(Reference reference, int count, int every) {
        int target = frames + count;
        while (frames < target) {
            tick(() -> {
                reference.frame();
                if (frames % every == 0 || frames == target) {
                    assertCube(reference);
                }
            });
        }
    }

    private void type(String keys) {
        computer.devices().receive(keys.getBytes(StandardCharsets.UTF_8));
    }

    private boolean drawn(int row, int column) {
        return row >= 0 && row < HELP_ROW && column >= 0 && column < TerminalBuffer.COLUMNS
                && screen.charAt(row, column) == '#';
    }

    /** @return ce qui ne va pas, ou {@code null} si l'écran montre le cube de la référence */
    private String difference(Reference reference) {
        double[][] points = reference.project();
        for (int i = 0; i < points.length; i++) {
            int column = (int) points[i][0];
            int row = (int) points[i][1];
            boolean found = false;
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    found |= drawn(row + dr, column + dc);
                }
            }
            if (!found) {
                return "sommet " + i + " absent en ligne " + row + ", colonne " + column;
            }
        }
        for (int row = 0; row < HELP_ROW; row++) {
            for (int column = 0; column < TerminalBuffer.COLUMNS; column++) {
                char value = screen.charAt(row, column);
                if (value != ' ' && (value != '#' || !nearAnEdge(points, column + 0.5, row + 0.5))) {
                    return "reste « " + value + " » en ligne " + row + ", colonne " + column;
                }
            }
        }
        return null;
    }

    private static boolean nearAnEdge(double[][] points, double x, double y) {
        for (int[] edge : EDGES) {
            double[] a = points[edge[0]];
            double[] b = points[edge[1]];
            double dx = b[0] - a[0];
            double dy = b[1] - a[1];
            double length = dx * dx + dy * dy;
            double t = length == 0 ? 0 : Math.clamp(((x - a[0]) * dx + (y - a[1]) * dy) / length, 0, 1);
            if (Math.hypot(x - a[0] - t * dx, y - a[1] - t * dy) <= EDGE_TOLERANCE) {
                return true;
            }
        }
        return false;
    }

    private void assertCube(Reference reference) {
        String difference = difference(reference);
        assertEquals(null, difference, () -> "image " + frames + " : " + difference + "\n" + picture());
    }

    private String picture() {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < TerminalBuffer.ROWS; row++) {
            text.append(screen.line(row)).append('\n');
        }
        return text.toString();
    }

    private void assertHelpLine() {
        assertTrue(screen.line(HELP_ROW).startsWith("  Fl"), "aide : " + screen.line(HELP_ROW));
        assertTrue(screen.line(HELP_ROW).contains("Espace"), "aide : " + screen.line(HELP_ROW));
    }

    @Test
    @DisplayName("Au démarrage, le cube tourne autour de Y comme dans la référence, puis s'arrête")
    void drawsTheSpinningCube() throws IOException {
        start(FAST);
        Reference reference = new Reference();
        runFrames(reference, 1, 1);
        System.out.println(picture());
        runFrames(reference, 40, 1);
        System.out.println(picture());
        assertHelpLine();
        runFrames(reference, 400, 10);
        long before = sentBytes;
        runFrames(reference, 20, 1);
        assertEquals(20L * END_OF_FRAME.length(), sentBytes - before, "cube arrêté : rien à redessiner");
    }

    @Test
    @DisplayName("Flèches, W, S, R et Espace, avec une flèche coupée en trois envois")
    void followsTheKeys() throws IOException {
        start(FAST);
        Reference reference = new Reference();
        runFrames(reference, 3, 1);
        // Chaque cas part de zéro, pour que la position finale ne dépende que de la touche.
        String[] keys = {"\u001B[A\u001B[A", "\u001B[B\u001B[B", "\u001B[C\u001B[C", "\u001B[D\u001B[D",
                "ww", "SS"};
        int[][] pushes = {{0, 2}, {0, -2}, {1, 2}, {1, -2}, {2, 2}, {2, -2}};
        for (int i = 0; i < keys.length; i++) {
            type("R");
            reference.reset();
            runFrames(reference, 3, 1);
            type(keys[i]);
            reference.push(pushes[i][0], pushes[i][1]);
            runFrames(reference, 120, 5);
            Reference opposite = new Reference();
            opposite.reset();
            opposite.push(pushes[i][0], -pushes[i][1]);
            for (int frame = 0; frame < 120; frame++) {
                opposite.frame();
            }
            assertFalse(difference(opposite) == null, "sens inversé non détecté pour le cas " + i);
        }

        type("r");
        reference.reset();
        runFrames(reference, 3, 1);
        for (String part : new String[] {"\u001B", "[", "C"}) {
            type(part);
            runFrames(reference, 2, 1);
        }
        reference.push(1, 1);
        runFrames(reference, 100, 5);

        // Espace fige le cube là où il est, les autres touches et séquences ne font rien.
        type("w ");
        runFrames(reference, 1, 1);
        java.util.Arrays.fill(reference.speeds, 0);
        String frozen = picture();
        type("\u001B[3~aqz\n\u001Bx");
        runFrames(reference, 10, 1);
        assertEquals(frozen, picture());
    }

    @Test
    @DisplayName("Des milliers d'images : pas d'arrêt, pas de défilement, pas de traces")
    void survivesALongRun() throws IOException {
        start(FAST);
        Reference reference = new Reference();
        runFrames(reference, 1, 1);
        String[] keys = {"\u001B[A", "\u001B[C", "w", "\u001B[B", "\u001B[D", "s"};
        int[][] pushes = {{0, 1}, {1, 1}, {2, 1}, {0, -1}, {1, -1}, {2, -1}};
        for (int round = 0; round < 100; round++) {
            // De une à huit frappes du même genre : des rotations lentes et des rapides.
            int kind = round * 5 % keys.length;
            int repeat = 1 + round % 8;
            type(keys[kind].repeat(repeat) + keys[(kind + 1) % keys.length]);
            reference.push(pushes[kind][0], pushes[kind][1] * repeat);
            reference.push(pushes[(kind + 1) % keys.length][0], pushes[(kind + 1) % keys.length][1]);
            runFrames(reference, 20, 4);
            assertHelpLine();
        }
        assertTrue(frames > 2000, "images : " + frames);
    }

    @Test
    @DisplayName("Cadence sur le tier 1 : environ 10 images par seconde avec des portes rapides")
    void keepsItsPace() throws IOException {
        int waitStart = assemble().symbols().get("attente").intValue();
        int waitEnd = assemble().symbols().get("fin_attente").intValue();
        for (long[] delays : new long[][] {FAST, SLOW}) {
            start(delays);
            pending.setLength(0);
            double hertz = computer.frequencyHz();

            // Cadence réelle, liaison série comprise, pendant que le cube tourne vite.
            int ticks = 200;
            for (int i = 0; i < 10; i++) {
                tick(() -> { });
            }
            frames = 0;
            long bytes = sentBytes;
            for (int i = 0; i < ticks; i++) {
                if (i % 10 == 0) {
                    type("\u001B[A\u001B[Cw");
                }
                tick(() -> { });
            }
            double perSecond = frames / (ticks / TICKS_PER_SECOND);
            double bytesPerFrame = (double) (sentBytes - bytes) / frames;

            // Cycles de calcul d'une image : tout sauf la boucle d'attente, relevé tous les 40 cycles.
            long slicePs = Math.round(40 * 1.0e12 / hertz);
            long busy = 0;
            int counted = 0;
            boolean waiting = false;
            while (counted <= 20) {
                long cycles = computer.run(slicePs, PLENTY).cyclesQ8() / CycleCosts.ONE;
                computer.devices().takeSent();
                boolean now = computer.pc() >= waitStart && computer.pc() < waitEnd;
                if (waiting && !now) {
                    counted++;
                }
                if (now && !waiting && counted % 5 == 0) { // une fois, entre deux images
                    type("\u001B[A\u001B[C");
                }
                waiting = now;
                if (!now && counted > 0 && counted <= 20) {
                    busy += cycles;
                }
            }
            System.out.printf("Cube : %.0f kHz, %d cycles par image, %.0f octets par image, %.1f images/s%n",
                    hertz / 1000, busy / 20, bytesPerFrame, perSecond);
            if (delays == FAST) {
                assertTrue(perSecond > 8 && perSecond <= 10.1, "images/s : " + perSecond);
            } else {
                assertTrue(perSecond > 1, "images/s : " + perSecond);
            }
        }
        System.out.println("Cube : image de " + assemble().image().length + " octets");
    }
}
