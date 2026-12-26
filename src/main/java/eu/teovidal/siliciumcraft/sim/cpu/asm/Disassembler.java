package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;

/**
 * Désassembleur RV32I en syntaxe GNU. Réassembler le texte à la même adresse redonne le même mot ; les
 * cibles de saut sont donc des adresses absolues, et tout mot sans écriture exacte devient {@code .word}.
 */
public final class Disassembler {

    private static final int RA = 1;

    private Disassembler() {
    }

    /** @param pc adresse de l'instruction, qui sert à calculer les cibles de saut */
    public static String text(int word, int pc) {
        if (word == Rv32Encoding.ECALL_WORD) {
            return "ecall";
        }
        if (word == Rv32Encoding.EBREAK_WORD) {
            return "ebreak";
        }
        if (Rv32Encoding.opcode(word) == Rv32Encoding.MISC_MEM) {
            return fence(word);
        }
        Rv32Op op = Rv32Op.decode(word);
        if (op == null) {
            return raw(word);
        }
        int rdIndex = Rv32Encoding.rd(word);
        int rs1Index = Rv32Encoding.rs1(word);
        int rs2Index = Rv32Encoding.rs2(word);
        String rd = name(rdIndex);
        String rs1 = name(rs1Index);
        String rs2 = name(rs2Index);
        String mnemonic = op.mnemonic();
        return switch (op.format) {
            case U -> mnemonic + " " + rd + ", " + hex(word >>> 12);
            case J -> {
                String target = hex(pc + Rv32Encoding.immJ(word));
                yield switch (rdIndex) {
                    case 0 -> "j " + target;
                    case RA -> "jal " + target;
                    default -> "jal " + rd + ", " + target;
                };
            }
            case B -> branch(op, rs1Index, rs2Index, hex(pc + Rv32Encoding.immB(word)));
            case LOAD -> mnemonic + " " + rd + ", " + Rv32Encoding.immI(word) + "(" + rs1 + ")";
            case S -> mnemonic + " " + rs2 + ", " + Rv32Encoding.immS(word) + "(" + rs1 + ")";
            case SHIFT -> mnemonic + " " + rd + ", " + rs1 + ", " + rs2Index;
            case I -> immediate(op, rdIndex, rs1Index, Rv32Encoding.immI(word));
            case R -> {
                if (op == Rv32Op.SUB && rs1Index == 0) {
                    yield "neg " + rd + ", " + rs2;
                }
                if (op == Rv32Op.SLTU && rs1Index == 0) {
                    yield "snez " + rd + ", " + rs2;
                }
                if (op == Rv32Op.SLT && rs2Index == 0) {
                    yield "sltz " + rd + ", " + rs1;
                }
                if (op == Rv32Op.SLT && rs1Index == 0) {
                    yield "sgtz " + rd + ", " + rs2;
                }
                yield mnemonic + " " + rd + ", " + rs1 + ", " + rs2;
            }
            case FENCE, SYSTEM -> raw(word); // déjà traités
        };
    }

    private static String immediate(Rv32Op op, int rdIndex, int rs1Index, int imm) {
        String rd = name(rdIndex);
        String rs1 = name(rs1Index);
        if (op == Rv32Op.JALR) {
            String address = imm + "(" + rs1 + ")";
            if (rdIndex == 0) {
                if (imm != 0) {
                    return "jr " + address;
                }
                return rs1Index == RA ? "ret" : "jr " + rs1;
            }
            if (rdIndex == RA && imm == 0) {
                return "jalr " + rs1;
            }
            return "jalr " + rd + ", " + address;
        }
        if (op == Rv32Op.ADDI) {
            if (rdIndex == 0 && rs1Index == 0 && imm == 0) {
                return "nop";
            }
            if (rs1Index == 0) {
                return "li " + rd + ", " + imm;
            }
            if (imm == 0) {
                return "mv " + rd + ", " + rs1;
            }
        }
        if (op == Rv32Op.XORI && imm == -1) {
            return "not " + rd + ", " + rs1;
        }
        if (op == Rv32Op.SLTIU && imm == 1) {
            return "seqz " + rd + ", " + rs1;
        }
        return op.mnemonic() + " " + rd + ", " + rs1 + ", " + imm;
    }

    private static String branch(Rv32Op op, int rs1, int rs2, String target) {
        if (rs2 == 0) {
            String zero = switch (op) {
                case BEQ -> "beqz";
                case BNE -> "bnez";
                case BLT -> "bltz";
                case BGE -> "bgez";
                default -> null;
            };
            if (zero != null) {
                return zero + " " + name(rs1) + ", " + target;
            }
        }
        if (rs1 == 0 && (op == Rv32Op.BLT || op == Rv32Op.BGE)) {
            return (op == Rv32Op.BLT ? "bgtz " : "blez ") + name(rs2) + ", " + target;
        }
        return op.mnemonic() + " " + name(rs1) + ", " + name(rs2) + ", " + target;
    }

    /** Seuls les FENCE de rd, rs1, funct3 et fm nuls, avec pred et succ non vides, ont une écriture. */
    private static String fence(int word) {
        int pred = word >>> 24 & 0xF;
        int succ = word >>> 20 & 0xF;
        if (word == Rv32Op.FULL_FENCE) {
            return "fence";
        }
        if ((word & 0xF00F_FFFF) != Rv32Encoding.MISC_MEM || pred == 0 || succ == 0) {
            return raw(word);
        }
        return "fence " + fenceSet(pred) + ", " + fenceSet(succ);
    }

    private static String fenceSet(int bits) {
        StringBuilder set = new StringBuilder();
        for (int i = 0; i < Parser.FENCE_LETTERS.length(); i++) {
            if ((bits & 8 >> i) != 0) {
                set.append(Parser.FENCE_LETTERS.charAt(i));
            }
        }
        return set.toString();
    }

    private static String name(int register) {
        return Rv32Op.ABI_NAMES.get(register);
    }

    private static String hex(int value) {
        return "0x" + Integer.toHexString(value);
    }

    private static String raw(int word) {
        String hex = Integer.toHexString(word);
        return ".word 0x" + "0".repeat(8 - hex.length()) + hex;
    }
}
