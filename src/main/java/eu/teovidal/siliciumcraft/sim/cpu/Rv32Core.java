package eu.teovidal.siliciumcraft.sim.cpu;

import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.funct3;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.funct7;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.rd;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.rs1;
import static eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding.rs2;

import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;
import java.util.Arrays;

/**
 * Processeur RV32I de référence : 32 registres, un compteur de programme, une instruction par
 * {@link #step}. Il ne connaît ni l'horloge ni la carte mémoire, qui sont l'affaire de l'appelant.
 *
 * <p>Choix laissés libres par la spécification : un accès non aligné arrête le processeur, puisque
 * l'interface matérielle ne transporte que des mots alignés. ECALL et EBREAK l'arrêtent aussi. Les
 * extensions (CSR, FENCE.I, multiplication…) sont des instructions illégales.
 */
public final class Rv32Core {

    public static final int REGISTER_COUNT = 32;
    private static final int WORD_BYTES = 4;

    private final int[] registers = new int[REGISTER_COUNT];
    private int pc;

    /** Remet les registres à zéro et place {@code pc} au début du programme. */
    public void reset(int startAddress) {
        Arrays.fill(registers, 0);
        pc = startAddress;
    }

    public int pc() {
        return pc;
    }

    public int register(int index) {
        return registers[index];
    }

    /** @return une copie des 32 registres */
    public int[] registers() {
        return registers.clone();
    }

    /** Copie les 32 registres dans un tableau existant, sans rien allouer. */
    void copyRegisters(int[] target) {
        System.arraycopy(registers, 0, target, 0, REGISTER_COUNT);
    }

    boolean hasRegisters(int[] expected) {
        return Arrays.equals(registers, expected);
    }

    /** Reprend un état sauvegardé. x0 reste nul quoi que contienne {@code saved}. */
    public void restore(int savedPc, int[] saved) {
        if (saved.length != REGISTER_COUNT) {
            throw new IllegalArgumentException(saved.length + " registres au lieu de " + REGISTER_COUNT);
        }
        System.arraycopy(saved, 0, registers, 0, REGISTER_COUNT);
        registers[0] = 0;
        pc = savedPc;
    }

    /** Passe à l'instruction suivante sans l'exécuter : sortie d'un EBREAK. */
    void skip() {
        pc += WORD_BYTES;
    }

    /**
     * Exécute une instruction.
     *
     * @throws CpuTrap si elle est impossible ou demande l'arrêt ; l'état du processeur est alors inchangé
     */
    public void step(CpuBus bus) {
        int word = bus.fetch(pc);
        int next = pc + WORD_BYTES;
        switch (Rv32Encoding.opcode(word)) {
            case Rv32Encoding.LUI -> write(rd(word), Rv32Encoding.immU(word));
            case Rv32Encoding.AUIPC -> write(rd(word), pc + Rv32Encoding.immU(word));
            case Rv32Encoding.JAL -> {
                int target = aligned(pc + Rv32Encoding.immJ(word));
                write(rd(word), next);
                next = target;
            }
            case Rv32Encoding.JALR -> {
                check(funct3(word) == 0, word);
                // La cible se lit avant d'écrire rd : les deux registres peuvent être le même.
                int target = aligned(registers[rs1(word)] + Rv32Encoding.immI(word) & ~1);
                write(rd(word), next);
                next = target;
            }
            case Rv32Encoding.BRANCH -> {
                if (taken(word)) {
                    next = aligned(pc + Rv32Encoding.immB(word));
                }
            }
            case Rv32Encoding.LOAD -> write(rd(word), load(bus, word));
            case Rv32Encoding.STORE -> store(bus, word);
            case Rv32Encoding.OP_IMM -> {
                int funct3 = funct3(word);
                boolean shift = funct3 == 0b001 || funct3 == 0b101;
                // Seuls les décalages ont un funct7 ; ailleurs, ces bits font partie de l'immédiat.
                int funct7 = shift ? funct7(word) : 0;
                write(rd(word), compute(word, funct7, registers[rs1(word)], Rv32Encoding.immI(word)));
            }
            case Rv32Encoding.OP ->
                    write(rd(word), compute(word, funct7(word), registers[rs1(word)], registers[rs2(word)]));
            case Rv32Encoding.MISC_MEM -> check(funct3(word) == 0, word); // FENCE : un seul cœur, rien à ordonner
            case Rv32Encoding.SYSTEM -> throw switch (word) {
                case Rv32Encoding.ECALL_WORD -> new CpuTrap(Cause.ECALL, 0);
                case Rv32Encoding.EBREAK_WORD -> new CpuTrap(Cause.EBREAK, 0);
                default -> illegal(word);
            };
            default -> throw illegal(word);
        }
        pc = next;
    }

    private void write(int register, int value) {
        if (register != 0) { // x0 est câblé à 0
            registers[register] = value;
        }
    }

    /** ALU. Java ne garde que les 5 bits de poids faible d'un décalage, exactement comme RV32I. */
    private static int compute(int word, int funct7, int a, int b) {
        int funct3 = funct3(word);
        if (funct7 == Rv32Encoding.FUNCT7_ALTERNATE) {
            return switch (funct3) {
                case 0b000 -> a - b;
                case 0b101 -> a >> b;
                default -> throw illegal(word);
            };
        }
        check(funct7 == 0, word);
        return switch (funct3) {
            case 0b000 -> a + b;
            case 0b001 -> a << b;
            case 0b010 -> a < b ? 1 : 0;
            case 0b011 -> Integer.compareUnsigned(a, b) < 0 ? 1 : 0;
            case 0b100 -> a ^ b;
            case 0b101 -> a >>> b;
            case 0b110 -> a | b;
            default -> a & b;
        };
    }

    private boolean taken(int word) {
        int a = registers[rs1(word)];
        int b = registers[rs2(word)];
        return switch (funct3(word)) {
            case 0b000 -> a == b;
            case 0b001 -> a != b;
            case 0b100 -> a < b;
            case 0b101 -> a >= b;
            case 0b110 -> Integer.compareUnsigned(a, b) < 0;
            case 0b111 -> Integer.compareUnsigned(a, b) >= 0;
            default -> throw illegal(word);
        };
    }

    private int load(CpuBus bus, int word) {
        int address = registers[rs1(word)] + Rv32Encoding.immI(word);
        int funct3 = funct3(word);
        check(funct3 <= 0b010 || funct3 == 0b100 || funct3 == 0b101, word);
        checkAccess(address, funct3 & 3, Cause.MISALIGNED_LOAD);
        // Le mot est lu en entier, puis l'octet ou le demi-mot voulu est ramené en bas.
        int value = bus.load(address & ~3) >>> 8 * (address & 3);
        return switch (funct3) {
            case 0b000 -> (byte) value;
            case 0b001 -> (short) value;
            case 0b100 -> value & 0xFF;
            case 0b101 -> value & 0xFFFF;
            default -> value;
        };
    }

    private void store(CpuBus bus, int word) {
        int address = registers[rs1(word)] + Rv32Encoding.immS(word);
        int funct3 = funct3(word);
        check(funct3 <= 0b010, word);
        checkAccess(address, funct3, Cause.MISALIGNED_STORE);
        int lane = address & 3;
        int byteEnable = (1 << (1 << funct3)) - 1 << lane; // 1, 3 ou 15, décalé jusqu'à l'octet visé
        bus.store(address & ~3, registers[rs2(word)] << 8 * lane, byteEnable);
    }

    /** @param log2Bytes 0 pour un octet, 1 pour un demi-mot, 2 pour un mot */
    private static void checkAccess(int address, int log2Bytes, Cause cause) {
        if ((address & (1 << log2Bytes) - 1) != 0) {
            throw new CpuTrap(cause, address);
        }
    }

    private static int aligned(int target) {
        checkAccess(target, 2, Cause.MISALIGNED_JUMP);
        return target;
    }

    private static void check(boolean legal, int word) {
        if (!legal) {
            throw illegal(word);
        }
    }

    private static CpuTrap illegal(int word) {
        return new CpuTrap(Cause.ILLEGAL_INSTRUCTION, word);
    }
}
