package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Les exemples livrés avec le mod : assemblés, puis exécutés sur un ordinateur à 10 MHz. */
class ExampleProgramTest {

    private static final long TICK_PS = 50_000_000_000L;
    private static final int PLENTY = 10_000_000;
    /** Cartes de tier 1. */
    private static final int ROM_BYTES = 16 * 1024;
    private static final int RAM_BYTES = 4 * 1024;

    private static Computer computer(ExampleProgram example) {
        AsmResult result = Assembler.assemble(example.source());
        assertEquals(List.of(), result.errors(), example.name());
        assertTrue(result.image().length <= ROM_BYTES);
        return new Computer(new ComputerSpec(Programs.CPU, RomImage.of(result.image()), ROM_BYTES, RAM_BYTES,
                0, 0, true));
    }

    private static String run(Computer computer, int ticks) {
        StringBuilder sent = new StringBuilder();
        for (int i = 0; i < ticks; i++) {
            computer.run(TICK_PS, PLENTY);
            sent.append(new String(computer.devices().takeSent(), StandardCharsets.UTF_8));
        }
        assertEquals(Optional.empty(), computer.stop());
        return sent.toString();
    }

    @ParameterizedTest
    @EnumSource(ExampleProgram.class)
    @DisplayName("Chaque exemple s'assemble et tourne sans faute")
    void everyExampleRuns(ExampleProgram example) {
        run(computer(example), 40);
    }

    @Test
    @DisplayName("Bonjour salue puis répète ce qu'on tape")
    void helloEchoes() {
        Computer computer = computer(ExampleProgram.HELLO);
        assertTrue(run(computer, 2).startsWith("Bonjour ! Hello!\n"));
        computer.devices().receive("abc".getBytes(StandardCharsets.UTF_8));
        assertEquals("abc", run(computer, 2));
    }

    @Test
    @DisplayName("Clignotant : deux périodes par seconde sur la face droite")
    void blinkTogglesFourTimesASecond() {
        Computer computer = computer(ExampleProgram.BLINK);
        assertEquals(List.of(15, 0, 15, 0, 15), changes(computer, 22, 0));
    }

    @Test
    @DisplayName("Chenillard : les faces s'allument l'une après l'autre")
    void chaserGoesAround() {
        Computer computer = computer(ExampleProgram.CHASER);
        List<Integer> lit = new ArrayList<>();
        for (int tick = 0; tick < 28; tick++) {
            run(computer, 1);
            for (int port = 0; port < Peripherals.PORT_COUNT; port++) {
                if (computer.devices().redstone(port) == 15 && (lit.isEmpty() || lit.getLast() != port)) {
                    lit.add(port);
                }
            }
        }
        assertEquals(List.of(0, 1, 2, 3, 0, 1), lit);
    }

    @Test
    @DisplayName("Entrée : le niveau reçu à gauche ressort à droite et s'affiche")
    void inputIsCopiedAndPrinted() {
        Computer computer = computer(ExampleProgram.INPUT);
        assertEquals("00\n", run(computer, 2));
        computer.devices().setInputs(1, 0, 13);
        assertEquals("13\n", run(computer, 2));
        assertEquals(13, computer.devices().redstone(0));
    }

    /** @return les niveaux de redstone successifs d'un port */
    private static List<Integer> changes(Computer computer, int ticks, int port) {
        List<Integer> levels = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            run(computer, 1);
            int level = computer.devices().redstone(port);
            if (levels.isEmpty() || levels.getLast() != level) {
                levels.add(level);
            }
        }
        return levels;
    }
}
