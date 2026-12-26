package eu.teovidal.siliciumcraft.sim.cpu;

import static eu.teovidal.siliciumcraft.sim.cpu.Programs.A0;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.S0;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T0;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T1;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.T2;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.addi;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.andi;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.beq;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.bne;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.computer;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.ecall;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.lui;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.lw;
import static eu.teovidal.siliciumcraft.sim.cpu.Programs.sw;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.Computer.Control;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ComputerTest {

    private static final int PLENTY = 10_000_000;
    /** Un tick du jeu, en picosecondes : 500 000 cycles à 10 MHz. */
    private static final long TICK_PS = 50_000_000_000L;
    private static final long PERIOD_PS = 100_000;

    /** Attend la broche 0 du port 0, puis range x8, compteur de tours, en mémoire vive et recommence. */
    private static final ComputerSpec POLLING = computer(
            lui(T0, MemoryMap.DEVICES), lui(T1, MemoryMap.RAM),
            lw(T2, 4, T0), andi(T2, T2, 1), addi(0, 0, 0), beq(T2, 0, -3),
            addi(S0, S0, 1), sw(S0, 16, T1), beq(0, 0, -6));

    /** @return tout l'état, mémoire comprise, sous une forme que l'on peut comparer */
    private static List<Object> snapshot(Computer computer) {
        ComputerState state = computer.save();
        List<Object> all = new ArrayList<>(List.of(state.pc(), state.registers(), state.stop(), state.cyclesQ8(),
                state.creditQ8(), state.remainder(), state.devices()));
        state.ram().forEach(page -> all.add(Arrays.hashCode(page)));
        return all;
    }

    @Test
    @DisplayName("Attente active : sauter les tours donne exactement le même état que les calculer")
    void skippingIdleLoopsIsExact() {
        Computer skipping = new Computer(POLLING);
        Computer patient = new Computer(POLLING);
        long[] durationsPs = {TICK_PS, 12_345 * PERIOD_PS, 7_003 * PERIOD_PS + 17};
        for (long durationPs : durationsPs) {
            for (int input = 0; input <= 1; input++) {
                skipping.devices().setInputs(0, input, 0);
                patient.devices().setInputs(0, input, 0);
                Computer.Run run = skipping.run(durationPs, PLENTY);
                assertFalse(run.late());
                assertTrue(input == 1 || run.instructions() < 100, run.instructions() + " instructions");
                // Trois cycles à la fois : moins d'un tour, aucune boucle ne peut être reconnue.
                long remaining = durationPs;
                while (remaining > 0) {
                    long slice = Math.min(remaining, 3 * PERIOD_PS);
                    patient.run(slice, PLENTY);
                    remaining -= slice;
                }
                assertEquals(snapshot(patient), snapshot(skipping));
            }
        }
        assertTrue(skipping.register(S0) > 1000);
    }

    @Test
    @DisplayName("Une boucle qui lit l'horloge n'est jamais sautée")
    void clockReadsAreNotIdle() {
        // Attend 1000 cycles, puis s'arrête.
        Computer computer = new Computer(computer(lui(T0, MemoryMap.DEVICES), addi(T1, 0, 1000),
                lw(T2, 0x20, T0), 0x0063_BE33 /* sltu x28,x7,x6 */, bne(28, 0, -2), ecall()));
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.ECALL), computer.stop());
        long cycles = computer.save().cyclesQ8() / CycleCosts.ONE;
        assertTrue(cycles >= 1000 && cycles < 1010, cycles + " cycles");
    }

    @Test
    @DisplayName("Sauvegarde et reprise : même suite, et la photo ne bouge plus")
    void resumesExactly() {
        Computer straight = new Computer(POLLING);
        Computer stopped = new Computer(POLLING);
        straight.devices().setInputs(0, 1, 0);
        stopped.devices().setInputs(0, 1, 0);
        for (int tick = 0; tick < 6; tick++) {
            straight.run(TICK_PS / 7, PLENTY);
        }
        for (int tick = 0; tick < 3; tick++) {
            stopped.run(TICK_PS / 7, PLENTY);
        }
        ComputerState saved = stopped.save();
        int[] page = saved.ram().getFirst().clone();
        stopped.run(TICK_PS, PLENTY);
        assertArrayEquals(page, saved.ram().getFirst(), "la photo a changé");
        Computer resumed = new Computer(POLLING, saved);
        resumed.devices().setInputs(0, 1, 0);
        for (int tick = 0; tick < 3; tick++) {
            resumed.run(TICK_PS / 7, PLENTY);
        }
        assertEquals(snapshot(straight), snapshot(resumed));
        assertThrows(IllegalArgumentException.class, () -> new Computer(new ComputerSpec(Programs.CPU,
                RomImage.EMPTY, 4096, Ram.PAGE_BYTES, 0, 0, true), saved), "mémoire vive d'une autre taille");
    }

    @Test
    @DisplayName("Budget trop petit : le programme ralentit, sans rattraper son retard")
    void lateProgramsSlowDown() {
        Computer computer = new Computer(computer(addi(S0, S0, 1), beq(0, 0, -1)));
        Computer.Run run = computer.run(TICK_PS, 1000);
        assertTrue(run.late());
        assertEquals(1000, run.instructions());
        assertEquals(1000 * PERIOD_PS, run.simulatedPs(), PERIOD_PS);
        computer.run(1000 * PERIOD_PS, PLENTY);
        assertEquals(1000, computer.register(S0));
    }

    @Test
    @DisplayName("Liaison série : émission, file pleine, réception acquittée")
    void serialPort() {
        // Recopie chaque octet reçu.
        Computer echo = new Computer(computer(lui(T0, MemoryMap.DEVICES), lw(T1, 0x14, T0), andi(T2, T1, 0x100),
                beq(T2, 0, -2), sw(T1, 0x10, T0), sw(0, 0x14, T0), beq(0, 0, -5)));
        byte[] text = "Salut".getBytes(StandardCharsets.US_ASCII);
        echo.devices().receive(text);
        echo.run(TICK_PS, PLENTY);
        assertArrayEquals(text, echo.devices().takeSent());
        assertEquals(0, echo.devices().takeSent().length);
        echo.devices().receive(new byte[Peripherals.RX_BYTES + 50]);
        echo.run(TICK_PS, PLENTY);
        assertEquals(Peripherals.RX_BYTES, echo.devices().takeSent().length);

        // Émet sans regarder s'il y a de la place : le surplus est perdu, comme sur un vrai UART.
        Computer flood = new Computer(computer(lui(T0, MemoryMap.DEVICES), addi(T1, 0, 'x'), sw(T1, 0x10, T0),
                beq(0, 0, -1)));
        flood.run(TICK_PS, PLENTY);
        assertEquals(Peripherals.TX_BYTES, flood.devices().takeSent().length);
    }

    @Test
    @DisplayName("Arrêts : cause et adresse, puis RESET garde la mémoire vive et coupure l'efface")
    void stopsAndResets() {
        Computer computer = new Computer(computer(lui(T1, MemoryMap.RAM), lw(A0, 0, T1), addi(A0, A0, 1),
                sw(A0, 0, T1), sw(A0, 0, 0)));
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.STORE_FAULT), computer.stop());
        assertEquals(16, computer.pc());
        assertEquals(0, computer.stopValue());
        computer.control(Control.RESET);
        assertEquals(Optional.empty(), computer.stop());
        computer.run(TICK_PS, PLENTY);
        assertEquals(2, computer.register(A0));
        computer.powerCycle();
        computer.run(TICK_PS, PLENTY);
        assertEquals(1, computer.register(A0));

        ComputerSpec bare = new ComputerSpec(Programs.CPU, RomImage.EMPTY, 0, 0, 0, 0, false);
        Computer empty = new Computer(bare);
        empty.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.FETCH_FAULT), empty.stop());
        Computer erased = new Computer(new ComputerSpec(Programs.CPU, RomImage.EMPTY, 4096, 0, 0, 0, false));
        erased.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.ILLEGAL_INSTRUCTION), erased.stop());
    }

    @Test
    @DisplayName("Pause et pas à pas")
    void singleSteps() {
        Computer computer = new Computer(computer(addi(S0, S0, 1), beq(0, 0, -1)));
        computer.control(Control.PAUSE);
        computer.run(TICK_PS, PLENTY);
        assertEquals(0, computer.register(S0));
        computer.control(Control.STEP);
        computer.control(Control.STEP);
        computer.control(Control.STEP);
        assertEquals(3, computer.run(TICK_PS, PLENTY).instructions());
        assertEquals(2, computer.register(S0));
        assertEquals(4, computer.pc());
        computer.control(Control.RUN);
        assertEquals(500_000, computer.run(TICK_PS, PLENTY).cyclesQ8() / CycleCosts.ONE);
    }

    /** Les programmes officiels écrivent dans leurs propres données : ils tournent depuis la mémoire vive. */
    @ParameterizedTest
    @ValueSource(strings = {"add", "beq", "jalr", "lb", "ld_st", "sb", "sh", "sra", "st_ld", "sw"})
    @DisplayName("rv32ui sur la vraie carte mémoire, depuis la mémoire vive")
    void runsTheSuiteFromRam(String name) throws IOException {
        byte[] program;
        try (InputStream stream = getClass().getResourceAsStream("/data/siliciumcraft/rv32ui/" + name + ".bin")) {
            program = stream.readAllBytes();
        }
        ComputerSpec spec = computer(lui(T0, MemoryMap.RAM), 0x0002_8067 /* jr x5 */);
        int[] page = new int[Ram.PAGE_WORDS];
        ByteBuffer.wrap(Arrays.copyOf(program, Ram.PAGE_BYTES)).order(ByteOrder.LITTLE_ENDIAN)
                .asIntBuffer().get(page);
        ComputerState blank = new Computer(spec).save();
        Computer computer = new Computer(spec, new ComputerState(0, blank.registers(), Optional.empty(), 0, false,
                0, 0, 0, List.of(page, new int[0]), blank.devices()));
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.ECALL), computer.stop());
        assertEquals(0, computer.register(A0), "numéro du cas en échec");
    }

    @Test
    @DisplayName("EBREAK : Marche et Pas à pas reprennent après lui, registres et mémoire intacts")
    void ebreakResumesAtTheNextInstruction() {
        ComputerSpec spec = computer(lui(T1, MemoryMap.RAM), addi(S0, 0, 7), sw(S0, 0, T1),
                Rv32Encoding.EBREAK_WORD, addi(S0, S0, 1), Rv32Encoding.EBREAK_WORD, addi(S0, S0, 1),
                beq(0, 0, 0));
        Computer computer = new Computer(spec);
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.EBREAK), computer.stop());
        assertEquals(12, computer.pc());

        computer.control(Control.STEP);
        assertEquals(Optional.empty(), computer.stop());
        assertEquals(16, computer.pc());
        assertEquals(7, computer.register(S0));
        computer.run(TICK_PS, PLENTY);
        assertEquals(16, computer.pc(), "sortir d'un EBREAK ne fait rien d'autre");

        computer.control(Control.RUN);
        computer.run(TICK_PS, PLENTY);
        assertEquals(Optional.of(Cause.EBREAK), computer.stop());
        assertEquals(20, computer.pc());
        assertEquals(8, computer.register(S0));

        // Après rechargement aussi.
        Computer reloaded = new Computer(spec, computer.save());
        reloaded.control(Control.RUN);
        reloaded.run(TICK_PS, PLENTY);
        assertEquals(Optional.empty(), reloaded.stop());
        assertEquals(9, reloaded.register(S0));
        assertEquals(7, reloaded.save().ram().get(0)[0]);
    }

    @Test
    @DisplayName("ECALL et les fautes restent bloquants jusqu'au RESET")
    void faultsStayBlockedUntilReset() {
        for (int word : new int[] {ecall(), 0, lw(T0, 0, 0) | 0x7FF << 20}) {
            Computer computer = new Computer(computer(word, addi(S0, 0, 1)));
            computer.run(TICK_PS, PLENTY);
            Optional<Cause> cause = computer.stop();
            assertTrue(cause.isPresent());
            computer.control(Control.RUN);
            computer.control(Control.STEP);
            computer.run(TICK_PS, PLENTY);
            assertEquals(cause, computer.stop());
            assertEquals(0, computer.pc());
            computer.control(Control.RESET);
            assertEquals(Optional.empty(), computer.stop());
        }
    }
}
