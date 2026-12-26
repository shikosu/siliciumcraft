package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.Test;

class GatePushesTest {

    private static final Control.Level GATE = new Control.Level(3, JackSignal.GATE);
    private static final Control.Level OTHER = new Control.Level(5, JackSignal.GATE);

    private final List<Control.Level> closed = new ArrayList<>();
    private final GatePushes pushes = new GatePushes(closed::add);

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            pushes.tick();
        }
    }

    @Test
    void aQuickClickStaysOpenForAFewTicks() {
        pushes.press(GATE);
        pushes.release(GATE);
        ticks(GatePushes.SHORTEST_TICKS - 1);
        assertEquals(List.of(), closed);
        ticks(1);
        assertEquals(List.of(GATE), closed);
        ticks(5);
        assertEquals(1, closed.size());
    }

    @Test
    void aLongPressClosesAtOnce() {
        pushes.press(GATE);
        ticks(40);
        assertEquals(List.of(), closed);
        pushes.release(GATE);
        assertEquals(List.of(GATE), closed);
    }

    @Test
    void aNewPressKeepsTheGateOpen() {
        pushes.press(GATE);
        pushes.release(GATE);
        ticks(1);
        pushes.press(GATE);
        ticks(10);
        assertEquals(List.of(), closed);
    }

    @Test
    void leavingClosesEverythingAtOnce() {
        pushes.press(GATE);
        pushes.press(OTHER);
        pushes.release(OTHER);
        pushes.releaseAll();
        assertEquals(2, closed.size());
        ticks(5);
        assertEquals(2, closed.size());
    }
}
