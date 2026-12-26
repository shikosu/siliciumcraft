package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError.Code;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Statement.Relocation;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Statement.Section.Kind;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Assembleur RV32I, sous-ensemble de la syntaxe de GNU as. La référence de comparaison est
 * {@code llvm-mc -triple=riscv32 -mattr=-relax} ; les écarts volontaires sont :
 * <ul>
 *   <li>une constante seule comme cible de saut est une adresse, pas un décalage (GNU as, et le
 *       {@link Disassembler}) ;</li>
 *   <li>une instruction à une adresse non multiple de 4 est refusée : ce processeur ne peut pas l'exécuter ;</li>
 *   <li>{@code li} d'une valeur inconnue au placement prend deux mots : llvm-mc refuse un symbole défini
 *       plus loin, et ne met qu'un mot pour une différence d'étiquettes vers l'avant ;</li>
 *   <li>{@code '\0'} vaut 0.</li>
 * </ul>
 *
 * <p>Déroulement : analyse, placement (répété tant que des branchements trop courts apparaissent), puis
 * encodage. Toutes les boucles et la mémoire sont bornées par la taille de la source et de l'image.
 */
public final class Assembler {

    /** Taille maximale de la source, en octets UTF-8. */
    public static final int MAX_SOURCE_BYTES = 64 * 1024;
    /** Taille maximale de l'image, en octets. */
    public static final int MAX_IMAGE_BYTES = 1024 * 1024;
    public static final int MAX_ERRORS = 50;
    /** Adresse de la RAM, où commence {@code .bss}. */
    public static final int RAM_BASE = 0x1000_0000;
    /** Étendue de la plage de RAM, en octets. */
    private static final long RAM_WINDOW_BYTES = 0x1000_0000L;

    private static final int WORD = 4;
    private static final int MAX_ALIGN_SHIFT = 16;
    /** Chaque passe allonge au moins un branchement ; au-delà, les restants sont signalés hors de portée. */
    private static final int MAX_LAYOUT_PASSES = 32;
    private static final long MIN_VALUE = Integer.MIN_VALUE;
    private static final long MAX_VALUE = 0xFFFF_FFFFL;
    private static final int IMM12_MIN = -2048;
    private static final int IMM12_MAX = 2047;
    private static final int BRANCH_RANGE = 1 << 12;
    private static final int JUMP_RANGE = 1 << 20;
    /** {@code c.nop}, que llvm-mc emploie pour combler un demi-mot. */
    private static final byte[] COMPRESSED_NOP = {0x01, 0x00};

    private final List<Statement> statements;
    private final List<AsmError> errors;
    private final Symbols symbols;

    private final BitSet longBranches = new BitSet();
    /** {@code li} dont la valeur était connue au placement. */
    private final BitSet knownImmediates = new BitSet();
    private Symbols.Place[] places;
    private int[] sizes;
    private List<AsmError> layoutErrors;
    private final Map<Kind, Long> ends = new EnumMap<>(Kind.class);
    private final Map<Kind, Long> alignments = new EnumMap<>(Kind.class);
    private final Map<Kind, Long> bases = new EnumMap<>(Kind.class);
    private final Map<Kind, byte[]> contents = new EnumMap<>(Kind.class);
    /** Adresse d'un {@code auipc %pcrel_hi} vers son numéro d'instruction. */
    private final Map<Long, Integer> highParts = new HashMap<>();

    private Assembler(List<Statement> statements, List<AsmError> errors) {
        this.statements = statements;
        this.errors = errors;
        this.symbols = new Symbols(statements, errors);
    }

    /** N'échoue jamais : toute faute de la source devient une {@link AsmError}. */
    public static AsmResult assemble(String source) {
        if (source.length() > MAX_SOURCE_BYTES
                || source.getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) {
            return failure(List.of(new AsmError(1, 1, Code.SOURCE_TOO_LARGE, "")));
        }
        List<AsmError> errors = new ArrayList<>();
        List<Statement> statements = new Parser(new Lexer(source, errors).tokens(), errors).statements();
        return new Assembler(statements, errors).run();
    }

    private AsmResult run() {
        for (int pass = 1; ; pass++) {
            layout();
            if (pass == MAX_LAYOUT_PASSES || !lengthenBranches()) {
                break;
            }
        }
        errors.addAll(layoutErrors);
        byte[] image = emit();
        if (!errors.isEmpty()) {
            return failure(errors);
        }
        return new AsmResult(image, List.of(), symbols.values(), symbols.labels());
    }

    private static AsmResult failure(List<AsmError> errors) {
        List<AsmError> sorted = new LinkedHashSet<>(errors).stream()
                .sorted(Comparator.comparingInt(AsmError::line).thenComparingInt(AsmError::column))
                .limit(MAX_ERRORS)
                .toList();
        return new AsmResult(new byte[0], sorted, Map.of(), Map.of());
    }

    // ---- Placement ----

    private void layout() {
        places = new Symbols.Place[statements.size()];
        sizes = new int[statements.size()];
        layoutErrors = new ArrayList<>();
        knownImmediates.clear();
        symbols.startLayout(places);
        for (Kind kind : Kind.values()) {
            ends.put(kind, 0L);
            alignments.put(kind, (long) WORD);
        }
        Kind section = Kind.TEXT;
        for (int i = 0; i < statements.size(); i++) {
            Statement statement = statements.get(i);
            if (statement instanceof Statement.Section s) {
                section = s.kind();
            }
            long offset = ends.get(section);
            places[i] = new Symbols.Place(section, offset);
            symbols.setHorizon(i);
            if (statement instanceof Statement.Equ equ) {
                symbols.precompute(equ, i);
            }
            try {
                long size = size(statement, i, section, offset);
                long limit = section == Kind.BSS ? RAM_WINDOW_BYTES : MAX_IMAGE_BYTES;
                if (size > limit - offset) {
                    throw error(statement, Code.IMAGE_TOO_LARGE, "");
                }
                sizes[i] = (int) size;
                ends.put(section, offset + size);
            } catch (AsmException e) {
                layoutErrors.add(e.error());
            }
        }
        bases.put(Kind.TEXT, 0L);
        bases.put(Kind.RODATA, alignUp(ends.get(Kind.TEXT), alignments.get(Kind.RODATA)));
        bases.put(Kind.BSS, (long) RAM_BASE);
        bases.put(Kind.DISCARDED, 0L);
        symbols.resolve(bases);
    }

    private long size(Statement statement, int i, Kind section, long offset) {
        return switch (statement) {
            case Statement.Instruction instruction -> {
                if (offset % WORD != 0) {
                    throw error(instruction, Code.MISALIGNED_INSTRUCTION, "");
                }
                yield longBranches.get(i) ? 2 * WORD : WORD;
            }
            case Statement.LoadImmediate li -> {
                if (offset % WORD != 0) {
                    throw error(li, Code.MISALIGNED_INSTRUCTION, "");
                }
                yield WORD * immediateWords(li, i);
            }
            case Statement.Data data -> (long) data.size() * data.values().size();
            case Statement.Bytes bytes -> bytes.bytes().length;
            case Statement.Space space -> {
                long count = absolute(space.count(), i);
                if (count < 0) {
                    throw error(space, Code.VALUE_OUT_OF_RANGE, Long.toString(count));
                }
                yield count;
            }
            case Statement.Align align -> padding(align, i, section, offset);
            case Statement.Org org -> {
                // Un .org est relatif au début de la section ; une étiquette de celle-ci convient aussi.
                Symbols.Value target = symbols.evaluate(org.offset(), i, 0);
                if (target.section() != null && target.section() != section) {
                    throw error(org, Code.NOT_CONSTANT, "");
                }
                if (target.number() < offset) {
                    throw error(org, Code.ORG_BACKWARDS, Long.toString(target.number()));
                }
                yield target.number() - offset;
            }
            case Statement.Section s -> 0;
            case Statement.Label l -> 0;
            case Statement.Equ e -> 0;
        };
    }

    private int immediateWords(Statement.LoadImmediate li, int i) {
        if (li.low()) {
            return 1;
        }
        try {
            long value = absolute(li.expr(), i);
            knownImmediates.set(i);
            return value < MIN_VALUE || value > MAX_VALUE ? 1 : expand(li.rd(), (int) value).length;
        } catch (AsmException e) {
            // Inconnue pour l'instant : forme longue. Les vraies fautes sont signalées à l'encodage.
            return 2;
        }
    }

    private long padding(Statement.Align align, int i, Kind section, long offset) {
        long amount = absolute(align.amount(), i);
        long alignment;
        if (align.powerOfTwo()) {
            alignment = amount >= 0 && amount <= MAX_ALIGN_SHIFT ? 1L << amount : 0;
        } else {
            alignment = amount == 0 ? 1 : amount;
        }
        if (alignment <= 0 || alignment > 1L << MAX_ALIGN_SHIFT || Long.bitCount(alignment) != 1) {
            throw error(align, Code.INVALID_ALIGNMENT, Long.toString(amount));
        }
        alignments.merge(section, alignment, Math::max);
        long padding = alignUp(offset, alignment) - offset;
        if (align.max() != null) {
            long max = absolute(align.max(), i);
            // Comme gas, un maximum nul ou négatif ne limite rien.
            if (max > 0 && padding > max) {
                return 0;
            }
        }
        return padding;
    }

    private static long alignUp(long value, long alignment) {
        return (value + alignment - 1) & -alignment;
    }

    private long absolute(Expr expr, int i) {
        Symbols.Value value = symbols.evaluate(expr, i, 0);
        if (value.section() != null) {
            throw new AsmException(expr.line(), expr.column(), Code.NOT_CONSTANT, "");
        }
        return value.number();
    }

    /** Comme gas et llvm-mc, un branchement hors de portée devient un branchement contraire suivi d'un saut. */
    private boolean lengthenBranches() {
        boolean changed = false;
        for (int i = 0; i < statements.size(); i++) {
            if (statements.get(i) instanceof Statement.Instruction instruction
                    && instruction.op().format == Rv32Op.Format.B && !longBranches.get(i)) {
                try {
                    int offset = offsetTo(instruction.expr(), i, address(i));
                    if (offset < -BRANCH_RANGE || offset >= BRANCH_RANGE) {
                        longBranches.set(i);
                        changed = true;
                    }
                } catch (AsmException e) {
                    // Signalée à l'encodage.
                }
            }
        }
        return changed;
    }

    private long address(int i) {
        Symbols.Place place = places[i];
        return bases.get(place.section()) + place.offset();
    }

    // ---- Encodage ----

    private byte[] emit() {
        for (Kind kind : List.of(Kind.TEXT, Kind.RODATA, Kind.DISCARDED)) {
            contents.put(kind, new byte[ends.get(kind).intValue()]);
        }
        for (int i = 0; i < statements.size(); i++) {
            if (statements.get(i) instanceof Statement.Instruction instruction
                    && instruction.relocation() == Relocation.PCREL_HI) {
                highParts.put(address(i), i);
            }
        }
        for (int i = 0; i < statements.size(); i++) {
            try {
                emit(statements.get(i), i);
            } catch (AsmException e) {
                errors.add(e.error());
            }
        }
        byte[] text = contents.get(Kind.TEXT);
        byte[] rodata = contents.get(Kind.RODATA);
        if (rodata.length == 0) {
            return text;
        }
        long length = bases.get(Kind.RODATA) + rodata.length;
        if (length > MAX_IMAGE_BYTES) {
            errors.add(new AsmError(1, 1, Code.IMAGE_TOO_LARGE, Long.toString(length)));
            return new byte[0];
        }
        byte[] image = new byte[(int) length];
        System.arraycopy(text, 0, image, 0, text.length);
        System.arraycopy(rodata, 0, image, bases.get(Kind.RODATA).intValue(), rodata.length);
        return image;
    }

    private void emit(Statement statement, int i) {
        Symbols.Place place = places[i];
        int at = (int) place.offset();
        int size = sizes[i];
        switch (statement) {
            case Statement.Equ equ -> symbols.evaluate(new Expr.Symbol(equ.name(), equ.line(), equ.column()),
                    i + 1, 0);
            case Statement.Instruction instruction -> {
                if (size != 0) {
                    words(statement, place, instructionWords(instruction, i));
                }
            }
            case Statement.LoadImmediate li -> {
                if (size != 0) {
                    words(statement, place, immediate(li, i, size / WORD));
                }
            }
            case Statement.Data data -> {
                for (int n = 0; size != 0 && n < data.values().size(); n++) {
                    Expr expr = data.values().get(n);
                    long value = symbols.evaluate(expr, i, n * data.size()).number();
                    int bits = 8 * data.size();
                    if (value < -(1L << bits - 1) || value >= 1L << bits) {
                        throw new AsmException(expr.line(), expr.column(), Code.VALUE_OUT_OF_RANGE,
                                Long.toString(value));
                    }
                    for (int b = 0; b < data.size(); b++) {
                        put(statement, place.section(), at + n * data.size() + b, (byte) (value >> 8 * b));
                    }
                }
            }
            case Statement.Bytes bytes -> {
                for (int n = 0; n < size; n++) {
                    put(statement, place.section(), at + n, bytes.bytes()[n]);
                }
            }
            case Statement.Space space -> fill(statement, place, size, space.value(), i);
            case Statement.Org org -> fill(statement, place, size, org.fill(), i);
            case Statement.Align align -> {
                if (align.fill() == null && place.section() == Kind.TEXT) {
                    padWithNops(at, size);
                } else {
                    fill(statement, place, size, align.fill(), i);
                }
            }
            case Statement.Section s -> {
            }
            case Statement.Label l -> {
            }
        }
    }

    /** Zéro jusqu'au demi-mot, un c.nop jusqu'au mot, puis des nop : le remplissage de llvm-mc. */
    private void padWithNops(int at, int size) {
        byte[] text = contents.get(Kind.TEXT);
        int position = at + size % 2;
        int end = at + size;
        if ((end - position) % WORD != 0) {
            System.arraycopy(COMPRESSED_NOP, 0, text, position, COMPRESSED_NOP.length);
            position += COMPRESSED_NOP.length;
        }
        for (; position < end; position += WORD) {
            putWord(text, position, Rv32Op.ADDI.encode(0, 0, 0, 0));
        }
    }

    private void fill(Statement statement, Symbols.Place place, int size, Expr expr, int i) {
        long value = expr == null ? 0 : symbols.evaluate(expr, i, 0).number();
        if (value < Byte.MIN_VALUE || value > 0xFF) {
            throw error(statement, Code.VALUE_OUT_OF_RANGE, Long.toString(value));
        }
        if (place.section() == Kind.BSS) {
            // Pas de boucle : la réservation peut couvrir toute la RAM.
            if (value != 0 && size > 0) {
                throw error(statement, Code.DATA_IN_BSS, "");
            }
            return;
        }
        for (int n = 0; n < size; n++) {
            put(statement, place.section(), (int) place.offset() + n, (byte) value);
        }
    }

    /** La .bss ne contient pas d'octets : seuls des zéros peuvent y être « écrits ». */
    private void put(Statement statement, Kind section, int at, byte value) {
        if (section != Kind.BSS) {
            contents.get(section)[at] = value;
        } else if (value != 0) {
            throw error(statement, Code.DATA_IN_BSS, "");
        }
    }

    private void words(Statement statement, Symbols.Place place, int[] words) {
        if (place.section() == Kind.BSS) {
            throw error(statement, Code.DATA_IN_BSS, "");
        }
        for (int n = 0; n < words.length; n++) {
            putWord(contents.get(place.section()), (int) place.offset() + n * WORD, words[n]);
        }
    }

    private static void putWord(byte[] target, int at, int word) {
        for (int b = 0; b < WORD; b++) {
            target[at + b] = (byte) (word >>> 8 * b);
        }
    }

    private int[] immediate(Statement.LoadImmediate li, int i, int count) {
        long value = symbols.evaluate(li.expr(), i, 0).number();
        checkWord(li.expr(), value);
        int v = (int) value;
        if (li.low()) {
            return new int[] {Rv32Op.ADDI.encode(li.rd(), 0, 0, low(v))};
        }
        if (knownImmediates.get(i)) {
            int[] words = expand(li.rd(), v);
            if (words.length == count) {
                return words;
            }
        }
        return new int[] {Rv32Op.LUI.encode(li.rd(), 0, 0, high(v)), Rv32Op.ADDI.encode(li.rd(), li.rd(), 0, low(v))};
    }

    /** Développement de {@code li} : celui de llvm-mc pour RV32I. */
    private static int[] expand(int rd, int value) {
        if (value >= IMM12_MIN && value <= IMM12_MAX) {
            return new int[] {Rv32Op.ADDI.encode(rd, 0, 0, value)};
        }
        if (low(value) == 0) {
            return new int[] {Rv32Op.LUI.encode(rd, 0, 0, high(value))};
        }
        // llvm-mc préfère « addi puis slli » quand la valeur est un très petit nombre décalé.
        int shift = Integer.numberOfTrailingZeros(value);
        int shifted = value >> shift;
        if (shift > 0 && shifted >= -32 && shifted < 32) {
            return new int[] {Rv32Op.ADDI.encode(rd, 0, 0, shifted), Rv32Op.SLLI.encode(rd, rd, 0, shift)};
        }
        return new int[] {Rv32Op.LUI.encode(rd, 0, 0, high(value)), Rv32Op.ADDI.encode(rd, rd, 0, low(value))};
    }

    /** Valeur de {@code %hi} : les 20 bits hauts, arrondis pour compenser le signe de {@code %lo}. */
    private static int high(int value) {
        return value + 0x800 >>> 12;
    }

    /** Valeur de {@code %lo} : les 12 bits bas, signés. */
    private static int low(int value) {
        return value << 20 >> 20;
    }

    private static void checkWord(Expr at, long value) {
        if (value < MIN_VALUE || value > MAX_VALUE) {
            throw new AsmException(at.line(), at.column(), Code.VALUE_OUT_OF_RANGE, Long.toString(value));
        }
    }

    /** Décalage, modulo 2³², de {@code from} à l'adresse que désigne {@code expr}. */
    private int offsetTo(Expr expr, int i, long from) {
        long target = symbols.evaluate(expr, i, 0).number();
        checkWord(expr, target);
        return (int) target - (int) from;
    }

    private int[] instructionWords(Statement.Instruction in, int i) {
        Rv32Op op = in.op();
        long pc = address(i);
        if (in.relocation() == Relocation.TARGET) {
            return jump(in, i, pc);
        }
        int imm = switch (in.relocation()) {
            case NONE -> op.format == Rv32Op.Format.FENCE ? in.rs2() : 0;
            case CONSTANT -> constantImmediate(op, in.expr(), symbols.evaluate(in.expr(), i, 0).number());
            case HI, LO -> {
                long value = symbols.evaluate(in.expr(), i, 0).number();
                checkWord(in.expr(), value);
                yield in.relocation() == Relocation.HI ? high((int) value) : low((int) value);
            }
            case PCREL_HI -> high(offsetTo(in.expr(), i, pc));
            case PAIR_LO -> low(offsetTo(in.expr(), i - 1, pc - WORD));
            case PCREL_LO -> pcrelLow(in.expr(), i);
            case TARGET -> throw new IllegalStateException();
        };
        return new int[] {op.encode(in.rd(), in.rs1(), in.rs2(), imm)};
    }

    private int pcrelLow(Expr label, int i) {
        long address = symbols.evaluate(label, i, 0).number();
        Integer high = highParts.get(address);
        if (high == null) {
            throw new AsmException(label.line(), label.column(), Code.INVALID_RELOCATION, "%pcrel_lo");
        }
        Statement.Instruction auipc = (Statement.Instruction) statements.get(high);
        return low(offsetTo(auipc.expr(), high, address));
    }

    private static int constantImmediate(Rv32Op op, Expr at, long value) {
        boolean fits = switch (op.format) {
            case U -> value >= 0 && value < 1 << 20;
            case SHIFT -> value >= 0 && value < Integer.SIZE;
            // llvm-mc admet aussi l'écriture non signée d'un négatif sur 32 bits (0xffffffff pour -1).
            default -> value >= IMM12_MIN && value <= IMM12_MAX
                    || value >= MAX_VALUE + 1 + IMM12_MIN && value <= MAX_VALUE;
        };
        if (!fits) {
            throw new AsmException(at.line(), at.column(), Code.IMMEDIATE_OUT_OF_RANGE, Long.toString(value));
        }
        return (int) value;
    }

    private int[] jump(Statement.Instruction in, int i, long pc) {
        boolean lengthened = longBranches.get(i);
        long from = lengthened ? pc + WORD : pc;
        int offset = offsetTo(in.expr(), i, from);
        boolean branch = in.op().format == Rv32Op.Format.B && !lengthened;
        int range = branch ? BRANCH_RANGE : JUMP_RANGE;
        Expr at = in.expr();
        if ((offset & 1) != 0) {
            throw new AsmException(at.line(), at.column(), Code.ODD_TARGET, Integer.toString(offset));
        }
        if (offset < -range || offset >= range) {
            throw new AsmException(at.line(), at.column(), Code.TARGET_OUT_OF_RANGE, Integer.toString(offset));
        }
        if (lengthened) {
            return new int[] {in.op().inverted().encode(0, in.rs1(), in.rs2(), 2 * WORD),
                    Rv32Op.JAL.encode(0, 0, 0, offset)};
        }
        return new int[] {in.op().encode(in.rd(), in.rs1(), in.rs2(), offset)};
    }

    private static AsmException error(Statement at, Code code, String detail) {
        return new AsmException(at.line(), at.column(), code, detail);
    }
}
