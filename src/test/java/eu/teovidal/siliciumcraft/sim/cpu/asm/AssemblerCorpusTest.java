package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Référence : llvm-mc (tools/riscv/build_asm_corpus.sh), comparé octet par octet. */
class AssemblerCorpusTest {

    private static byte[] resource(String name) throws IOException {
        try (InputStream stream = AssemblerCorpusTest.class.getResourceAsStream("/riscv/asm/" + name)) {
            return stream.readAllBytes();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"instructions", "pseudo", "directives", "branches", "li", "random", "rodata"})
    @DisplayName("Mêmes octets que llvm-mc")
    void matchesLlvmMc(String name) throws IOException {
        AsmResult result = Assembler.assemble(new String(resource(name + ".s"), StandardCharsets.UTF_8));
        assertEquals(List.of(), result.errors());
        assertArrayEquals(resource(name + ".bin"), result.image());
    }
}
