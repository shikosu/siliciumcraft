package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.OptionalInt;

/**
 * Champs d'une instruction RV32I. Source : RISC-V Instruction Set Manual, volume I, chapitre « RV32I Base
 * Integer Instruction Set », figures des formats R, I, S, B, U et J.
 *
 * <p>Le bit de signe d'un immédiat est toujours le bit 31 : un décalage arithmétique ({@code >>}) l'étend.
 */
public final class Rv32Encoding {

    public static final int LUI = 0b0110111;
    public static final int AUIPC = 0b0010111;
    public static final int JAL = 0b1101111;
    public static final int JALR = 0b1100111;
    public static final int BRANCH = 0b1100011;
    public static final int LOAD = 0b0000011;
    public static final int STORE = 0b0100011;
    public static final int OP_IMM = 0b0010011;
    public static final int OP = 0b0110011;
    public static final int MISC_MEM = 0b0001111;
    public static final int SYSTEM = 0b1110011;

    public static final int ECALL_WORD = 0x0000_0073;
    public static final int EBREAK_WORD = 0x0010_0073;

    /** Champ funct7 de SUB, SRA et SRAI : seul le bit 30 distingue ces instructions de ADD, SRL et SRLI. */
    public static final int FUNCT7_ALTERNATE = 0b0100000;

    /** Registres que la convention d'appel réserve : adresse de retour, pile, second lien. */
    public static final int RA = 1;
    public static final int SP = 2;
    public static final int T0 = 5;

    private Rv32Encoding() {
    }

    /** @return vrai pour un appel de fonction : un saut qui range l'adresse de retour dans ra ou t0 */
    public static boolean isCall(int word) {
        boolean jump = opcode(word) == JAL || opcode(word) == JALR && funct3(word) == 0;
        return jump && (rd(word) == RA || rd(word) == T0);
    }

    public static int opcode(int word) {
        return word & 0x7F;
    }

    public static int rd(int word) {
        return word >>> 7 & 31;
    }

    public static int funct3(int word) {
        return word >>> 12 & 7;
    }

    public static int rs1(int word) {
        return word >>> 15 & 31;
    }

    public static int rs2(int word) {
        return word >>> 20 & 31;
    }

    public static int funct7(int word) {
        return word >>> 25;
    }

    /** @return la cible d'un saut ou d'un branchement écrite dans l'instruction, si elle en a une */
    public static OptionalInt target(int word, int pc) {
        return switch (opcode(word)) {
            case JAL -> OptionalInt.of(pc + immJ(word));
            case BRANCH -> OptionalInt.of(pc + immB(word));
            default -> OptionalInt.empty();
        };
    }

    /** Format I : imm[11:0] = bits 31 à 20. */
    public static int immI(int word) {
        return word >> 20;
    }

    /** Format S : imm[11:5] = bits 31 à 25, imm[4:0] = bits 11 à 7. */
    public static int immS(int word) {
        return word >> 25 << 5 | rd(word);
    }

    /** Format B : imm[12|10:5] = bits 31 à 25, imm[4:1|11] = bits 11 à 7 ; toujours pair. */
    public static int immB(int word) {
        return word >> 31 << 12 | (word >>> 7 & 1) << 11 | (word >>> 25 & 0x3F) << 5 | (word >>> 8 & 0xF) << 1;
    }

    /** Format U : imm[31:12] = bits 31 à 12, déjà en place. */
    public static int immU(int word) {
        return word & 0xFFFF_F000;
    }

    /** Format J : imm[20|10:1|11|19:12] = bits 31 à 12 ; toujours pair. */
    public static int immJ(int word) {
        return word >> 31 << 20 | word & 0xF_F000 | (word >>> 20 & 1) << 11 | (word >>> 21 & 0x3FF) << 1;
    }
}
