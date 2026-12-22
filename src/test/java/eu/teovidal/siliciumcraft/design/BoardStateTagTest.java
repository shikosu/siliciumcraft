package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;
import net.minecraft.nbt.CompoundTag;

/** État d'une carte dans la sauvegarde : aller-retour et données abîmées. */
class BoardStateTagTest {

    private static final BoardState STATE = new BoardState.Logic(new SimulatorState(
            List.of(Signal.LOW, Signal.HIGH, Signal.X, Signal.Z), List.of(Signal.HIGH, Signal.HIGH),
            List.of(Signal.X), List.of(new SimulatorState.Change(1_250L, 1, Signal.LOW),
                    new SimulatorState.Change(50_000_000_000L, 0, Signal.Z))));

    @Test
    @DisplayName("Aller-retour : les quatre signaux et les changements en attente")
    void roundTrips() {
        assertEquals(STATE, BoardStateTag.read(BoardStateTag.write(STATE)));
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
    }
}
