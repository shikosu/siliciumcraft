package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError.Code.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AssemblerErrorTest {

    private static Arguments at(String source, int line, int column, AsmError.Code code) {
        return Arguments.of(source, line, column, code);
    }

    static List<Arguments> faults() {
        return List.of(
                at("nop\n  adx a0, a1", 2, 3, UNKNOWN_INSTRUCTION),
                at("add a0, a1, 5", 1, 13, EXPECTED_REGISTER),
                at("add a0 a1, a2", 1, 8, EXPECTED_COMMA),
                at("li a0, t0", 1, 8, UNEXPECTED_REGISTER),
                at("li a0, 1 2", 1, 10, EXPECTED_END),
                at("li a0, (1", 1, 10, EXPECTED_PARENTHESIS),
                at("li a0, ", 1, 8, EXPECTED_EXPRESSION),
                at("addi a0, a0, 2048", 1, 14, IMMEDIATE_OUT_OF_RANGE),
                at("slli a0, a0, 32", 1, 14, IMMEDIATE_OUT_OF_RANGE),
                at("lui a0, -1", 1, 9, IMMEDIATE_OUT_OF_RANGE),
                at("lw a0, 0x800(a1)", 1, 8, IMMEDIATE_OUT_OF_RANGE),
                at("li a0, 0x100000000", 1, 8, VALUE_OUT_OF_RANGE),
                at(".byte 1, 256", 1, 10, VALUE_OUT_OF_RANGE),
                at("j nowhere", 1, 3, UNDEFINED_SYMBOL),
                at("j 1f", 1, 3, UNDEFINED_SYMBOL),
                at("a: nop\na: nop", 2, 1, DUPLICATE_SYMBOL),
                at(".equ a, b\n.equ b, a\n.word a", 1, 9, CIRCULAR_SYMBOL),
                at(".equ a, a + 1", 1, 9, CIRCULAR_SYMBOL),
                at(".word 1 / (2 - 2)", 1, 9, DIVISION_BY_ZERO),
                at("li a0, 1 % 0", 1, 10, DIVISION_BY_ZERO),
                at("jal 0x100000", 1, 5, TARGET_OUT_OF_RANGE),
                at("beq a0, a1, 3", 1, 13, ODD_TARGET),
                at(".byte 1\nnop", 2, 1, MISALIGNED_INSTRUCTION),
                at(".data\nx: .word 1\n.text\nla a0, x", 1, 1, DATA_SECTION),
                at(".section .data.rel", 1, 10, DATA_SECTION),
                at(".section .init", 1, 10, UNKNOWN_SECTION),
                at(".cfi_startproc", 1, 1, UNKNOWN_DIRECTIVE),
                at(".option rvc", 1, 9, UNSUPPORTED_OPTION),
                at(".bss\n.word 5", 2, 1, DATA_IN_BSS),
                at(".bss\nnop", 2, 1, DATA_IN_BSS),
                at(".space 4000000000", 1, 1, IMAGE_TOO_LARGE),
                at(".space -1", 1, 1, VALUE_OUT_OF_RANGE),
                at(".space 0x7fffffffffffffff\nnop", 1, 1, IMAGE_TOO_LARGE),
                at(".space 1048573\n.byte 1,2,3,4", 2, 1, IMAGE_TOO_LARGE),
                at(".bss\n.space 0x10000001", 2, 1, IMAGE_TOO_LARGE),
                at(".space 1048576\n.rodata\n.byte 1", 1, 1, IMAGE_TOO_LARGE),
                at(".org 8\n.org 4", 2, 1, ORG_BACKWARDS),
                at(".space later\n.equ later, 4", 1, 8, NOT_CONSTANT),
                at(".align 40", 1, 1, INVALID_ALIGNMENT),
                at(".balign 3", 1, 1, INVALID_ALIGNMENT),
                at("lui a0, %lo(4)", 1, 9, INVALID_RELOCATION),
                at("x: addi a0, a0, %pcrel_lo(x)", 1, 27, INVALID_RELOCATION),
                at("fence wr, r", 1, 7, INVALID_FENCE_SET),
                at(".ascii 5", 1, 8, EXPECTED_STRING),
                at(".ascii \"abc", 1, 8, UNTERMINATED_STRING),
                at(".ascii \"a\\qb\"", 1, 10, INVALID_ESCAPE),
                at("li a0, 09", 1, 8, INVALID_NUMBER),
                at("nop /* sans fin", 1, 5, UNTERMINATED_COMMENT),
                at("nop\n@", 2, 1, UNEXPECTED_CHARACTER),
                at("/* a\n b */ bad", 2, 7, UNKNOWN_INSTRUCTION),
                at("li a0, " + "(".repeat(300) + "1", 1, 264, EXPRESSION_TOO_DEEP),
                at("li a0, " + "-".repeat(300) + "1", 1, 264, EXPRESSION_TOO_DEEP),
                at(".word 1" + "+1".repeat(300), 1, 518, EXPRESSION_TOO_DEEP));
    }

    @ParameterizedTest
    @MethodSource("faults")
    @DisplayName("Première erreur : code, ligne et colonne")
    void reportsThePosition(String source, int line, int column, AsmError.Code code) {
        AsmResult result = Assembler.assemble(source);
        AsmError first = result.errors().get(0);
        assertEquals(code, first.code(), result.errors().toString());
        assertEquals(line, first.line(), result.errors().toString());
        assertEquals(column, first.column(), result.errors().toString());
        assertEquals(0, result.image().length);
        assertEquals(Map.of(), result.symbols());
    }

    @Test
    @DisplayName(".data ne provoque qu'une erreur")
    void dataSectionDoesNotCascade() {
        assertEquals(1, Assembler.assemble(".data\nx: .word 1\n.text\nla a0, x\nlw a1, x").errors().size());
    }

    @Test
    void capsAndSortsErrors() {
        AsmResult result = Assembler.assemble("j nowhere\n" + "bad\n".repeat(200));
        assertEquals(Assembler.MAX_ERRORS, result.errors().size());
        assertEquals(1, result.errors().get(0).line());
        assertEquals(50, result.errors().get(49).line());
    }

    @Test
    void limitsTheSourceInUtf8Bytes() {
        assertEquals(List.of(), Assembler.assemble("#" + "a".repeat(Assembler.MAX_SOURCE_BYTES - 1)).errors());
        assertEquals(SOURCE_TOO_LARGE, Assembler.assemble("#" + "é".repeat(40_000)).errors().get(0).code());
    }

    @Test
    @DisplayName("Entrées hostiles : ni exception, ni boucle, ni allocation énorme")
    void survivesHostileSources() {
        StringBuilder chain = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            chain.append(".equ s").append(i).append(", s").append(i + 1).append("+s").append(i + 1).append('\n');
        }
        chain.append(".equ s2000, 1\nli a0, s0\n.space s0\n");
        StringBuilder backward = new StringBuilder(".equ b0, 1\n");
        for (int i = 1; i < 2000; i++) {
            backward.append(".equ b").append(i).append(", b").append(i - 1).append("+b").append(i - 1).append('\n');
        }
        // Branchements en cascade : chacun n'est repoussé hors de portée que par l'allongement du suivant.
        StringBuilder cascade = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            cascade.append("beq a0, a1, t").append(i).append('\n');
            if (i > 0) {
                cascade.append(".space 4080\nt").append(i - 1).append(": nop\n");
            }
        }
        cascade.append(".space 4096\nt99: nop\n");
        List<String> sources = List.of(chain.toString(), backward.toString(), cascade.toString(),
                ".bss\n.space 0x10000000\n.align 16\n.text\nnop", ".org 0x100000\nnop", ".org -1",
                ".align 16\n".repeat(5000), ".space 1000000\n" + ".balign 65536\n".repeat(2000),
                "1:".repeat(30_000), "(".repeat(60_000), "j . + 0x7fffffffffff");
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> sources.forEach(Assembler::assemble));
        assertEquals(List.of(), Assembler.assemble(backward.toString()).errors());
    }

    @Test
    void survivesRandomSources() {
        String[] pieces = {"li", "la", "lw", "beq", "j", "call", "jalr", ".word", ".space", ".org", ".equ", ".align",
            ".bss", ".rodata", ".text", ".ascii", ".byte", " ", " ", " ", "\n", ",", "(", ")", ":", "a0", "x", "1",
            "1f", "0x", "+", "-", "*", "/", "%", "%hi", "%pcrel_lo", "<<", "\"", "'", "\\", "#", "/*", "*/", ".",
            "é", "😀", ";", "4096", "-1", "0xffffffff"};
        Random random = new Random(7);
        assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
            for (int n = 0; n < 20_000; n++) {
                StringBuilder source = new StringBuilder();
                for (int i = random.nextInt(60); i > 0; i--) {
                    source.append(pieces[random.nextInt(pieces.length)]);
                    if (random.nextBoolean()) {
                        source.append(' ');
                    }
                }
                Assembler.assemble(source.toString());
            }
        });
    }

    @Test
    void placesSectionsAndSymbols() {
        AsmResult result = Assembler.assemble("""
                .bss
                counter: .space 4
                buffer: .space 64
                .section .rodata.str1.4, "aMS", @progbits, 1
                message: .asciz "A"
                .section .text.startup
                start: nop
                .equ length, buffer - counter
                .word message
                """);
        assertEquals(List.of(), result.errors());
        assertEquals(Map.of("counter", 0x1000_0000, "buffer", 0x1000_0004, "message", 8, "start", 0, "length", 4),
                result.symbols());
        assertArrayEquals(new byte[] {0x13, 0, 0, 0, 8, 0, 0, 0, 'A', 0}, result.image());
    }

    @Test
    void acceptsAnEmptySource() {
        AsmResult result = Assembler.assemble("");
        assertEquals(List.of(), result.errors());
        assertEquals(0, result.image().length);
    }

    @Test
    @DisplayName("Un compteur .set incrémenté 1 000 fois sert à placer la suite, comme avec llvm-mc")
    void countsWithSet() {
        AsmResult result = Assembler.assemble(".set i, 0\n" + ".set i, i + 1\n".repeat(1_000) + ".space i\n");
        assertEquals(List.of(), result.errors());
        assertEquals(1_000, result.image().length);
    }
}
