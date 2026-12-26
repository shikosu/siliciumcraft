package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError.Code;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Statement.Relocation;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Token.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Analyse les lexèmes en liste d'instructions. Une instruction fautive est abandonnée, pas la source. */
final class Parser {

    /** Profondeur maximale d'une expression, puis de ses symboles imbriqués à l'évaluation. */
    static final int MAX_DEPTH = 256;

    /** Lettres d'un ensemble de {@code fence}, du bit 3 au bit 0. */
    static final String FENCE_LETTERS = "iorw";

    private static final int ZERO = 0;
    private static final int RA = 1;
    private static final int T1 = 6;

    private final List<Token> tokens;
    private final List<AsmError> errors;
    private final List<Statement> statements = new ArrayList<>();
    private int position;
    private int nesting;
    private int line;
    private int column;

    Parser(List<Token> tokens, List<AsmError> errors) {
        this.tokens = tokens;
        this.errors = errors;
    }

    List<Statement> statements() {
        while (position < tokens.size()) {
            nesting = 0;
            try {
                statement();
            } catch (AsmException e) {
                errors.add(e.error());
            }
            while (position < tokens.size() && tokens.get(position++).kind() != Kind.END_OF_STATEMENT) {
                // Après une erreur, le reste de l'instruction est ignoré.
            }
        }
        return statements;
    }

    private void statement() {
        while (tokens.get(position).kind() != Kind.END_OF_STATEMENT && peek(1).is(":")) {
            label(tokens.get(position));
            position += 2;
        }
        Token first = tokens.get(position);
        if (first.kind() == Kind.END_OF_STATEMENT) {
            return;
        }
        if (first.kind() != Kind.NAME) {
            throw error(first, first.kind() == Kind.SYMBOL ? Code.UNEXPECTED_CHARACTER : Code.UNKNOWN_INSTRUCTION,
                    first.text());
        }
        position++;
        line = first.line();
        column = first.column();
        String name = first.text().toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) {
            directive(first, name);
        } else {
            instruction(first, name);
        }
        Token rest = tokens.get(position);
        if (rest.kind() != Kind.END_OF_STATEMENT) {
            throw error(rest, Code.EXPECTED_END, rest.text());
        }
    }

    private void label(Token token) {
        boolean numeric = token.kind() == Kind.NUMBER && token.text().matches("[0-9]+");
        if (!numeric && (token.kind() != Kind.NAME || token.text().equals("."))) {
            throw error(token, Code.EXPECTED_SYMBOL, token.text());
        }
        // Une étiquette numérique est notée par sa valeur : « 01: » et « 1: » sont la même.
        String name = numeric ? Long.toString(token.value()) : token.text();
        statements.add(new Statement.Label(name, token.line(), token.column()));
    }

    // ---- Instructions ----

    private void instruction(Token token, String name) {
        Rv32Op op = Rv32Op.of(name);
        // jal et jalr ont aussi une forme courte : ils passent par les pseudo-instructions.
        if (op != null && op != Rv32Op.JAL && op != Rv32Op.JALR) {
            real(op);
        } else if (!pseudo(name)) {
            throw error(token, Code.UNKNOWN_INSTRUCTION, token.text());
        }
    }

    private void real(Rv32Op op) {
        switch (op.format) {
            case U -> {
                int rd = register();
                comma();
                Operand imm = operand(op == Rv32Op.LUI ? Relocation.HI : Relocation.PCREL_HI);
                add(op, rd, ZERO, ZERO, imm.relocation, imm.expr);
            }
            case I, SHIFT -> {
                int rd = register();
                comma();
                int rs1 = register();
                comma();
                Operand imm = op.format == Rv32Op.Format.SHIFT ? constant()
                        : operand(Relocation.LO, Relocation.PCREL_LO);
                add(op, rd, rs1, ZERO, imm.relocation, imm.expr);
            }
            case R -> {
                int rd = register();
                comma();
                int rs1 = register();
                comma();
                add(op, rd, rs1, register(), Relocation.NONE, null);
            }
            case B -> {
                int rs1 = register();
                comma();
                int rs2 = register();
                comma();
                add(op, ZERO, rs1, rs2, Relocation.TARGET, expression());
            }
            case LOAD -> {
                int rd = register();
                comma();
                if (startsWithSymbol()) {
                    Expr symbol = expression();
                    pair(Rv32Op.AUIPC, rd, symbol);
                    add(op, rd, rd, ZERO, Relocation.PAIR_LO, symbol);
                } else {
                    Address a = address(Relocation.LO, Relocation.PCREL_LO);
                    add(op, rd, a.base, ZERO, a.offset.relocation, a.offset.expr);
                }
            }
            case S -> {
                int rs2 = register();
                comma();
                if (startsWithSymbol()) {
                    Expr symbol = expression();
                    comma(); // sw rs, symbole, rt : rt reçoit l'adresse
                    int temporary = register();
                    pair(Rv32Op.AUIPC, temporary, symbol);
                    add(op, ZERO, temporary, rs2, Relocation.PAIR_LO, symbol);
                } else {
                    Address a = address(Relocation.LO, Relocation.PCREL_LO);
                    add(op, ZERO, a.base, rs2, a.offset.relocation, a.offset.expr);
                }
            }
            case FENCE -> {
                int sets = Rv32Op.FULL_FENCE >>> 20;
                if (!atEnd()) {
                    int pred = fenceSet();
                    comma();
                    sets = pred << 4 | fenceSet();
                }
                add(op, ZERO, ZERO, sets, Relocation.NONE, null);
            }
            case SYSTEM -> add(op, ZERO, ZERO, ZERO, Relocation.NONE, null);
            case J -> throw new IllegalStateException("jal est traité avec les pseudo-instructions");
        }
    }

    private boolean pseudo(String name) {
        switch (name) {
            case "nop" -> add(Rv32Op.ADDI, ZERO, ZERO, ZERO, Relocation.NONE, null);
            case "li" -> {
                int rd = register();
                comma();
                Operand value = operand(Relocation.LO);
                statements.add(new Statement.LoadImmediate(rd, value.expr, value.relocation == Relocation.LO,
                        line, column));
            }
            case "la", "lla" -> {
                int rd = register();
                comma();
                Expr target = expression();
                pair(Rv32Op.AUIPC, rd, target);
                add(Rv32Op.ADDI, rd, rd, ZERO, Relocation.PAIR_LO, target);
            }
            case "mv" -> unary(Rv32Op.ADDI, 0);
            case "not" -> unary(Rv32Op.XORI, -1);
            case "seqz" -> unary(Rv32Op.SLTIU, 1);
            case "neg" -> fromZero(Rv32Op.SUB);
            case "snez" -> fromZero(Rv32Op.SLTU);
            case "sgtz" -> fromZero(Rv32Op.SLT);
            case "sltz" -> {
                int rd = register();
                comma();
                add(Rv32Op.SLT, rd, register(), ZERO, Relocation.NONE, null);
            }
            case "beqz" -> zeroBranch(Rv32Op.BEQ, false);
            case "bnez" -> zeroBranch(Rv32Op.BNE, false);
            case "bltz" -> zeroBranch(Rv32Op.BLT, false);
            case "bgez" -> zeroBranch(Rv32Op.BGE, false);
            case "blez" -> zeroBranch(Rv32Op.BGE, true);
            case "bgtz" -> zeroBranch(Rv32Op.BLT, true);
            case "bgt" -> swappedBranch(Rv32Op.BLT);
            case "ble" -> swappedBranch(Rv32Op.BGE);
            case "bgtu" -> swappedBranch(Rv32Op.BLTU);
            case "bleu" -> swappedBranch(Rv32Op.BGEU);
            case "j" -> add(Rv32Op.JAL, ZERO, ZERO, ZERO, Relocation.TARGET, expression());
            case "jal" -> {
                int rd = RA;
                if (peek(1).is(",")) {
                    rd = register();
                    comma();
                }
                add(Rv32Op.JAL, rd, ZERO, ZERO, Relocation.TARGET, expression());
            }
            case "jr" -> jumpRegister(ZERO);
            case "jalr" -> {
                if (!peek(1).is(",")) {
                    jumpRegister(RA);
                    return true;
                }
                int rd = register();
                comma();
                if (registerAt(0) >= 0) {
                    int rs1 = register();
                    Operand offset = new Operand(Relocation.NONE, null);
                    if (!atEnd()) {
                        comma();
                        offset = operand(Relocation.LO, Relocation.PCREL_LO);
                    }
                    add(Rv32Op.JALR, rd, rs1, ZERO, offset.relocation, offset.expr);
                } else {
                    Address a = address(Relocation.LO, Relocation.PCREL_LO);
                    add(Rv32Op.JALR, rd, a.base, ZERO, a.offset.relocation, a.offset.expr);
                }
            }
            case "ret" -> add(Rv32Op.JALR, ZERO, RA, ZERO, Relocation.NONE, null);
            case "call" -> farJump(RA, RA);
            case "tail" -> farJump(T1, ZERO);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void unary(Rv32Op op, int immediate) {
        int rd = register();
        comma();
        int rs1 = register();
        add(op, rd, rs1, ZERO, Relocation.CONSTANT, new Expr.Number(immediate, line, column));
    }

    private void fromZero(Rv32Op op) {
        int rd = register();
        comma();
        add(op, rd, ZERO, register(), Relocation.NONE, null);
    }

    private void zeroBranch(Rv32Op op, boolean zeroFirst) {
        int rs = register();
        comma();
        add(op, ZERO, zeroFirst ? ZERO : rs, zeroFirst ? rs : ZERO, Relocation.TARGET, expression());
    }

    private void swappedBranch(Rv32Op op) {
        int a = register();
        comma();
        int b = register();
        comma();
        add(op, ZERO, b, a, Relocation.TARGET, expression());
    }

    /** {@code jr rs}, {@code jr imm(rs)} et les mêmes formes de {@code jalr}. */
    private void jumpRegister(int rd) {
        if (registerAt(0) >= 0) {
            add(Rv32Op.JALR, rd, register(), ZERO, Relocation.NONE, null);
        } else {
            Address a = address(Relocation.LO, Relocation.PCREL_LO);
            add(Rv32Op.JALR, rd, a.base, ZERO, a.offset.relocation, a.offset.expr);
        }
    }

    private void farJump(int temporary, int rd) {
        Expr target = expression();
        pair(Rv32Op.AUIPC, temporary, target);
        add(Rv32Op.JALR, rd, temporary, ZERO, Relocation.PAIR_LO, target);
    }

    private void pair(Rv32Op auipc, int rd, Expr target) {
        add(auipc, rd, ZERO, ZERO, Relocation.PCREL_HI, target);
    }

    /** Pour FENCE, {@code rs2} transporte les bits pred et succ. */
    private void add(Rv32Op op, int rd, int rs1, int rs2, Relocation relocation, Expr expr) {
        statements.add(new Statement.Instruction(op, rd, rs1, rs2, relocation, expr, line, column));
    }

    // ---- Directives ----

    private void directive(Token token, String name) {
        switch (name) {
            case ".text" -> section(Statement.Section.Kind.TEXT);
            case ".rodata" -> section(Statement.Section.Kind.RODATA);
            case ".bss" -> section(Statement.Section.Kind.BSS);
            case ".data" -> dataSection(token);
            case ".section" -> namedSection();
            // Sans effet ici : pas d'édition de liens ni de table des symboles.
            case ".globl", ".global", ".local", ".weak", ".type", ".size", ".file", ".ident", ".attribute" ->
                    skipStatement();
            case ".option" -> option();
            case ".align", ".p2align" -> align(true);
            case ".balign" -> align(false);
            case ".byte" -> data(1);
            case ".half", ".short", ".2byte" -> data(2);
            case ".word", ".long", ".4byte" -> data(4);
            case ".ascii" -> strings(false);
            case ".asciz", ".string" -> strings(true);
            case ".space", ".zero", ".skip" -> {
                Expr count = expression();
                statements.add(new Statement.Space(count, optional(), line, column));
            }
            case ".org" -> {
                Expr offset = expression();
                statements.add(new Statement.Org(offset, optional(), line, column));
            }
            case ".equ", ".set" -> {
                Token symbol = tokens.get(position);
                if (symbol.kind() != Kind.NAME || symbol.text().equals(".") || registerAt(0) >= 0) {
                    throw error(symbol, Code.EXPECTED_SYMBOL, symbol.text());
                }
                position++;
                comma();
                statements.add(new Statement.Equ(symbol.text(), expression(), symbol.line(), symbol.column()));
            }
            default -> throw error(token, Code.UNKNOWN_DIRECTIVE, token.text());
        }
    }

    private void section(Statement.Section.Kind kind) {
        statements.add(new Statement.Section(kind, line, column));
    }

    private void dataSection(Token token) {
        // Le reste de la section est analysé à part, pour ne pas multiplier les erreurs qui en découlent.
        section(Statement.Section.Kind.DISCARDED);
        throw error(token, Code.DATA_SECTION, token.text());
    }

    private void namedSection() {
        Token name = tokens.get(position);
        if (name.kind() != Kind.NAME) {
            throw error(name, Code.UNKNOWN_SECTION, name.text());
        }
        if (isSection(name.text(), ".text")) {
            section(Statement.Section.Kind.TEXT);
        } else if (isSection(name.text(), ".rodata") || isSection(name.text(), ".srodata")) {
            section(Statement.Section.Kind.RODATA);
        } else if (isSection(name.text(), ".bss") || isSection(name.text(), ".sbss")) {
            section(Statement.Section.Kind.BSS);
        } else if (isSection(name.text(), ".data") || isSection(name.text(), ".sdata")) {
            dataSection(name);
        } else {
            throw error(name, Code.UNKNOWN_SECTION, name.text());
        }
        skipStatement(); // drapeaux et type de section
    }

    private static boolean isSection(String name, String base) {
        return name.equals(base) || name.startsWith(base + ".");
    }

    private void option() {
        Token value = tokens.get(position);
        switch (value.text()) {
            case "norvc", "nopic", "relax", "norelax", "push", "pop" -> position++;
            default -> throw error(value, Code.UNSUPPORTED_OPTION, value.text());
        }
    }

    private void align(boolean powerOfTwo) {
        Expr amount = expression();
        Expr fill = null;
        Expr max = null;
        if (accept(",")) {
            if (!peek(0).is(",") && !atEnd()) {
                fill = expression();
            }
            if (accept(",")) {
                max = expression();
            }
        }
        statements.add(new Statement.Align(amount, powerOfTwo, fill, max, line, column));
    }

    private void data(int size) {
        List<Expr> values = new ArrayList<>();
        do {
            values.add(expression());
        } while (accept(","));
        statements.add(new Statement.Data(size, values, line, column));
    }

    private void strings(boolean terminated) {
        StringBuilder bytes = new StringBuilder();
        do {
            Token string = tokens.get(position);
            if (string.kind() != Kind.STRING) {
                throw error(string, Code.EXPECTED_STRING, string.text());
            }
            position++;
            bytes.append(string.text());
            // Des chaînes juxtaposées n'en font qu'une.
            while (tokens.get(position).kind() == Kind.STRING) {
                bytes.append(tokens.get(position++).text());
            }
            if (terminated) {
                bytes.append('\0');
            }
        } while (accept(","));
        byte[] array = new byte[bytes.length()];
        for (int i = 0; i < array.length; i++) {
            array[i] = (byte) bytes.charAt(i);
        }
        statements.add(new Statement.Bytes(array, line, column));
    }

    private Expr optional() {
        return accept(",") ? expression() : null;
    }

    private void skipStatement() {
        while (!atEnd()) {
            position++;
        }
    }

    // ---- Opérandes ----

    private record Operand(Relocation relocation, Expr expr) {
    }

    private record Address(Operand offset, int base) {
    }

    private Operand constant() {
        return new Operand(Relocation.CONSTANT, expression());
    }

    /** Une constante, ou l'un des modificateurs {@code %xxx()} permis à cet endroit. */
    private Operand operand(Relocation... allowed) {
        if (!peek(0).is("%")) {
            return constant();
        }
        Token percent = tokens.get(position++);
        Token name = tokens.get(position);
        Relocation relocation = switch (name.text()) {
            case "hi" -> Relocation.HI;
            case "lo" -> Relocation.LO;
            case "pcrel_hi" -> Relocation.PCREL_HI;
            case "pcrel_lo" -> Relocation.PCREL_LO;
            default -> throw error(percent, Code.INVALID_RELOCATION, "%" + name.text());
        };
        // lui accepte %hi, auipc %pcrel_hi ; les instructions I et S acceptent %lo et %pcrel_lo.
        if (!List.of(allowed).contains(relocation)) {
            throw error(percent, Code.INVALID_RELOCATION, "%" + name.text());
        }
        position++;
        expect("(");
        Expr expr = expression();
        expect(")");
        return new Operand(relocation, expr);
    }

    /** {@code décalage(registre)}, le décalage pouvant manquer. */
    private Address address(Relocation... allowed) {
        Operand offset = new Operand(Relocation.NONE, null);
        if (!(peek(0).is("(") && registerAt(1) >= 0)) {
            offset = operand(allowed);
        }
        expect("(");
        int base = register();
        expect(")");
        return new Address(offset, base);
    }

    /** Vrai si l'opérande est un symbole seul ou le début d'une expression, et non une adresse indexée. */
    private boolean startsWithSymbol() {
        Token token = peek(0);
        if (token.kind() != Kind.NAME && token.kind() != Kind.LOCAL_REFERENCE) {
            return false;
        }
        for (int i = position; tokens.get(i).kind() != Kind.END_OF_STATEMENT; i++) {
            if (tokens.get(i).is("(") && Rv32Op.register(tokens.get(i + 1).text()) >= 0) {
                return false;
            }
        }
        return true;
    }

    private int fenceSet() {
        Token token = tokens.get(position);
        int bits = 0;
        int previous = -1;
        for (char c : token.text().toCharArray()) {
            int index = FENCE_LETTERS.indexOf(c);
            if (index <= previous) {
                throw error(token, Code.INVALID_FENCE_SET, token.text());
            }
            previous = index;
            bits |= 8 >> index;
        }
        if (token.kind() != Kind.NAME || bits == 0) {
            throw error(token, Code.INVALID_FENCE_SET, token.text());
        }
        position++;
        return bits;
    }

    private int registerAt(int offset) {
        Token token = peek(offset);
        return token.kind() == Kind.NAME ? Rv32Op.register(token.text()) : -1;
    }

    private int register() {
        int register = registerAt(0);
        if (register < 0) {
            Token token = tokens.get(position);
            throw error(token, Code.EXPECTED_REGISTER, token.text());
        }
        position++;
        return register;
    }

    private void comma() {
        if (!accept(",")) {
            Token token = tokens.get(position);
            throw error(token, Code.EXPECTED_COMMA, token.text());
        }
    }

    private void expect(String symbol) {
        if (!accept(symbol)) {
            Token token = tokens.get(position);
            throw error(token, Code.EXPECTED_PARENTHESIS, token.text());
        }
    }

    private boolean accept(String symbol) {
        if (peek(0).is(symbol)) {
            position++;
            return true;
        }
        return false;
    }

    private boolean atEnd() {
        return tokens.get(position).kind() == Kind.END_OF_STATEMENT;
    }

    /** Lexème à {@code offset} du courant, sans dépasser la fin de l'instruction. */
    private Token peek(int offset) {
        int i = position;
        while (i < position + offset && tokens.get(i).kind() != Kind.END_OF_STATEMENT) {
            i++;
        }
        return tokens.get(i);
    }

    // ---- Expressions ----

    /** Priorités de gas (et de llvm-mc en ELF), de la plus faible à la plus forte ; elles diffèrent du C. */
    private static int precedence(Token token) {
        if (token.kind() != Kind.SYMBOL) {
            return 0;
        }
        return switch (token.text()) {
            case "+", "-" -> 1;
            case "|", "^", "&" -> 2;
            case "*", "/", "%", "<<", ">>" -> 3;
            default -> 0;
        };
    }

    private Expr expression() {
        return binary(1);
    }

    private Expr binary(int minimum) {
        Expr left = unaryExpression();
        while (precedence(peek(0)) >= minimum) {
            Token operator = tokens.get(position++);
            Expr right = binary(precedence(operator) + 1);
            int depth = Math.max(left.depth(), right.depth()) + 1;
            checkDepth(depth, operator);
            left = new Expr.Binary(operator.text(), left, right, depth, operator.line(), operator.column());
        }
        return left;
    }

    private Expr unaryExpression() {
        Token token = tokens.get(position);
        checkDepth(++nesting, token);
        Expr result = primary(token);
        nesting--;
        return result;
    }

    private Expr primary(Token token) {
        int atLine = token.line();
        int atColumn = token.column();
        switch (token.kind()) {
            case NUMBER -> {
                position++;
                return new Expr.Number(token.value(), atLine, atColumn);
            }
            case LOCAL_REFERENCE -> {
                position++;
                return new Expr.Local(token.value(), token.text().endsWith("f"), atLine, atColumn);
            }
            case NAME -> {
                if (Rv32Op.register(token.text()) >= 0) {
                    throw error(token, Code.UNEXPECTED_REGISTER, token.text());
                }
                position++;
                return token.text().equals(".") ? new Expr.Here(atLine, atColumn)
                        : new Expr.Symbol(token.text(), atLine, atColumn);
            }
            case SYMBOL -> {
                if (token.is("(")) {
                    position++;
                    Expr inner = expression();
                    expect(")");
                    return inner;
                }
                if (token.is("-") || token.is("+") || token.is("~")) {
                    position++;
                    Expr operand = unaryExpression();
                    checkDepth(operand.depth() + 1, token);
                    return new Expr.Unary(token.text(), operand, operand.depth() + 1, atLine, atColumn);
                }
                throw error(token, Code.EXPECTED_EXPRESSION, token.text());
            }
            default -> throw error(token, Code.EXPECTED_EXPRESSION, token.text());
        }
    }

    private void checkDepth(int depth, Token at) {
        if (depth > MAX_DEPTH) {
            throw error(at, Code.EXPRESSION_TOO_DEEP, "");
        }
    }

    private static AsmException error(Token at, Code code, String detail) {
        return new AsmException(at.line(), at.column(), code, detail);
    }
}
