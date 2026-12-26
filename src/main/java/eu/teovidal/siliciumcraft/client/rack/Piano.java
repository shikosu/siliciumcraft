package eu.teovidal.siliciumcraft.client.rack;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.IntStream;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;

/**
 * Le piano de l'écran du clavier : deux octaves et un tiers, d'un do à un mi. Une touche est désignée par son rang en
 * demi-tons depuis le do de gauche ; à l'octave 0, ce do est celui du milieu.
 */
public final class Piano {

    public static final int LOWEST_OCTAVE = -4;
    public static final int HIGHEST_OCTAVE = 4;
    private static final int SEMITONES = Knobs.SEMITONES_PER_V;

    /** Rangée du bas, à partir du premier do. Positions d'un clavier américain : la même main en AZERTY. */
    private static final int[] LOWER_ROW = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_D,
            GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_N,
            GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_PERIOD,
            GLFW.GLFW_KEY_SEMICOLON, GLFW.GLFW_KEY_SLASH};
    /** Rangée du haut, une octave au-dessus. */
    private static final int[] UPPER_ROW = {GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_3,
            GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_Y,
            GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_0,
            GLFW.GLFW_KEY_P};

    /** Nombre de touches : la rangée du haut finit la dernière. */
    public static final int KEYS = SEMITONES + UPPER_ROW.length;
    public static final int WHITE_KEYS = (int) IntStream.range(0, KEYS).filter(key -> !isBlack(key)).count();

    /** @param keys place de chaque touche, dans l'ordre des demi-tons */
    public record Board(List<Box> keys) {

        /** @return la touche sous la souris ; les noires, dessinées par-dessus, passent avant les blanches */
        public OptionalInt keyAt(double x, double y) {
            OptionalInt black = find(x, y, true);
            return black.isPresent() ? black : find(x, y, false);
        }

        private OptionalInt find(double x, double y, boolean black) {
            return IntStream.range(0, keys.size())
                    .filter(key -> isBlack(key) == black && keys.get(key).contains(x, y)).findFirst();
        }
    }

    private Piano() {
    }

    public static boolean isBlack(int key) {
        return switch (key % SEMITONES) {
            case 1, 3, 6, 8, 10 -> true;
            default -> false;
        };
    }

    /** @return le piano dont les touches blanches ont cette taille, depuis ce coin */
    public static Board board(int left, int top, int whiteWidth, int whiteHeight) {
        int blackWidth = whiteWidth * 2 / 3;
        List<Box> boxes = new ArrayList<>();
        int whites = 0;
        for (int key = 0; key < KEYS; key++) {
            if (isBlack(key)) {
                boxes.add(new Box(left + whites * whiteWidth - blackWidth / 2, top, blackWidth,
                        whiteHeight * 3 / 5));
            } else {
                boxes.add(new Box(left + whites++ * whiteWidth, top, whiteWidth, whiteHeight));
            }
        }
        return new Board(List.copyOf(boxes));
    }

    /** @return la touche du piano que joue ce code de clavier */
    public static OptionalInt keyOfCode(int code) {
        for (int i = 0; i < LOWER_ROW.length; i++) {
            if (LOWER_ROW[i] == code) {
                return OptionalInt.of(i);
            }
        }
        for (int i = 0; i < UPPER_ROW.length; i++) {
            if (UPPER_ROW[i] == code) {
                return OptionalInt.of(SEMITONES + i);
            }
        }
        return OptionalInt.empty();
    }

    /** @return les codes de clavier de cette touche : un ou deux */
    public static List<Integer> codes(int key) {
        List<Integer> codes = new ArrayList<>(2);
        if (key < LOWER_ROW.length) {
            codes.add(LOWER_ROW[key]);
        }
        if (key >= SEMITONES) {
            codes.add(UPPER_ROW[key - SEMITONES]);
        }
        return codes;
    }

    /** @return la note d'une touche, en demi-tons du do du milieu ; vide si elle sort de ±5 V */
    public static OptionalInt semitone(int key, int octave) {
        int semitone = SEMITONES * octave + key;
        return Math.abs(semitone) <= RackSignals.Key.MAX_SEMITONE ? OptionalInt.of(semitone) : OptionalInt.empty();
    }
}
