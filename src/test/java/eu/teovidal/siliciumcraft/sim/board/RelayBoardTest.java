package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;

/** Relais sur une carte : sommeil, budget et sauvegarde en plein vol. */
class RelayBoardTest {

    private static final int PLENTY_US = 5_000_000;

    /** @param vibrator bobine alimentée par son contact NC, sinon directement */
    private static AnalogBoard board(boolean vibrator, LongSupplier clock, BoardState.Analog state) {
        Circuit circuit = new Circuit();
        Node supply = circuit.addNode();
        Node coil = circuit.addNode();
        Node unused = circuit.addNode();
        circuit.add(new VoltageSource(supply, Node.GROUND, 12.0));
        circuit.add(vibrator ? new Relay(coil, Node.GROUND, supply, coil, unused, 12.0)
                : new Relay(supply, Node.GROUND, coil, unused, Node.GROUND, 12.0));
        circuit.add(new Resistor(coil, Node.GROUND, 1.0e9));
        circuit.add(new Resistor(unused, Node.GROUND, 1.0e9));
        BoardCircuit card = new BoardCircuit(circuit, List.of(), List.of(), OptionalInt.empty(), Map.of(),
                Map.of());
        return state == null ? new AnalogBoard(card, List.of(), Pinout.EMPTY, clock)
                : new AnalogBoard(card, List.of(), Pinout.EMPTY, clock, state);
    }

    @Test
    @DisplayName("Relais collé : la carte s'endort ; vibreur : jamais, et il finit chaque tick")
    void sleepsOnlyAtRest() {
        AnalogBoard still = board(false, System::nanoTime, null);
        AnalogBoard vibrating = board(true, System::nanoTime, null);
        for (int tick = 0; tick < 10; tick++) {
            BoardStep steady = still.tick(PLENTY_US);
            BoardStep busy = vibrating.tick(PLENTY_US);
            assertEquals(Board.TICK_PS, busy.simulatedPs(), 1_000.0);
            assertTrue(busy.changed());
            if (tick > 2) {
                assertEquals(false, steady.changed(), "tick " + tick);
                assertEquals(1, steady.spent());
            }
        }
    }

    @Test
    @DisplayName("Budget épuisé : le vibreur s'arrête à temps et se dit en retard")
    void staysWithinItsBudget() {
        long[] nowNs = {0};
        AnalogBoard board = board(true, () -> nowNs[0] += 100_000, null); // chaque pas « dure » 100 µs
        BoardStep step = board.tick(1_000);
        assertTrue(step.late());
        assertTrue(step.simulatedPs() > 0 && step.simulatedPs() < Board.TICK_PS, step.toString());
        assertTrue(step.spent() < 1_500, step.toString());
    }

    @Test
    @DisplayName("Rechargée en plein vol (ralenti 100), la carte suit la même trajectoire")
    void reloadInFlight() {
        AnalogBoard board = board(false, System::nanoTime, null);
        board.setSlowdown(100); // un tick = 0,5 ms
        for (int tick = 0; tick < 4; tick++) {
            board.tick(PLENTY_US);
        }
        BoardState.Analog saved = board.save();
        double position = saved.memory().getFirst();
        assertTrue(position > 0.0 && position < 1.0, "position " + position);
        AnalogBoard reloaded = board(false, System::nanoTime, saved);
        reloaded.setSlowdown(100);
        for (int tick = 0; tick < 6; tick++) {
            board.tick(PLENTY_US);
            reloaded.tick(PLENTY_US);
            assertEquals(board.save().memory().getFirst(), reloaded.save().memory().getFirst(), 0.01);
            assertEquals(board.save().values().getFirst(), reloaded.save().values().getFirst(), 1.0e-4);
        }
        assertEquals(List.of(1.0, 1.0), reloaded.save().memory());
    }
}
