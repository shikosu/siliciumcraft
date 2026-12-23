package eu.teovidal.siliciumcraft.sim.cpu.asm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.teovidal.siliciumcraft.sim.cpu.CpuBus;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Core;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AssemblerExecutionTest {

    private static final int RAM_BYTES = 1024;
    private static final int TX = 0xF000_0010;

    @Test
    @DisplayName("Un programme assemblé affiche du texte et calcule fib(12)")
    void runsOnTheReferenceCore() {
        AsmResult result = Assembler.assemble("""
                        .equ TX, 0xF0000010
                        .equ RAM_END, 0x10000400
                start:  li   sp, RAM_END
                        la   s0, message      # recopie en ROM → terminal
                        li   s1, TX
                1:      lbu  t0, 0(s0)
                        beqz t0, 2f
                        sb   t0, 0(s1)
                        addi s0, s0, 1
                        j    1b
                2:      li   a0, 12
                        call fib
                        sw   a0, result, t0
                        lw   a1, result
                        ebreak

                fib:    li   t0, 2            // fib(n) récursif, pour exercer la pile
                        bltu a0, t0, 1f
                        addi sp, sp, -12
                        sw   ra, 0(sp)
                        sw   a0, 4(sp)
                        addi a0, a0, -1
                        call fib
                        sw   a0, 8(sp)
                        lw   a0, 4(sp)
                        addi a0, a0, -2
                        call fib
                        lw   t1, 8(sp)
                        add  a0, a0, t1
                        lw   ra, 0(sp)
                        addi sp, sp, 12
                1:      ret

                        .section .rodata
                message: .asciz "Salut\\n"
                        .bss
                result: .space 4
                """);
        assertEquals(List.of(), result.errors());

        ByteBuffer rom = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN).put(0, result.image());
        ByteBuffer ram = ByteBuffer.allocate(RAM_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        StringBuilder terminal = new StringBuilder();
        CpuBus bus = new CpuBus() {
            @Override
            public int fetch(int address) {
                return rom.getInt(address);
            }

            @Override
            public int load(int address) {
                return address >= Assembler.RAM_BASE ? ram.getInt(address - Assembler.RAM_BASE) : rom.getInt(address);
            }

            @Override
            public void store(int address, int value, int byteEnable) {
                if (address == TX) {
                    terminal.append((char) (value & 0xFF));
                    return;
                }
                for (int lane = 0; lane < 4; lane++) {
                    if ((byteEnable >> lane & 1) == 1) {
                        ram.put(address - Assembler.RAM_BASE + lane, (byte) (value >> 8 * lane));
                    }
                }
            }
        };
        Rv32Core core = new Rv32Core();
        CpuTrap.Cause stop = null;
        for (int i = 0; i < 100_000 && stop == null; i++) {
            try {
                core.step(bus);
            } catch (CpuTrap trap) {
                stop = trap.reason();
            }
        }
        assertEquals(CpuTrap.Cause.EBREAK, stop);
        assertEquals("Salut\n", terminal.toString());
        assertEquals(144, core.register(10));
        assertEquals(144, core.register(11));
    }
}
