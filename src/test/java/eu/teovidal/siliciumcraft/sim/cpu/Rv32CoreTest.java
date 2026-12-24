package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Références : la suite officielle rv32ui, et qemu-riscv32 pour un programme aléatoire. */
class Rv32CoreTest {

    private static final int MEMORY_BYTES = 64 * 1024;
    private static final int A0 = 10;

    /** @return l'arrêt qui a mis fin au programme */
    private static CpuTrap run(Rv32Core core, CpuBus bus, int maxSteps) {
        for (int i = 0; i < maxSteps; i++) {
            try {
                core.step(bus);
            } catch (CpuTrap trap) {
                return trap;
            }
        }
        throw new AssertionError("pas de fin après " + maxSteps + " instructions, pc = " + core.pc());
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream stream = Rv32CoreTest.class.getResourceAsStream(path)) {
            return stream.readAllBytes();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"add", "addi", "and", "andi", "auipc", "beq", "bge", "bgeu", "blt", "bltu", "bne",
        "fence", "jal", "jalr", "lb", "lbu", "ld_st", "lh", "lhu", "lui", "lw", "or", "ori", "sb", "sh", "simple",
        "sll", "slli", "slt", "slti", "sltiu", "sltu", "sra", "srai", "srl", "srli", "st_ld", "sub", "sw", "xor",
        "xori"})
    @DisplayName("Suite officielle rv32ui")
    void passesTheOfficialSuite(String name) throws IOException {
        Rv32Core core = new Rv32Core();
        CpuTrap end = run(core, new FlatMemory(resource("/data/siliciumcraft/rv32ui/" + name + ".bin"),
                MEMORY_BYTES), 10_000);
        assertEquals(Cause.ECALL, end.reason());
        assertEquals(0, core.register(A0), "numéro du cas en échec");
    }

    @Test
    @DisplayName("6000 instructions aléatoires : mêmes registres que qemu-riscv32")
    void agreesWithQemu() throws IOException {
        Rv32Core core = new Rv32Core();
        FlatMemory memory = new FlatMemory(resource("/riscv/random.bin"), MEMORY_BYTES);
        int[] expected = new int[31];
        ByteBuffer.wrap(resource("/riscv/random.regs")).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(expected);
        assertEquals(Cause.ECALL, run(core, memory, 10_000).reason());
        // Le premier ecall écrit les registres : le programme les a déjà rangés après ses 1024 octets de données.
        int saved = core.register(31) + 1024;
        int[] actual = new int[31];
        Arrays.setAll(actual, index -> memory.load(saved + 4 * index));
        assertArrayEquals(expected, actual);
    }

    private static void assertStops(Cause cause, int value, int... words) {
        Rv32Core core = new Rv32Core();
        FlatMemory memory = FlatMemory.of(words);
        for (int i = 1; i < words.length; i++) {
            core.step(memory);
        }
        int[] before = core.registers();
        int pc = core.pc();
        CpuTrap trap = assertThrows(CpuTrap.class, () -> core.step(memory));
        assertEquals(cause, trap.reason());
        assertEquals(value, trap.value());
        assertEquals(pc, core.pc(), "pc");
        assertArrayEquals(before, core.registers(), "registres");
    }

    @Test
    @DisplayName("Arrêts : la cause est exacte et l'instruction fautive n'a aucun effet")
    void trapsLeaveTheStateUntouched() {
        assertStops(Cause.ECALL, 0, 0x0000_0073);
        assertStops(Cause.EBREAK, 0, 0x0010_0073);
        assertStops(Cause.ILLEGAL_INSTRUCTION, 0, 0);
        assertStops(Cause.ILLEGAL_INSTRUCTION, 0x0220_81B3, 0x0220_81B3); // mul x3,x1,x2 : extension M
        assertStops(Cause.ILLEGAL_INSTRUCTION, 0x0000_100F, 0x0000_100F); // fence.i
        assertStops(Cause.ILLEGAL_INSTRUCTION, 0xC000_2573, 0xC000_2573); // rdcycle a0 : CSR
        assertStops(Cause.ILLEGAL_INSTRUCTION, 0x4020_9093, 0x4020_9093); // slli avec le bit 30 à 1
        assertStops(Cause.MISALIGNED_JUMP, 2, 0x0020_00EF);               // jal ra,+2
        assertStops(Cause.MISALIGNED_LOAD, 1, 0x0010_2083);               // lw x1,1(x0)
        assertStops(Cause.MISALIGNED_STORE, 1, 0x0000_10A3);              // sh x0,1(x0)
        assertStops(Cause.LOAD_FAULT, 0xFFFF_FFFC, 0xFFC0_2083);          // lw x1,-4(x0)
        assertStops(Cause.STORE_FAULT, 0x8000_0000, 0x8000_00B7, 0x0000_A023); // lui x1 ; sw x0,0(x1)
    }

    @Test
    @DisplayName("Reprise : même état, x0 toujours nul")
    void restores() {
        Rv32Core core = new Rv32Core();
        int[] saved = new int[Rv32Core.REGISTER_COUNT];
        Arrays.setAll(saved, index -> index + 7);
        core.restore(0x40, saved);
        assertEquals(0x40, core.pc());
        assertEquals(0, core.register(0));
        assertEquals(38, core.register(31));
        assertThrows(IllegalArgumentException.class, () -> core.restore(0, new int[31]));
    }
}
