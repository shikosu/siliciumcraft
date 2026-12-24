package eu.teovidal.siliciumcraft.sim.cpu;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Écran d'un terminal série : 80 colonnes, 24 lignes, et un sous-ensemble du VT100.
 *
 * <p>Le serveur et le client tiennent chacun le leur et lui donnent les mêmes octets : ils affichent donc
 * la même chose. Pour qu'un client arrivé en cours de route reste d'accord, {@link #save} emporte aussi
 * l'analyseur de séquences : un envoi peut couper une séquence n'importe où.
 *
 * <p>Les octets sont lus comme de l'<b>UTF-8</b>, comme par xterm. Une case tient un caractère du plan de base,
 * même dessiné large. Une suite invalide, trop longue ou hors du plan de base donne U+FFFD ; U+0080 à U+009F
 * sont ignorés. Un envoi peut couper un caractère : le décodeur est sauvegardé avec le reste.
 *
 * <p>Contrôles : BEL, BS, TAB, LF, CR. <b>LF revient aussi en
 * début de ligne</b> : un programme n'écrit que {@code \n}. Séquences : {@code ESC[l;cH} (ou {@code f}),
 * {@code ESC[nA} à {@code D}, {@code ESC[J}, {@code ESC[K}, {@code ESC[m} avec 0, 1, 7, 22, 27, 30 à 37 et
 * 39. Le reste est lu et ignoré, sans rien mettre en mémoire.
 */
public final class TerminalBuffer {

    public static final int COLUMNS = 80;
    public static final int ROWS = 24;
    public static final int CELLS = COLUMNS * ROWS;

    /** Attribut d'une case : la couleur (0 à 7, ou {@link #DEFAULT_COLOR}), plus deux drapeaux. */
    public static final int COLOR_MASK = 0x0F;
    public static final int DEFAULT_COLOR = 8;
    public static final int BOLD = 0x10;
    public static final int INVERSE = 0x20;

    private static final int TAB_WIDTH = 8;
    private static final int MAX_PARAMS = 8;
    private static final int MAX_PARAM_VALUE = 9_999;
    /** Au-delà, la séquence est lue jusqu'au bout puis ignorée. */
    private static final int MAX_SEQUENCE_LENGTH = 32;

    private static final int FORMAT = 2;
    /** Taille de {@link #save} : version, cases, curseur et attribut, analyseur, décodeur UTF-8. */
    public static final int SAVED_BYTES = 1 + 3 * CELLS + 4 + 3 + 2 * MAX_PARAMS + 1 + 7;

    /** Affiché à la place de ce qui n'est pas lisible. */
    private static final char REPLACEMENT = '\uFFFD';
    /** Bornes d'un octet de suite UTF-8. */
    private static final int TRAIL_MIN = 0x80;
    private static final int TRAIL_MAX = 0xBF;

    private static final int BEL = 0x07;
    private static final int BS = 0x08;
    private static final int HT = 0x09;
    private static final int LF = 0x0A;
    private static final int CR = 0x0D;
    private static final int CAN = 0x18;
    private static final int SUB = 0x1A;
    private static final int ESC = 0x1B;

    /** Où en est la lecture d'une séquence d'échappement. */
    private enum State { GROUND, ESCAPE, ESCAPE_INTERMEDIATE, CSI }

    private final char[] chars = new char[CELLS];
    private final byte[] attributes = new byte[CELLS];
    private int row;
    private int column;
    /** Une écriture dans la dernière colonne n'avance pas : la suivante passera d'abord à la ligne. */
    private boolean wrapPending;
    private int attribute = DEFAULT_COLOR;

    private State state = State.GROUND;
    private final int[] params = new int[MAX_PARAMS];
    private int paramCount;
    private int length;
    private boolean ignored;

    /** Octets de suite encore attendus par le décodeur UTF-8 ; 0 entre deux caractères. */
    private int expected;
    private int codePoint;
    /** Bornes du prochain octet de suite : elles excluent les formes trop longues et les surrogates. */
    private int lower = TRAIL_MIN;
    private int upper = TRAIL_MAX;

    /** Nombre de BEL reçus depuis la création ; ni sauvegardé ni transmis. */
    private int bells;

    public TerminalBuffer() {
        clear(0, CELLS);
    }

    public void write(byte[] bytes) {
        for (byte value : bytes) {
            decode(value & 0xFF);
        }
    }

    /** Décodeur UTF-8 au fil de l'eau, celui de la norme « Encoding » du WHATWG. */
    private void decode(int value) {
        if (expected > 0) {
            if (value >= lower && value <= upper) {
                codePoint = codePoint << 6 | value & 0x3F;
                lower = TRAIL_MIN;
                upper = TRAIL_MAX;
                if (--expected == 0) {
                    read(codePoint <= Character.MAX_VALUE ? codePoint : REPLACEMENT);
                }
                return;
            }
            // Suite interrompue : un seul U+FFFD, puis cet octet est lu pour lui-même.
            resetDecoder();
            read(REPLACEMENT);
        }
        if (value < 0x80) {
            read(value);
        } else if (value >= 0xC2 && value <= 0xDF) {
            start(1, value & 0x1F);
        } else if (value >= 0xE0 && value <= 0xEF) {
            start(2, value & 0x0F);
            lower = value == 0xE0 ? 0xA0 : TRAIL_MIN;
            upper = value == 0xED ? 0x9F : TRAIL_MAX;
        } else if (value >= 0xF0 && value <= 0xF4) {
            start(3, value & 0x07);
            lower = value == 0xF0 ? 0x90 : TRAIL_MIN;
            upper = value == 0xF4 ? 0x8F : TRAIL_MAX;
        } else { // octet de suite isolé, C0, C1, F5 à FF
            read(REPLACEMENT);
        }
    }

    private void start(int trailing, int bits) {
        expected = trailing;
        codePoint = bits;
    }

    private void resetDecoder() {
        expected = 0;
        codePoint = 0;
        lower = TRAIL_MIN;
        upper = TRAIL_MAX;
    }

    /** Un caractère décodé. */
    private void read(int value) {
        switch (state) {
            case GROUND -> {
                if (value < 0x20) {
                    control(value);
                } else if (value < 0x7F || value >= 0xA0) { // ni DEL ni les contrôles 0x80 à 0x9F
                    print(value);
                }
            }
            case ESCAPE -> {
                if (value < 0x20) {
                    controlInSequence(value);
                } else if (value == '[') {
                    state = State.CSI;
                    Arrays.fill(params, 0);
                    paramCount = 0;
                    length = 0;
                    ignored = false;
                } else {
                    state = value < 0x30 ? State.ESCAPE_INTERMEDIATE : State.GROUND;
                }
            }
            case ESCAPE_INTERMEDIATE -> {
                if (value < 0x20) {
                    controlInSequence(value);
                } else if (value >= 0x30) {
                    state = State.GROUND;
                }
            }
            case CSI -> sequence(value);
        }
    }

    /** Comme un VT100 : un contrôle reçu au milieu d'une séquence agit tout de suite. */
    private void controlInSequence(int value) {
        if (value == ESC) {
            state = State.ESCAPE;
        } else if (value == CAN || value == SUB) {
            state = State.GROUND;
        } else {
            control(value);
        }
    }

    private void sequence(int value) {
        if (value < 0x20) {
            controlInSequence(value);
            return;
        }
        if (value > 0x7E) {
            if (value != 0x7F) { // octet étranger : la séquence est abandonnée
                state = State.GROUND;
            }
            return;
        }
        if (value >= 0x40) {
            state = State.GROUND;
            if (!ignored) {
                execute(value);
            }
            return;
        }
        if (length < MAX_SEQUENCE_LENGTH) {
            length++;
        } else {
            ignored = true;
        }
        if (value >= '0' && value <= '9') {
            paramCount = Math.max(paramCount, 1);
            params[paramCount - 1] = Math.min(MAX_PARAM_VALUE, params[paramCount - 1] * 10 + value - '0');
        } else if (value == ';') {
            paramCount = Math.max(paramCount, 1);
            if (paramCount < MAX_PARAMS) {
                paramCount++;
            } else {
                ignored = true;
            }
        } else {
            ignored = true; // séquences privées (ESC[?25h…) et intermédiaires
        }
    }

    private void execute(int command) {
        int first = params[0];
        int count = Math.max(1, first);
        switch (command) {
            case 'A' -> moveTo(row - count, column);
            case 'B' -> moveTo(row + count, column);
            case 'C' -> moveTo(row, column + count);
            case 'D' -> moveTo(row, column - count);
            case 'H', 'f' -> moveTo(count - 1, Math.max(1, params[1]) - 1);
            case 'J' -> erase(first, 0, CELLS);
            case 'K' -> erase(first, row * COLUMNS, COLUMNS);
            case 'm' -> {
                for (int i = 0; i < Math.max(1, paramCount); i++) {
                    select(params[i]);
                }
            }
            default -> {
                // Commande inconnue : ignorée.
            }
        }
    }

    private void moveTo(int newRow, int newColumn) {
        row = Math.clamp(newRow, 0, ROWS - 1);
        column = Math.clamp(newColumn, 0, COLUMNS - 1);
        wrapPending = false;
    }

    /** Efface du curseur à la fin (0), du début au curseur (1) ou tout (2) d'une zone de l'écran. */
    private void erase(int mode, int start, int size) {
        int cursor = row * COLUMNS + column;
        switch (mode) {
            case 0 -> clear(cursor, start + size);
            case 1 -> clear(start, cursor + 1);
            case 2 -> clear(start, start + size);
            default -> {
                // Mode inconnu : ignoré.
            }
        }
        wrapPending = false;
    }

    private void clear(int from, int to) {
        Arrays.fill(chars, from, to, ' ');
        Arrays.fill(attributes, from, to, (byte) DEFAULT_COLOR);
    }

    private void select(int code) {
        if (code == 0) {
            attribute = DEFAULT_COLOR;
        } else if (code == 1) {
            attribute |= BOLD;
        } else if (code == 7) {
            attribute |= INVERSE;
        } else if (code == 22) {
            attribute &= ~BOLD;
        } else if (code == 27) {
            attribute &= ~INVERSE;
        } else if (code >= 30 && code <= 37) {
            attribute = attribute & ~COLOR_MASK | code - 30;
        } else if (code == 39) {
            attribute = attribute & ~COLOR_MASK | DEFAULT_COLOR;
        }
    }

    private void control(int value) {
        switch (value) {
            case BEL -> bells++;
            case BS -> moveTo(row, column - 1);
            case HT -> moveTo(row, (column / TAB_WIDTH + 1) * TAB_WIDTH);
            case LF -> newLine();
            case CR -> moveTo(row, 0);
            case ESC -> state = State.ESCAPE;
            default -> {
                // Autre contrôle : ignoré.
            }
        }
    }

    private void newLine() {
        column = 0;
        wrapPending = false;
        if (row < ROWS - 1) {
            row++;
            return;
        }
        System.arraycopy(chars, COLUMNS, chars, 0, CELLS - COLUMNS);
        System.arraycopy(attributes, COLUMNS, attributes, 0, CELLS - COLUMNS);
        clear(CELLS - COLUMNS, CELLS);
    }

    private void print(int value) {
        if (wrapPending) {
            newLine();
        }
        chars[row * COLUMNS + column] = (char) value;
        attributes[row * COLUMNS + column] = (byte) attribute;
        if (column < COLUMNS - 1) {
            column++;
        } else {
            wrapPending = true;
        }
    }

    public char charAt(int atRow, int atColumn) {
        return chars[atRow * COLUMNS + atColumn];
    }

    public int attributeAt(int atRow, int atColumn) {
        return attributes[atRow * COLUMNS + atColumn];
    }

    public int cursorRow() {
        return row;
    }

    public int cursorColumn() {
        return column;
    }

    public int bells() {
        return bells;
    }

    /** @return le texte d'une ligne, sans les espaces de fin */
    public String line(int atRow) {
        StringBuilder text = new StringBuilder(COLUMNS);
        for (int i = 0; i < COLUMNS; i++) {
            text.append(charAt(atRow, i));
        }
        return text.toString().stripTrailing();
    }

    /** @return tout l'état, sur {@link #SAVED_BYTES} octets */
    public byte[] save() {
        ByteBuffer data = ByteBuffer.allocate(SAVED_BYTES);
        data.put((byte) FORMAT);
        for (char value : chars) {
            data.putChar(value);
        }
        data.put(attributes);
        data.put((byte) row).put((byte) column).put((byte) (wrapPending ? 1 : 0)).put((byte) attribute);
        data.put((byte) state.ordinal()).put((byte) paramCount).put((byte) length);
        for (int param : params) {
            data.putShort((short) param);
        }
        data.put((byte) (ignored ? 1 : 0));
        data.put((byte) expected).putInt(codePoint).put((byte) lower).put((byte) upper);
        return data.array();
    }

    /** @return l'écran sauvegardé ; un écran vierge si les données sont absentes ou abîmées */
    public static TerminalBuffer load(byte[] saved) {
        TerminalBuffer buffer = new TerminalBuffer();
        if (saved.length != SAVED_BYTES || saved[0] != FORMAT) {
            return buffer;
        }
        ByteBuffer data = ByteBuffer.wrap(saved, 1, SAVED_BYTES - 1);
        for (int i = 0; i < CELLS; i++) {
            buffer.chars[i] = data.getChar();
        }
        data.get(buffer.attributes);
        buffer.row = Math.clamp(data.get(), 0, ROWS - 1);
        buffer.column = Math.clamp(data.get(), 0, COLUMNS - 1);
        buffer.wrapPending = data.get() != 0;
        buffer.attribute = data.get() & (COLOR_MASK | BOLD | INVERSE);
        buffer.state = State.values()[Math.clamp(data.get(), 0, State.values().length - 1)];
        buffer.paramCount = Math.clamp(data.get(), 0, MAX_PARAMS);
        buffer.length = Math.clamp(data.get(), 0, MAX_SEQUENCE_LENGTH);
        for (int i = 0; i < MAX_PARAMS; i++) {
            buffer.params[i] = Math.clamp(data.getShort(), 0, MAX_PARAM_VALUE);
        }
        buffer.ignored = data.get() != 0;
        buffer.expected = Math.clamp(data.get(), 0, 3);
        buffer.codePoint = data.getInt() & 0x1F_FFFF;
        buffer.lower = Math.clamp(data.get() & 0xFF, TRAIL_MIN, TRAIL_MAX);
        buffer.upper = Math.clamp(data.get() & 0xFF, TRAIL_MIN, TRAIL_MAX);
        return buffer;
    }
}
