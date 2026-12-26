package eu.teovidal.siliciumcraft.sim.cpu;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Petits programmes écrits à la main, et matériel pour les exécuter. */
public final class Programs {

    public static final int T0 = 5;
    public static final int T1 = 6;
    public static final int T2 = 7;
    public static final int A0 = 10;
    public static final int S0 = 8;

    /** 10 MHz, un cycle par instruction, 1 nJ par cycle, 0,1 W au repos. */
    public static final CpuSpec CPU = new CpuSpec("TEST", new CpuTiming(95_238, CpuTiming.NONE, CpuTiming.NONE,
            CpuTiming.NONE), CycleCosts.uniform(1), 1.0e-9, 0.1);

    private Programs() {
    }

    public static ComputerSpec computer(int... program) {
        return new ComputerSpec(CPU, RomImage.of(bytes(program)), 4096, 2 * Ram.PAGE_BYTES, 0, 0, true);
    }

    static byte[] bytes(int... words) {
        ByteBuffer buffer = ByteBuffer.allocate(4 * words.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.asIntBuffer().put(words);
        return buffer.array();
    }

    public static int lui(int rd, int address) {
        return address & 0xFFFF_F000 | rd << 7 | Rv32Encoding.LUI;
    }

    public static int addi(int rd, int rs1, int immediate) {
        return immediate << 20 | rs1 << 15 | rd << 7 | Rv32Encoding.OP_IMM;
    }

    public static int andi(int rd, int rs1, int immediate) {
        return immediate << 20 | rs1 << 15 | 7 << 12 | rd << 7 | Rv32Encoding.OP_IMM;
    }

    public static int lw(int rd, int offset, int rs1) {
        return offset << 20 | rs1 << 15 | 2 << 12 | rd << 7 | Rv32Encoding.LOAD;
    }

    public static int sw(int rs2, int offset, int rs1) {
        return offset >> 5 << 25 | rs2 << 20 | rs1 << 15 | 2 << 12 | (offset & 31) << 7 | Rv32Encoding.STORE;
    }

    /** @param words nombre d'instructions à sauter, négatif vers l'arrière */
    public static int beq(int rs1, int rs2, int words) {
        return branch(0, rs1, rs2, words);
    }

    public static int bne(int rs1, int rs2, int words) {
        return branch(1, rs1, rs2, words);
    }

    private static int branch(int funct3, int rs1, int rs2, int words) {
        int offset = 4 * words;
        return (offset >> 12 & 1) << 31 | (offset >> 5 & 0x3F) << 25 | rs2 << 20 | rs1 << 15 | funct3 << 12
                | (offset >> 1 & 15) << 8 | (offset >> 11 & 1) << 7 | Rv32Encoding.BRANCH;
    }

    public static int ecall() {
        return Rv32Encoding.ECALL_WORD;
    }
}
