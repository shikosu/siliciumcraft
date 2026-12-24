package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError.Code;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Token.Kind;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Découpe la source en lexèmes et retire les commentaires {@code #}, {@code //} et &#47;* *&#47;. Une fin de
 * ligne ou un {@code ;} termine une instruction. Une erreur est notée, et la lecture continue.
 */
final class Lexer {

    private final String source;
    private final List<AsmError> errors;
    private final List<Token> tokens = new ArrayList<>();
    private int position;
    private int line = 1;
    private int lineStart;

    Lexer(String source, List<AsmError> errors) {
        this.source = source;
        this.errors = errors;
    }

    List<Token> tokens() {
        while (position < source.length()) {
            next();
        }
        add(Kind.END_OF_STATEMENT, "", 0, column(position));
        return tokens;
    }

    private void next() {
        int start = position;
        int column = column(start);
        char c = source.charAt(position);
        if (c == '\n') {
            add(Kind.END_OF_STATEMENT, "", 0, column);
            position++;
            newLine();
        } else if (c == ' ' || c == '\t' || c == '\r' || c == '\f') {
            position++;
        } else if (c == '#' || c == '/' && peek(1) == '/') {
            while (position < source.length() && source.charAt(position) != '\n') {
                position++;
            }
        } else if (c == '/' && peek(1) == '*') {
            blockComment(column);
        } else if (c == ';') {
            add(Kind.END_OF_STATEMENT, ";", 0, column);
            position++;
        } else if (isNameStart(c)) {
            while (position < source.length() && isNamePart(source.charAt(position))) {
                position++;
            }
            add(Kind.NAME, source.substring(start, position), 0, column);
        } else if (c >= '0' && c <= '9') {
            number(column);
        } else if (c == '"') {
            string(column);
        } else if (c == '\'') {
            character(column);
        } else if ((c == '<' || c == '>') && peek(1) == c) {
            add(Kind.SYMBOL, source.substring(start, start + 2), 0, column);
            position += 2;
        } else {
            // Signe isolé ; l'analyseur refuse ceux qu'il n'attend pas.
            int length = Character.charCount(source.codePointAt(start));
            add(Kind.SYMBOL, source.substring(start, start + length), 0, column);
            position += length;
        }
    }

    private void blockComment(int column) {
        int end = source.indexOf("*/", position + 2);
        if (end < 0) {
            error(line, column, Code.UNTERMINATED_COMMENT, "");
            end = source.length() - 2;
        }
        while (position < end + 2) {
            if (source.charAt(position++) == '\n') {
                newLine();
            }
        }
    }

    private void number(int column) {
        int start = position;
        while (position < source.length() && isNamePart(source.charAt(position))) {
            position++;
        }
        String text = source.substring(start, position);
        String lower = text.toLowerCase(Locale.ROOT);
        try {
            if (lower.startsWith("0x")) {
                add(Kind.NUMBER, text, digits(lower.substring(2), 16), column);
            } else if (lower.startsWith("0b") && lower.length() > 2) {
                add(Kind.NUMBER, text, digits(lower.substring(2), 2), column);
            } else if (text.matches("[0-9]+[fb]")) {
                add(Kind.LOCAL_REFERENCE, text, digits(text.substring(0, text.length() - 1), 10), column);
            } else if (text.length() > 1 && text.charAt(0) == '0') {
                add(Kind.NUMBER, text, digits(text.substring(1), 8), column);
            } else {
                add(Kind.NUMBER, text, digits(text, 10), column);
            }
        } catch (NumberFormatException e) {
            error(line, column, Code.INVALID_NUMBER, text);
            add(Kind.NUMBER, text, 0, column);
        }
    }

    private static long digits(String digits, int radix) {
        if (digits.startsWith("-") || digits.startsWith("+")) {
            throw new NumberFormatException(digits);
        }
        return Long.parseLong(digits, radix);
    }

    private void string(int column) {
        StringBuilder bytes = new StringBuilder();
        position++;
        while (position < source.length() && source.charAt(position) != '\n') {
            char c = source.charAt(position);
            if (c == '"') {
                position++;
                add(Kind.STRING, bytes.toString(), 0, column);
                return;
            }
            if (c == '\\') {
                int value = escape();
                if (value >= 0) {
                    bytes.append((char) value);
                }
            } else {
                int codePoint = source.codePointAt(position);
                for (byte b : Character.toString(codePoint).getBytes(StandardCharsets.UTF_8)) {
                    bytes.append((char) (b & 0xFF));
                }
                position += Character.charCount(codePoint);
            }
        }
        error(line, column, Code.UNTERMINATED_STRING, "");
    }

    private void character(int column) {
        position++;
        long value = -1;
        if (position < source.length() && source.charAt(position) == '\\') {
            value = escape();
        } else if (position < source.length() && source.charAt(position) >= ' ' && source.charAt(position) < 0x7F) {
            value = source.charAt(position++);
        }
        if (value >= 0 && position < source.length() && source.charAt(position) == '\'') {
            position++;
        } else {
            error(line, column, Code.UNTERMINATED_STRING, "'");
            while (position < source.length() && source.charAt(position) != '\n') {
                position++;
            }
        }
        add(Kind.NUMBER, "'", Math.max(value, 0), column);
    }

    /** Lit un échappement à partir de la barre oblique inverse. @return l'octet, ou -1 après une erreur */
    private int escape() {
        int column = column(position);
        position++;
        if (position >= source.length() || source.charAt(position) == '\n') {
            error(line, column, Code.INVALID_ESCAPE, "\\");
            return -1;
        }
        char c = source.charAt(position++);
        switch (c) {
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case 'n':
                return '\n';
            case 'r':
                return '\r';
            case 't':
                return '\t';
            case '\\', '"', '\'':
                return c;
            default:
                break;
        }
        boolean hexadecimal = c == 'x' || c == 'X';
        int radix = hexadecimal ? 16 : 8;
        if (!hexadecimal) {
            position--;
        }
        int value = 0;
        int count = 0;
        // Comme gas : tous les chiffres hexadécimaux qui suivent \x, trois chiffres octaux au plus.
        while (position < source.length() && (hexadecimal || count < 3)
                && Character.digit(source.charAt(position), radix) >= 0) {
            value = (value * radix + Character.digit(source.charAt(position++), radix)) & 0xFF;
            count++;
        }
        if (count == 0) {
            error(line, column, Code.INVALID_ESCAPE, "\\" + c);
            if (!hexadecimal) {
                position++;
            }
            return -1;
        }
        return value;
    }

    private static boolean isNameStart(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == '.' || c == '$';
    }

    private static boolean isNamePart(char c) {
        return isNameStart(c) || c >= '0' && c <= '9';
    }

    private char peek(int offset) {
        return position + offset < source.length() ? source.charAt(position + offset) : 0;
    }

    private int column(int at) {
        return at - lineStart + 1;
    }

    private void newLine() {
        line++;
        lineStart = position;
    }

    private void add(Kind kind, String text, long value, int column) {
        tokens.add(new Token(kind, text, value, line, column));
    }

    private void error(int atLine, int column, Code code, String detail) {
        errors.add(new AsmError(atLine, column, code, detail));
    }
}
