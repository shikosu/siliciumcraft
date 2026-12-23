package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.cpu.ComputerState;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Peripherals;
import eu.teovidal.siliciumcraft.sim.cpu.Ram;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;
import net.minecraft.nbt.CompoundTag;

/** État d'une carte dans la sauvegarde : aller-retour et données abîmées. */
class BoardStateTagTest {

    private static final BoardState STATE = new BoardState.Logic(new SimulatorState(
            List.of(Signal.LOW, Signal.HIGH, Signal.X, Signal.Z), List.of(Signal.HIGH, Signal.HIGH),
            List.of(Signal.X), List.of(new SimulatorState.Change(1_250L, 1, Signal.LOW),
                    new SimulatorState.Change(50_000_000_000L, 0, Signal.Z))),
            List.of(new BoardState.Phase(true, 12L), new BoardState.Phase(false, 0L)));

    @Test
    @DisplayName("Aller-retour : les quatre signaux et les changements en attente")
    void roundTrips() {
        assertEquals(STATE, BoardStateTag.read(BoardStateTag.write(STATE)));
    }

    @Test
    @DisplayName("Ordinateur : aller-retour, mémoire comprise ; une cause d'arrêt inconnue est refusée")
    void roundTripsComputers() {
        int[] page = new int[Ram.PAGE_BYTES / 4];
        page[3] = 0xDEAD_BEEF;
        ComputerState state = new ComputerState(0x24, IntStream.range(0, 32).boxed().toList(),
                Optional.of(CpuTrap.Cause.LOAD_FAULT), 0x2000_0000, true, 1_234L, -56L, 7L,
                List.of(page, new int[0]), new Peripherals.State(List.of(1, 2, 3, 4, -1), List.of(0, 0, 0, 0, 9),
                        List.of(0, 15, 0, 0, 0), List.of((byte) 'a', (byte) -1)));
        CompoundTag tag = BoardStateTag.write(new BoardState.Computer(state));
        ComputerState read = ((BoardState.Computer) BoardStateTag.read(tag)).computer();
        assertArrayEquals(page, read.ram().getFirst());
        assertEquals(0, read.ram().getLast().length);
        // Deux tableaux ne sont égaux que s'ils sont le même objet : on compare le reste à mémoire identique.
        assertEquals(state, new ComputerState(read.pc(), read.registers(), read.stop(), read.stopValue(),
                read.paused(), read.cyclesQ8(), read.creditQ8(), read.remainder(), state.ram(), read.devices()));
        tag.putString("stop", "FIRE");
        assertThrows(IllegalArgumentException.class, () -> BoardStateTag.read(tag));
    }

    @Test
    @DisplayName("Signal inconnu ou listes de tailles différentes : refusés")
    void rejectsDamagedTags() {
        CompoundTag unknownSignal = BoardStateTag.write(STATE);
        unknownSignal.putString("sources", "01?Z");
        assertThrows(IllegalArgumentException.class, () -> BoardStateTag.read(unknownSignal));
        CompoundTag truncated = BoardStateTag.write(STATE);
        truncated.putLongArray("change_delays_ps", new long[] {1_250L});
        assertThrows(IllegalArgumentException.class, () -> BoardStateTag.read(truncated));
        CompoundTag missingLevel = BoardStateTag.write(STATE);
        missingLevel.putString("quartz_levels", "1");
        assertThrows(IllegalArgumentException.class, () -> BoardStateTag.read(missingLevel));
    }

    @Test
    @DisplayName("Carte analogique : sans mémoire, la sauvegarde est celle d'avant ; avec, elle est relue")
    void analogMemory() {
        BoardState.Analog old = new BoardState.Analog(List.of(1.5), List.of(0.25));
        CompoundTag tag = BoardStateTag.write(old);
        assertEquals(java.util.Set.of("analog", "heats"), tag.getAllKeys());
        assertEquals(old, BoardStateTag.read(tag));
        BoardState.Analog relay = new BoardState.Analog(List.of(0.01), List.of(), List.of(1.0, 1.0));
        assertEquals(relay, BoardStateTag.read(BoardStateTag.write(relay)));
    }
}
