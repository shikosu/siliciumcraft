package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.teovidal.siliciumcraft.sim.board.BoardStatus.State;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ce que l'écran d'une carte déduit : état, crans de ralenti, durées et valeurs des ports. */
class BoardStatusTest {

    @Test
    @DisplayName("État : le plus grave l'emporte")
    void states() {
        assertEquals(State.NO_CIRCUIT, BoardStatus.state(false, false, 12.0, State.COMPILING));
        assertEquals(State.REFUSED, BoardStatus.state(true, true, 0.0, State.COMPILING));
        assertEquals(State.OVERVOLTAGE, BoardStatus.state(true, false, 26.1, State.RUNNING));
        assertEquals(State.NO_POWER, BoardStatus.state(true, false, 4.9, State.RUNNING)); // VCC = 4,4 V
        assertEquals(State.RUNNING, BoardStatus.state(true, false, 5.0, State.RUNNING)); // VCC = 4,5 V
        assertEquals(State.RUNNING, BoardStatus.state(true, false, 26.0, State.RUNNING));
        assertEquals(State.CONFLICT, BoardStatus.state(true, false, 12.0, State.CONFLICT));
        assertEquals(State.COMPILING, BoardStatus.state(true, false, 12.0, State.COMPILING));
    }

    @Test
    @DisplayName("Ralenti : de puissance de 10 en puissance de 10, entre 1 et le maximum")
    void slowdownSteps() {
        long factor = 1;
        for (int i = 0; i < 9; i++) {
            long next = BoardStatus.stepSlowdown(factor, true);
            assertEquals(factor * 10, next);
            factor = next;
        }
        assertEquals(Board.MAX_SLOWDOWN, BoardStatus.stepSlowdown(factor, true));
        assertEquals(Board.MAX_SLOWDOWN / 10, BoardStatus.stepSlowdown(factor, false));
        assertEquals(1, BoardStatus.stepSlowdown(1, false));
        // Une valeur hors des crans (réglée autrement) rejoint le cran voisin.
        assertEquals(1_000, BoardStatus.stepSlowdown(250, true));
        assertEquals(100, BoardStatus.stepSlowdown(250, false));
    }

    @Test
    @DisplayName("Durée réelle d'une seconde simulée dans l'unité lisible")
    void durations() {
        assertEquals(new BoardStatus.Duration(100.0, BoardStatus.TimeUnit.SECOND), BoardStatus.realTime(100));
        assertEquals(BoardStatus.TimeUnit.MINUTE, BoardStatus.realTime(1_000).unit());
        assertEquals(BoardStatus.TimeUnit.HOUR, BoardStatus.realTime(10_000).unit());
        assertEquals(BoardStatus.TimeUnit.DAY, BoardStatus.realTime(1_000_000).unit());
        assertEquals(31.69, BoardStatus.realTime(1_000_000_000).value(), 0.01);
        assertEquals(BoardStatus.TimeUnit.YEAR, BoardStatus.realTime(1_000_000_000).unit());
    }
}
