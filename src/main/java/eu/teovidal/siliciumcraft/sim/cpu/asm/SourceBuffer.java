package eu.teovidal.siliciumcraft.sim.cpu.asm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Texte en cours d'édition dans l'éditeur du jeu : curseur, sélection, annulation. Sans rien de graphique.
 *
 * <p>Lignes et colonnes sont comptées à partir de 0, en caractères (les {@link AsmError} comptent à partir
 * de 1). Le texte est une seule chaîne d'au plus {@link Assembler#MAX_SOURCE_BYTES} octets en UTF-8 : à
 * cette taille, la relire en entier à chaque opération ne coûte rien. Les tabulations deviennent des espaces
 * à l'entrée ; les caractères de contrôle et ceux hors du plan de base (emojis) sont écartés.
 */
public final class SourceBuffer {

    public static final int TAB_WIDTH = 4;
    /** Nombre d'états annulables. */
    private static final int MAX_HISTORY = 200;
    /** Caractères conservés par l'historique, toutes modifications confondues. */
    private static final int MAX_HISTORY_CHARS = 4 * Assembler.MAX_SOURCE_BYTES;

    /** Déplacements du curseur ; {@code WORD_*} s'arrête au début d'un mot et à la fin d'un autre. */
    public enum Move { LEFT, RIGHT, UP, DOWN, WORD_LEFT, WORD_RIGHT, LINE_START, LINE_END, TEXT_START, TEXT_END }

    /** Une modification : à {@code at}, {@code removed} a été remplacé par {@code inserted}. */
    private record Edit(int at, String removed, String inserted, int cursorBefore, int anchorBefore,
            int cursorAfter, int anchorAfter, boolean typing) {

        int size() {
            return removed.length() + inserted.length();
        }
    }

    private final StringBuilder text = new StringBuilder();
    private final Deque<Edit> undo = new ArrayDeque<>();
    private final Deque<Edit> redo = new ArrayDeque<>();
    private int historyChars;
    private int bytes;
    private int cursor;
    /** Autre bout de la sélection ; égal au curseur s'il n'y en a pas. */
    private int anchor;
    /** Colonne visée par les déplacements verticaux successifs, ou -1. */
    private int preferredColumn = -1;
    /** Vrai tant que les caractères tapés prolongent la dernière modification. */
    private boolean typing;

    public String text() {
        return text.toString();
    }

    public int utf8Length() {
        return bytes;
    }

    /**
     * Remplace tout le texte et oublie l'historique.
     *
     * @return faux, sans rien changer, si le texte dépasse la taille maximale
     */
    public boolean setText(String value) {
        String clean = sanitize(value, 0);
        if (utf8(clean) > Assembler.MAX_SOURCE_BYTES) {
            return false;
        }
        text.setLength(0);
        text.append(clean);
        bytes = utf8(clean);
        cursor = 0;
        anchor = 0;
        preferredColumn = -1;
        typing = false;
        undo.clear();
        redo.clear();
        historyChars = 0;
        return true;
    }

    // ---- Lignes ----

    public int lineCount() {
        int count = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }

    /** @return les lignes, sans leur fin de ligne ; au moins une, éventuellement vide */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines.add(text.substring(start, i));
                start = i + 1;
            }
        }
        lines.add(text.substring(start));
        return lines;
    }

    public int cursorLine() {
        return lineOf(cursor);
    }

    public int cursorColumn() {
        return cursor - lineStart(cursor);
    }

    public boolean hasSelection() {
        return anchor != cursor;
    }

    /** Début de la sélection dans {@link #text()} ; égal à {@link #selectionEnd()} s'il n'y en a pas. */
    public int selectionStart() {
        return Math.min(anchor, cursor);
    }

    public int selectionEnd() {
        return Math.max(anchor, cursor);
    }

    private int lineOf(int offset) {
        int line = 0;
        for (int i = 0; i < offset; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private int lineStart(int offset) {
        return offset == 0 ? 0 : text.lastIndexOf("\n", offset - 1) + 1;
    }

    private int lineEnd(int offset) {
        int end = text.indexOf("\n", offset);
        return end < 0 ? text.length() : end;
    }

    private int offsetOf(int line, int column) {
        int start = 0;
        for (int i = 0; i < line; i++) {
            int end = lineEnd(start);
            if (end == text.length()) {
                break;
            }
            start = end + 1;
        }
        return start + Math.clamp(column, 0, lineEnd(start) - start);
    }

    // ---- Curseur ----

    /** Place le curseur (clic ou glissé) ; les valeurs hors du texte sont ramenées dedans. */
    public void setCursor(int line, int column, boolean select) {
        moveTo(offsetOf(Math.max(line, 0), column), select);
        preferredColumn = -1;
    }

    /** @param select vrai pour étendre la sélection (touche Majuscule) */
    public void move(Move move, boolean select) {
        if (move == Move.UP || move == Move.DOWN) {
            moveLines(move == Move.UP ? -1 : 1, select);
            return;
        }
        preferredColumn = -1;
        // Sans Majuscule, gauche et droite réduisent d'abord la sélection à son bord.
        if (!select && hasSelection() && (move == Move.LEFT || move == Move.RIGHT)) {
            moveTo(move == Move.LEFT ? selectionStart() : selectionEnd(), false);
            return;
        }
        moveTo(switch (move) {
            case LEFT -> Math.max(cursor - 1, 0);
            case RIGHT -> Math.min(cursor + 1, text.length());
            case WORD_LEFT -> wordLeft(cursor);
            case WORD_RIGHT -> wordRight(cursor);
            case LINE_START -> lineStart(cursor);
            case LINE_END -> lineEnd(cursor);
            case TEXT_START -> 0;
            case TEXT_END -> text.length();
            case UP, DOWN -> throw new IllegalStateException();
        }, select);
    }

    /** Déplacement vertical de {@code delta} lignes (flèches, pages), en gardant la colonne visée. */
    public void moveLines(int delta, boolean select) {
        if (preferredColumn < 0) {
            preferredColumn = cursorColumn();
        }
        int line = cursorLine() + delta;
        if (line < 0) {
            moveTo(0, select);
        } else if (line >= lineCount()) {
            moveTo(text.length(), select);
        } else {
            moveTo(offsetOf(line, preferredColumn), select);
        }
    }

    public void selectAll() {
        anchor = 0;
        cursor = text.length();
        preferredColumn = -1;
        typing = false;
    }

    private void moveTo(int offset, boolean select) {
        cursor = offset;
        if (!select) {
            anchor = offset;
        }
        typing = false;
    }

    /** 0 pour un blanc, 1 pour un mot, 2 pour la ponctuation, 3 pour une fin de ligne. */
    private static int kind(char c) {
        if (c == '\n') {
            return 3;
        }
        if (c == ' ') {
            return 0;
        }
        return Character.isLetterOrDigit(c) || c == '_' || c == '.' ? 1 : 2;
    }

    private int wordLeft(int from) {
        int i = from;
        while (i > 0 && text.charAt(i - 1) == ' ') {
            i--;
        }
        if (i == 0) {
            return 0;
        }
        int kind = kind(text.charAt(i - 1));
        if (kind == 3) {
            return i - 1;
        }
        while (i > 0 && kind(text.charAt(i - 1)) == kind) {
            i--;
        }
        return i;
    }

    private int wordRight(int from) {
        int i = from;
        while (i < text.length() && text.charAt(i) == ' ') {
            i++;
        }
        if (i == text.length()) {
            return i;
        }
        int kind = kind(text.charAt(i));
        if (kind == 3) {
            return i + 1;
        }
        while (i < text.length() && kind(text.charAt(i)) == kind) {
            i++;
        }
        return i;
    }

    // ---- Modifications ----

    /**
     * Insère à la place de la sélection : frappe ou collage.
     *
     * @return faux, sans rien changer, si le texte deviendrait trop grand
     */
    public boolean insert(String value) {
        String clean = sanitize(value, selectionStart() - lineStart(selectionStart()));
        if (clean.isEmpty()) {
            return true;
        }
        boolean typed = clean.length() == 1 && !clean.equals("\n") && !hasSelection();
        int at = selectionStart();
        return replace(at, selectionEnd(), clean, at + clean.length(), at + clean.length(), typed);
    }

    /** Touche Retour arrière. */
    public void backspace() {
        delete(Math.max(cursor - 1, 0), cursor);
    }

    /** Touche Suppr. */
    public void deleteForward() {
        delete(cursor, Math.min(cursor + 1, text.length()));
    }

    public void deleteWordLeft() {
        delete(wordLeft(cursor), cursor);
    }

    public void deleteWordRight() {
        delete(cursor, wordRight(cursor));
    }

    /** Supprime la sélection s'il y en a une, sinon l'intervalle donné. */
    private void delete(int from, int to) {
        int start = hasSelection() ? selectionStart() : from;
        int end = hasSelection() ? selectionEnd() : to;
        if (start < end) {
            replace(start, end, "", start, start, false);
        }
    }

    /** @return le texte sélectionné, vide s'il n'y en a pas */
    public String copy() {
        return text.substring(selectionStart(), selectionEnd());
    }

    /** @return le texte retiré, vide s'il n'y avait pas de sélection */
    public String cut() {
        String selected = copy();
        delete(cursor, cursor);
        return selected;
    }

    /**
     * Tabulation : sur une sélection de plusieurs lignes, les décale ; sinon insère des espaces jusqu'au
     * prochain arrêt.
     *
     * @return faux si le texte deviendrait trop grand
     */
    public boolean tab() {
        if (copy().indexOf('\n') < 0) {
            return insert("\t");
        }
        return indent(true);
    }

    /** Majuscule + Tabulation : retire jusqu'à un niveau d'indentation des lignes touchées. */
    public void unindent() {
        indent(false);
    }

    private boolean indent(boolean add) {
        int start = lineStart(selectionStart());
        // Une sélection finissant en début de ligne ne touche pas cette ligne.
        int last = selectionEnd();
        if (hasSelection() && lineStart(last) == last) {
            last--;
        }
        int end = lineEnd(last);
        String[] lines = text.substring(start, end).split("\n", -1);
        int firstChange = 0;
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int change;
            if (add) {
                change = line.isEmpty() ? 0 : TAB_WIDTH;
                result.append(" ".repeat(change)).append(line);
            } else {
                int spaces = 0;
                while (spaces < Math.min(TAB_WIDTH, line.length()) && line.charAt(spaces) == ' ') {
                    spaces++;
                }
                change = -spaces;
                result.append(line, spaces, line.length());
            }
            if (i == 0) {
                firstChange = change;
            }
            if (i < lines.length - 1) {
                result.append('\n');
            }
        }
        if (result.length() == end - start) {
            return true;
        }
        int newAnchor = anchor;
        int newCursor = cursor;
        if (hasSelection()) {
            // La sélection couvre les lignes entières décalées.
            int newEnd = start + result.length();
            newAnchor = anchor < cursor ? start : newEnd;
            newCursor = anchor < cursor ? newEnd : start;
        } else {
            newCursor = Math.max(cursor + firstChange, start);
            newAnchor = newCursor;
        }
        return replace(start, end, result.toString(), newCursor, newAnchor, false);
    }

    private boolean replace(int from, int to, String inserted, int newCursor, int newAnchor, boolean typed) {
        String removed = text.substring(from, to);
        int size = bytes - utf8(removed) + utf8(inserted);
        if (size > Assembler.MAX_SOURCE_BYTES) {
            return false;
        }
        Edit edit = new Edit(from, removed, inserted, cursor, anchor, newCursor, newAnchor, typed);
        Edit previous = undo.peekLast();
        // Des caractères tapés à la suite s'annulent d'un coup, mot par mot.
        if (typed && typing && previous != null && previous.typing()
                && previous.at() + previous.inserted().length() == from
                && !(inserted.equals(" ") && !previous.inserted().endsWith(" "))) {
            undo.removeLast();
            historyChars -= previous.size();
            edit = new Edit(previous.at(), previous.removed(), previous.inserted() + inserted,
                    previous.cursorBefore(), previous.anchorBefore(), newCursor, newAnchor, true);
        }
        undo.addLast(edit);
        historyChars += edit.size();
        redo.forEach(e -> historyChars -= e.size());
        redo.clear();
        while (undo.size() > MAX_HISTORY || historyChars > MAX_HISTORY_CHARS && undo.size() > 1) {
            historyChars -= undo.removeFirst().size();
        }
        text.replace(from, to, inserted);
        bytes = size;
        cursor = newCursor;
        anchor = newAnchor;
        preferredColumn = -1;
        typing = typed;
        return true;
    }

    /** @return faux s'il n'y a rien à annuler */
    public boolean undo() {
        Edit edit = undo.pollLast();
        if (edit == null) {
            return false;
        }
        redo.addLast(edit);
        apply(edit.at(), edit.inserted(), edit.removed(), edit.cursorBefore(), edit.anchorBefore());
        return true;
    }

    /** @return faux s'il n'y a rien à rétablir */
    public boolean redo() {
        Edit edit = redo.pollLast();
        if (edit == null) {
            return false;
        }
        undo.addLast(edit);
        apply(edit.at(), edit.removed(), edit.inserted(), edit.cursorAfter(), edit.anchorAfter());
        return true;
    }

    private void apply(int at, String from, String to, int newCursor, int newAnchor) {
        text.replace(at, at + from.length(), to);
        bytes += utf8(to) - utf8(from);
        cursor = newCursor;
        anchor = newAnchor;
        preferredColumn = -1;
        typing = false;
    }

    /** Fins de ligne en {@code \n}, tabulations en espaces, caractères non affichables écartés. */
    private static String sanitize(String value, int column) {
        StringBuilder clean = new StringBuilder();
        int current = column;
        // Au-delà de la taille maximale, le résultat sera refusé : inutile de lire la suite.
        for (int i = 0; i < value.length() && clean.length() <= Assembler.MAX_SOURCE_BYTES; i++) {
            char c = value.charAt(i);
            if (c == '\n' || c == '\r' && (i + 1 == value.length() || value.charAt(i + 1) != '\n')) {
                clean.append('\n');
                current = 0;
            } else if (c == '\t') {
                int spaces = TAB_WIDTH - current % TAB_WIDTH;
                clean.append(" ".repeat(spaces));
                current += spaces;
            } else if (!Character.isISOControl(c) && !Character.isSurrogate(c)) {
                clean.append(c);
                current++;
            }
        }
        return clean.toString();
    }

    private static int utf8(String value) {
        int length = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            length += c < 0x80 ? 1 : c < 0x800 ? 2 : 3;
        }
        return length;
    }
}
