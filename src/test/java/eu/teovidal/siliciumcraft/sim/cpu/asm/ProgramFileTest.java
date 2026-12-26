package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException.Reason.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ELF fabriqués à la main : un segment de code à l'adresse 0, un de données initialisées, une .bss. */
class ProgramFileTest {

    private static final int HEADER = 52;
    private static final int PHDR = 32;
    private static final int CODE = HEADER + 3 * PHDR;
    private static final int DATA = CODE + 8;
    private static final int FIRST = HEADER;
    private static final int SECOND = HEADER + PHDR;

    private static ByteBuffer elf() {
        ByteBuffer elf = ByteBuffer.allocate(DATA + 2).order(ByteOrder.LITTLE_ENDIAN);
        elf.put(0, new byte[] {0x7F, 'E', 'L', 'F', 1, 1, 1});
        elf.putShort(16, (short) 2).putShort(18, (short) 243).putInt(20, 1);
        elf.putInt(28, HEADER).putShort(40, (short) HEADER).putShort(42, (short) PHDR).putShort(44, (short) 3);
        segment(elf, FIRST, CODE, 0, 0, 8, 8);
        // .data : adresse virtuelle en RAM, adresse physique (de chargement) en ROM.
        segment(elf, SECOND, DATA, 0x1000_0000, 8, 2, 16);
        segment(elf, SECOND + PHDR, 0, 0x1000_0010, 0x1000_0010, 0, 256);
        elf.putInt(CODE, 0x0000_0013).putInt(CODE + 4, 0x0010_0073).put(DATA, (byte) 5).put(DATA + 1, (byte) 6);
        return elf;
    }

    private static void segment(ByteBuffer elf, int at, int offset, int virtual, int physical, int file, int memory) {
        elf.putInt(at, 1).putInt(at + 4, offset).putInt(at + 8, virtual).putInt(at + 12, physical)
                .putInt(at + 16, file).putInt(at + 20, memory);
    }

    private static ProgramFileException.Reason refusal(byte[] file) {
        return assertThrows(ProgramFileException.class, () -> ProgramFile.read(file)).reason();
    }

    private static ProgramFileException.Reason refusal(Consumer<ByteBuffer> damage) {
        ByteBuffer elf = elf();
        damage.accept(elf);
        return refusal(elf.array());
    }

    @Test
    @DisplayName("Segments placés à leur adresse physique, image complétée à un mot")
    void loadsAnExecutable() throws ProgramFileException {
        ProgramFile program = ProgramFile.read(elf().array());
        assertEquals(ProgramFile.Format.ELF32, program.format());
        assertArrayEquals(new byte[] {0x13, 0, 0, 0, 0x73, 0, 0x10, 0, 5, 6, 0, 0}, program.image());
    }

    @Test
    void refusesWithAReason() {
        assertEquals(NOT_32_BIT, refusal(e -> e.put(4, (byte) 2)));
        assertEquals(NOT_LITTLE_ENDIAN, refusal(e -> e.put(5, (byte) 2)));
        assertEquals(BAD_HEADER, refusal(e -> e.put(6, (byte) 0)));
        assertEquals(NOT_RISCV, refusal(e -> e.putShort(18, (short) 62)));
        assertEquals(NOT_EXECUTABLE, refusal(e -> e.putShort(16, (short) 1)));
        assertEquals(NOT_EXECUTABLE, refusal(e -> e.putShort(16, (short) 3)));
        assertEquals(COMPRESSED, refusal(e -> e.putInt(36, 0x1)));
        assertEquals(FLOATING_POINT, refusal(e -> e.putInt(36, 0x4)));
        assertEquals(ENTRY_NOT_ZERO, refusal(e -> e.putInt(24, 0x10074)));
        assertEquals(SEGMENT_OUTSIDE_ROM, refusal(e -> e.putInt(SECOND + 12, 0x1000_0000)));
        assertEquals(SEGMENT_OUTSIDE_ROM, refusal(e -> e.putInt(SECOND + 12, -1)));
        assertEquals(TOO_LARGE, refusal(e -> e.putInt(SECOND + 12, Assembler.MAX_IMAGE_BYTES - 1)));
        assertEquals(OVERLAPPING_SEGMENTS, refusal(e -> e.putInt(SECOND + 12, 4)));
    }

    @Test
    @DisplayName("En-têtes tronqués ou débordants, lus sans signe")
    void refusesOverflowingHeaders() {
        assertEquals(TRUNCATED, refusal(Arrays.copyOf(elf().array(), 40)));
        assertEquals(TRUNCATED, refusal(Arrays.copyOf(elf().array(), CODE - 1)));
        assertEquals(TRUNCATED, refusal(e -> e.putInt(28, -16)));
        assertEquals(TRUNCATED, refusal(e -> e.putInt(FIRST + 4, -4)));
        assertEquals(TRUNCATED, refusal(e -> e.putInt(FIRST + 4, Integer.MAX_VALUE)));
        assertEquals(BAD_HEADER, refusal(e -> e.putInt(FIRST + 16, -1)));
        assertEquals(TRUNCATED, refusal(e -> e.putInt(FIRST + 16, -1).putInt(FIRST + 20, -1)));
        assertEquals(BAD_HEADER, refusal(e -> e.putShort(44, (short) -1)));
        assertEquals(BAD_HEADER, refusal(e -> e.putShort(42, (short) 8)));
        assertEquals(NOTHING_TO_LOAD, refusal(e -> e.putShort(44, (short) 0)));
        assertEquals(NOTHING_TO_LOAD, refusal(e -> e.putInt(FIRST, 0).putInt(SECOND, 0)));
        assertEquals(TOO_LARGE, refusal(Arrays.copyOf(elf().array(), ProgramFile.MAX_ELF_BYTES + 1)));
    }

    @Test
    void survivesCorruptedFiles() {
        Random random = new Random(11);
        for (int n = 0; n < 20_000; n++) {
            byte[] file = elf().array();
            for (int i = random.nextInt(8); i >= 0; i--) {
                file[4 + random.nextInt(file.length - 4)] = (byte) (random.nextBoolean() ? 0xFF : random.nextInt());
            }
            try {
                ProgramFile.read(file);
            } catch (ProgramFileException expected) {
                // Refus typé : c'est le seul échec permis.
            }
        }
    }

    @Test
    void readsARawBinary() throws ProgramFileException {
        ProgramFile program = ProgramFile.read(new byte[] {0x73, 0, 0x10, 0, 1});
        assertEquals(ProgramFile.Format.RAW, program.format());
        assertArrayEquals(new byte[] {0x73, 0, 0x10, 0, 1, 0, 0, 0}, program.image());
        assertEquals(Assembler.MAX_IMAGE_BYTES,
                ProgramFile.read(new byte[Assembler.MAX_IMAGE_BYTES]).image().length);
        assertEquals(TOO_LARGE, refusal(new byte[Assembler.MAX_IMAGE_BYTES + 1]));
        assertEquals(EMPTY, refusal(new byte[0]));
    }
}
