package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.Computer.Control;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DebuggerTest {

    private static final int PLENTY = 10_000_000;
    private static final long TICK_PS = 50_000_000_000L;
    private static final int S0 = 8;

    private static final AsmResult PROGRAM = Assembler.assemble("""
            .equ TOP, 0x10001000
            _start:
                li sp, TOP
                li a0, 3
                call fact
                mv s0, a0
                li t0, 0x10000000
            poll:
                lw t1, 0(t0)
                beqz t1, poll
                ebreak
            fact:                    # somme récursive de a0 à 1
                addi sp, sp, -16
                sw ra, 0(sp)
                sw a0, 4(sp)
                addi a0, a0, -1
                beqz a0, leaf
                call fact
            after:
                lw t2, 4(sp)
                add a0, a0, t2
                j done
            leaf:
                li a0, 1
            done:
                lw ra, 0(sp)
                addi sp, sp, 16
                ret
            """);

    private static int label(String name) {
        return PROGRAM.labels().get(name);
    }

    private static Computer computer() {
        assertEquals(List.of(), PROGRAM.errors());
        return new Computer(new ComputerSpec(Programs.CPU, RomImage.of(PROGRAM.image()), 4096,
                2 * Ram.PAGE_BYTES, 0, 0, true));
    }

    private static void run(Computer computer) {
        computer.run(TICK_PS, PLENTY);
    }

    @Test
    @DisplayName("Un point d'arrêt arrête avant l'instruction, à chaque passage")
    void breakpointStopsBeforeTheInstruction() {
        Computer computer = computer();
        computer.toggleBreakpoint(label("fact"));
        for (int call = 3; call >= 1; call--) {
            run(computer);
            assertEquals(Optional.of(Cause.BREAKPOINT), computer.stop());
            assertEquals(label("fact"), computer.pc());
            assertEquals(call, computer.register(10));
            computer.control(Control.RUN);
        }
        run(computer);
        assertEquals(Optional.empty(), computer.stop());
        assertEquals(6, computer.register(S0));
    }

    @Test
    @DisplayName("Depuis un point d'arrêt, un pas exécute l'instruction et la pose reste")
    void stepLeavesABreakpoint() {
        Computer computer = computer();
        computer.toggleBreakpoint(label("fact"));
        run(computer);
        computer.control(Control.STEP);
        run(computer);
        assertEquals(label("fact") + 4, computer.pc());
        assertTrue(computer.paused());
        assertEquals(Optional.empty(), computer.stop());
        assertEquals(List.of(label("fact")), computer.breakpoints());
    }

    @Test
    @DisplayName("Passer l'appel s'arrête au retour du bon niveau, même en récursion")
    void stepOverAWholeRecursiveCall() {
        Computer computer = computer();
        computer.toggleBreakpoint(label("after") - 4); // le premier « call fact » interne
        run(computer);
        int sp = computer.register(2);
        computer.control(Control.STEP_OVER);
        // Le point d'arrêt posé sur l'appel est repassé par les appels plus profonds : on le retire.
        computer.toggleBreakpoint(label("after") - 4);
        run(computer);
        assertEquals(label("after"), computer.pc());
        assertEquals(sp, computer.register(2));
        assertTrue(computer.paused());
        assertEquals(Optional.empty(), computer.stop());
        computer.control(Control.STEP_OVER); // « lw » : un simple pas
        run(computer);
        assertEquals(label("after") + 4, computer.pc());
    }

    @Test
    @DisplayName("Le saut des boucles d'attente n'enjambe pas un point d'arrêt")
    void idleLoopsDoNotSkipBreakpoints() {
        Computer computer = computer();
        run(computer); // tourne dans « poll »
        assertTrue(computer.pc() == label("poll") || computer.pc() == label("poll") + 4);
        computer.toggleBreakpoint(label("poll") + 4);
        for (int i = 0; i < 3; i++) {
            run(computer);
            assertEquals(Optional.of(Cause.BREAKPOINT), computer.stop());
            assertEquals(label("poll") + 4, computer.pc());
            computer.control(Control.RUN);
        }
        computer.toggleBreakpoint(label("poll") + 4);
        Computer.Run idle = computer.run(TICK_PS, PLENTY);
        assertTrue(idle.instructions() < 100, "la boucle d'attente est de nouveau sautée");
    }

    @Test
    @DisplayName("Avec un point d'arrêt jamais atteint, le résultat est exactement le même")
    void watchingChangesNothing() {
        Computer plain = computer();
        Computer watched = computer();
        watched.toggleBreakpoint(0x0000_0800);
        for (long duration : new long[] {700_000, TICK_PS, 12_345_678}) {
            plain.run(duration, PLENTY);
            watched.run(duration, PLENTY);
            assertEquals(plain.pc(), watched.pc());
            assertEquals(plain.save().cyclesQ8(), watched.save().cyclesQ8());
            assertEquals(plain.save().registers(), watched.save().registers());
        }
    }

    @Test
    @DisplayName("Quatre points d'arrêt au plus ; sauvegarde et rechargement les gardent")
    void breakpointsAreBoundedAndSaved() {
        Computer computer = computer();
        for (int address = 0; address <= 16; address += 4) {
            computer.toggleBreakpoint(address + 1);
        }
        assertEquals(List.of(0, 4, 8, 12), computer.breakpoints());
        computer.toggleBreakpoint(4);
        assertEquals(List.of(0, 8, 12), computer.breakpoints());
        ComputerState state = computer.save();
        assertEquals(List.of(0, 8, 12), new Computer(computer.spec(), state).breakpoints());
    }

    @Test
    @DisplayName("La vue suit pc, s'arrête où la mémoire finit et lit la RAM sans rien changer")
    void debugViewIsBounded() {
        Computer computer = computer();
        DebugView start = computer.debugView(OptionalInt.empty(), MemoryMap.RAM + 7);
        assertEquals(0, start.codeStart());
        assertEquals(DebugView.CODE_WORDS, start.code().size());
        assertEquals(MemoryMap.RAM, start.memoryStart());
        assertEquals(DebugView.MEMORY_BYTES, start.memory().length);
        assertEquals(0, computer.debugView(OptionalInt.of(4096), 0x2000_0000).code().size());
        assertEquals(0, computer.debugView(OptionalInt.empty(), 0x2000_0000).memory().length);
        assertEquals(32, computer.debugView(OptionalInt.empty(), MemoryMap.RAM + 2 * Ram.PAGE_BYTES - 32)
                .memory().length);
        assertEquals(0, computer.debugView(OptionalInt.empty(), MemoryMap.DEVICES).memory().length);
    }

    @Test
    @DisplayName("Les étiquettes seules, sans les constantes, survivent à l'encodage")
    void symbolTableRoundTrip() {
        SymbolTable table = SymbolTable.of(PROGRAM.labels());
        assertTrue(table.nameAt(0x10001000).isEmpty());
        assertEquals(Optional.of("fact"), table.nameAt(label("fact")));
        assertEquals(OptionalInt.of(label("leaf")), table.addressOf("leaf"));
        assertEquals(Optional.of(table), SymbolTable.decode(table.encode()));
        byte[] encoded = table.encode();
        for (int length = 0; length < encoded.length; length++) {
            assertEquals(Optional.empty(), SymbolTable.decode(java.util.Arrays.copyOf(encoded, length)));
        }
        assertEquals(31, new SymbolTable.Entry(0, "x".repeat(99)).name().length());
    }

    /** nop ; ebreak ; li s0, 7 ; boucle */
    private static final ComputerSpec AROUND_EBREAK = Programs.computer(
            Programs.addi(0, 0, 0), Rv32Encoding.EBREAK_WORD, Programs.addi(S0, 0, 7), Programs.beq(0, 0, 0));

    @Test
    @DisplayName("Un point d'arrêt juste après un EBREAK n'est pas manqué")
    void breakpointRightAfterAnEbreak() {
        Computer computer = new Computer(AROUND_EBREAK);
        computer.toggleBreakpoint(8);
        computer.control(Control.STEP);
        run(computer); // en pause devant l'ebreak
        assertEquals(4, computer.pc());
        computer.control(Control.RUN);
        run(computer);
        assertEquals(Optional.of(Cause.EBREAK), computer.stop());
        computer.control(Control.RUN);
        run(computer);
        assertEquals(Optional.of(Cause.BREAKPOINT), computer.stop());
        assertEquals(8, computer.pc());
        assertEquals(0, computer.register(S0));
    }

    @Test
    @DisplayName("Un point d'arrêt posé sur un EBREAK ne fait pas manquer le suivant")
    void breakpointOnAnEbreak() {
        Computer computer = new Computer(AROUND_EBREAK);
        computer.toggleBreakpoint(4);
        computer.toggleBreakpoint(8);
        run(computer);
        assertEquals(4, computer.pc());
        computer.control(Control.RUN);
        run(computer);
        assertEquals(Optional.of(Cause.EBREAK), computer.stop());
        computer.control(Control.RUN);
        run(computer);
        assertEquals(Optional.of(Cause.BREAKPOINT), computer.stop());
        assertEquals(8, computer.pc());
    }

    @Test
    @DisplayName("La molette s'arrête au début de la zone et remonte toujours à l'adresse 0")
    void scrollingStopsAtTheStartOfTheRegion() {
        assertEquals(0, DebugView.scrolled(8, -16));
        assertEquals(0, DebugView.scrolled(0, -16));
        assertEquals(24, DebugView.scrolled(8, 16));
        assertEquals(MemoryMap.RAM, DebugView.scrolled(MemoryMap.RAM + 8, -64));
        assertEquals(MemoryMap.RAM + 16, DebugView.scrolled(MemoryMap.RAM + 80, -64));
        assertEquals(MemoryMap.DEVICES, DebugView.scrolled(MemoryMap.DEVICES, -16));
        assertEquals(DebugView.CODE_WORDS, computer()
                .debugView(OptionalInt.of(DebugView.scrolled(8, -16)), MemoryMap.RAM).code().size());
    }

    @Test
    @DisplayName("Passer un appel par t0 qui réserve de la pile (façon __riscv_save) rend la main")
    void stepOverACallThroughT0() {
        AsmResult program = Assembler.assemble("""
                    li sp, 0x10001000
                    jal t0, save
                    li s0, 1
                end:
                    j end
                save:
                    addi sp, sp, -16
                    jr t0
                """);
        assertEquals(List.of(), program.errors());
        Computer computer = new Computer(new ComputerSpec(Programs.CPU, RomImage.of(program.image()), 4096,
                2 * Ram.PAGE_BYTES, 0, 0, true));
        int call = program.labels().get("end") - 8;
        computer.toggleBreakpoint(call);
        run(computer);
        assertEquals(call, computer.pc());
        computer.control(Control.STEP_OVER);
        run(computer);
        assertTrue(computer.paused());
        assertEquals(call + 4, computer.pc());
        assertEquals(0, computer.register(S0));
    }
}
