package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.BRANCH;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.FUNCT7_ALTERNATE;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.LOAD;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.MISC_MEM;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.OP;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.OP_IMM;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.STORE;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.SYSTEM;

import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Les 40 instructions RV32I et leur encodage (inverse de {@link Rv32Encoding}). Source : RISC-V Instruction
 * Set Manual, volume I, tableau « RV32I Base Instruction Set ».
 */
enum Rv32Op {
    LUI(Format.U, Rv32Encoding.LUI, 0, 0),
    AUIPC(Format.U, Rv32Encoding.AUIPC, 0, 0),
    JAL(Format.J, Rv32Encoding.JAL, 0, 0),
    JALR(Format.I, Rv32Encoding.JALR, 0, 0),
    BEQ(Format.B, BRANCH, 0, 0),
    BNE(Format.B, BRANCH, 1, 0),
    BLT(Format.B, BRANCH, 4, 0),
    BGE(Format.B, BRANCH, 5, 0),
    BLTU(Format.B, BRANCH, 6, 0),
    BGEU(Format.B, BRANCH, 7, 0),
    LB(Format.LOAD, LOAD, 0, 0),
    LH(Format.LOAD, LOAD, 1, 0),
    LW(Format.LOAD, LOAD, 2, 0),
    LBU(Format.LOAD, LOAD, 4, 0),
    LHU(Format.LOAD, LOAD, 5, 0),
    SB(Format.S, STORE, 0, 0),
    SH(Format.S, STORE, 1, 0),
    SW(Format.S, STORE, 2, 0),
    ADDI(Format.I, OP_IMM, 0, 0),
    SLTI(Format.I, OP_IMM, 2, 0),
    SLTIU(Format.I, OP_IMM, 3, 0),
    XORI(Format.I, OP_IMM, 4, 0),
    ORI(Format.I, OP_IMM, 6, 0),
    ANDI(Format.I, OP_IMM, 7, 0),
    SLLI(Format.SHIFT, OP_IMM, 1, 0),
    SRLI(Format.SHIFT, OP_IMM, 5, 0),
    SRAI(Format.SHIFT, OP_IMM, 5, FUNCT7_ALTERNATE),
    ADD(Format.R, OP, 0, 0),
    SUB(Format.R, OP, 0, FUNCT7_ALTERNATE),
    SLL(Format.R, OP, 1, 0),
    SLT(Format.R, OP, 2, 0),
    SLTU(Format.R, OP, 3, 0),
    XOR(Format.R, OP, 4, 0),
    SRL(Format.R, OP, 5, 0),
    SRA(Format.R, OP, 5, FUNCT7_ALTERNATE),
    OR(Format.R, OP, 6, 0),
    AND(Format.R, OP, 7, 0),
    FENCE(Format.FENCE, MISC_MEM, 0, 0),
    ECALL(Format.SYSTEM, SYSTEM, 0, 0),
    EBREAK(Format.SYSTEM, SYSTEM, 0, 0);

    /** Forme des opérandes ; LOAD et SHIFT sont des variantes du format I. */
    enum Format { U, J, I, B, LOAD, S, SHIFT, R, FENCE, SYSTEM }

    /** {@code fence iorw, iorw}, ce que vaut {@code fence} sans opérande. */
    static final int FULL_FENCE = 0x0FF0_000F;

    /** Noms ABI des registres, dans l'ordre x0 à x31. */
    static final List<String> ABI_NAMES = List.of(
            "zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2", "s0", "s1", "a0", "a1", "a2", "a3", "a4", "a5",
            "a6", "a7", "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10", "s11", "t3", "t4", "t5", "t6");

    private static final Map<String, Integer> REGISTERS = new HashMap<>();
    private static final Map<String, Rv32Op> BY_MNEMONIC = new HashMap<>();

    static {
        for (int i = 0; i < ABI_NAMES.size(); i++) {
            REGISTERS.put(ABI_NAMES.get(i), i);
            REGISTERS.put("x" + i, i);
        }
        REGISTERS.put("fp", 8);
        for (Rv32Op op : values()) {
            BY_MNEMONIC.put(op.mnemonic(), op);
        }
    }

    final Format format;
    private final int opcode;
    private final int funct3;
    private final int funct7;

    Rv32Op(Format format, int opcode, int funct3, int funct7) {
        this.format = format;
        this.opcode = opcode;
        this.funct3 = funct3;
        this.funct7 = funct7;
    }

    String mnemonic() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return l'instruction de ce nom, ou {@code null} */
    static Rv32Op of(String mnemonic) {
        return BY_MNEMONIC.get(mnemonic);
    }

    /** @return le numéro du registre, ou -1 si le nom n'en est pas un */
    static int register(String name) {
        return REGISTERS.getOrDefault(name, -1);
    }

    /** Le branchement de condition contraire : le bit de poids faible de funct3 l'inverse. */
    Rv32Op inverted() {
        for (Rv32Op op : values()) {
            if (op.format == Format.B && op.funct3 == (funct3 ^ 1)) {
                return op;
            }
        }
        throw new IllegalStateException(name() + " n'est pas un branchement");
    }

    /**
     * Encode l'instruction. Les champs sans objet pour le format sont ignorés ; {@code imm} a déjà été
     * vérifié (pour U, c'est la valeur sur 20 bits ; pour FENCE, les bits pred et succ).
     */
    int encode(int rd, int rs1, int rs2, int imm) {
        return switch (format) {
            case U -> imm << 12 | rd << 7 | opcode;
            case J -> (imm >> 20 & 1) << 31 | (imm >> 1 & 0x3FF) << 21 | (imm >> 11 & 1) << 20
                    | imm & 0xF_F000 | rd << 7 | opcode;
            case I, LOAD -> imm << 20 | rs1 << 15 | funct3 << 12 | rd << 7 | opcode;
            case SHIFT -> funct7 << 25 | (imm & 31) << 20 | rs1 << 15 | funct3 << 12 | rd << 7 | opcode;
            case B -> (imm >> 12 & 1) << 31 | (imm >> 5 & 0x3F) << 25 | rs2 << 20 | rs1 << 15 | funct3 << 12
                    | (imm >> 1 & 0xF) << 8 | (imm >> 11 & 1) << 7 | opcode;
            case S -> (imm >> 5 & 0x7F) << 25 | rs2 << 20 | rs1 << 15 | funct3 << 12 | (imm & 31) << 7 | opcode;
            case R -> funct7 << 25 | rs2 << 20 | rs1 << 15 | funct3 << 12 | rd << 7 | opcode;
            case FENCE -> imm << 20 | opcode;
            case SYSTEM -> this == ECALL ? Rv32Encoding.ECALL_WORD : Rv32Encoding.EBREAK_WORD;
        };
    }

    /**
     * Retrouve l'instruction d'un mot. FENCE, ECALL et EBREAK sont laissés à l'appelant : leurs champs sont
     * presque tous imposés.
     *
     * @return {@code null} si le mot n'est aucune des autres instructions
     */
    static Rv32Op decode(int word) {
        for (Rv32Op op : values()) {
            if (op.format == Format.FENCE || op.format == Format.SYSTEM || op.opcode != Rv32Encoding.opcode(word)) {
                continue;
            }
            boolean funct3Matches = op.format == Format.U || op.format == Format.J
                    || op.funct3 == Rv32Encoding.funct3(word);
            boolean funct7Matches = op.format != Format.R && op.format != Format.SHIFT
                    || op.funct7 == Rv32Encoding.funct7(word);
            if (funct3Matches && funct7Matches) {
                return op;
            }
        }
        return null;
    }
}
