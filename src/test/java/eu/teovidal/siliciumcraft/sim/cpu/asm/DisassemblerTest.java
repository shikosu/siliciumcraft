package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DisassemblerTest {

    private static final int[] OPCODES = {Rv32Encoding.LUI, Rv32Encoding.AUIPC, Rv32Encoding.JAL,
        Rv32Encoding.JALR, Rv32Encoding.BRANCH, Rv32Encoding.LOAD, Rv32Encoding.STORE, Rv32Encoding.OP_IMM,
        Rv32Encoding.OP, Rv32Encoding.MISC_MEM, Rv32Encoding.SYSTEM};

    /** Mot quelconque, ou d'opcode légal avec des champs souvent nuls, pour atteindre les pseudo-instructions. */
    private static int randomWord(Random random) {
        int word = random.nextInt();
        if (random.nextInt(8) == 0) {
            return word;
        }
        word = word & ~0x7F | OPCODES[random.nextInt(OPCODES.length)];
        int[][] fields = {{7, 0x1F}, {15, 0x1F}, {20, 0x1F}, {25, 0x7F}};
        for (int[] field : fields) {
            int choice = random.nextInt(6);
            if (choice < 2) {
                word &= ~(field[1] << field[0]);
            } else if (choice == 2) {
                word = word & ~(field[1] << field[0]) | 1 << field[0];
            }
        }
        return word;
    }

    @Test
    @DisplayName("30 000 mots aléatoires : réassembler le texte redonne le mot")
    void roundTrips() {
        Random random = new Random(0x5111C1L);
        int instructions = 0;
        for (int batch = 0; batch < 30; batch++) {
            int[] words = new int[1000];
            StringBuilder source = new StringBuilder();
            for (int i = 0; i < words.length; i++) {
                words[i] = randomWord(random);
                String text = Disassembler.text(words[i], 4 * i);
                instructions += text.startsWith(".word") ? 0 : 1;
                source.append(text).append('\n');
            }
            AsmResult result = Assembler.assemble(source.toString());
            assertEquals(List.of(), result.errors());
            ByteBuffer image = ByteBuffer.wrap(result.image()).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(4 * words.length, image.capacity());
            for (int i = 0; i < words.length; i++) {
                int index = i;
                assertEquals(words[i], image.getInt(4 * i),
                        () -> Integer.toHexString(words[index]) + " : " + Disassembler.text(words[index], 4 * index));
            }
        }
        assertTrue(instructions > 10_000, instructions + " instructions reconnues");
    }

    @Test
    @DisplayName("Sauts aux adresses hautes")
    void roundTripsAtHighAddresses() {
        for (int word : new int[] {0x8000_006F, 0x7FFF_F06F, 0x8000_0063, 0x7E00_0FE3, 0x0000_0163}) {
            int pc = Assembler.MAX_IMAGE_BYTES - 8;
            AsmResult result = Assembler.assemble(".org " + pc + "\n" + Disassembler.text(word, pc));
            assertEquals(List.of(), result.errors());
            assertEquals(word, ByteBuffer.wrap(result.image()).order(ByteOrder.LITTLE_ENDIAN).getInt(pc));
        }
    }

    @Test
    void writesCommonPseudoInstructions() {
        assertEquals("nop", Disassembler.text(0x0000_0013, 0));
        assertEquals("li a0, -1", Disassembler.text(0xFFF0_0513, 0));
        assertEquals("mv a0, a1", Disassembler.text(0x0005_8513, 0));
        assertEquals("ret", Disassembler.text(0x0000_8067, 0));
        assertEquals("j 0x10", Disassembler.text(0x0100_006F, 0));
        assertEquals("beqz a0, 0x0", Disassembler.text(0xFE05_0EE3, 4));
        assertEquals("j 0xfffffffc", Disassembler.text(0xFFDF_F06F, 0));
        assertEquals("lw a0, -4(sp)", Disassembler.text(0xFFC1_2503, 0));
        assertEquals("fence", Disassembler.text(0x0FF0_000F, 0));
        assertEquals(".word 0x00000000", Disassembler.text(0, 0));
        assertEquals(".word 0xffffffff", Disassembler.text(-1, 0));
    }
}
