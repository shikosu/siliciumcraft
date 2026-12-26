package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.Test;

class KnobsTest {

    private static final double EXACT = 1.0e-12;

    private final RackState state = FakeRacks.rack(FakeRacks.module(FakeRacks.VCO, "O", 2));
    private final Control pitch = new Control.Level(0, JackSignal.PITCH);
    private final Control pot = new Control.Pot(0, 1);

    @Test
    void rangesAndStartingValues() {
        assertEquals(new Knobs.Range(-5, 5, 0), Knobs.range(state, pitch));
        assertEquals(new Knobs.Range(0, 1, 0.5), Knobs.range(state, pot));
        assertEquals(0.5, Knobs.value(state, pot), EXACT);
        assertEquals(new Knobs.Range(0, 1, 0.5), Knobs.range(state, new Control.Volume()));
        assertEquals(new RackEdit.TurnPot(0, 1, 0.3), Knobs.edit(pot, 0.3));
    }

    /** Une hauteur s'aimante au demi-ton, mais les petits pas de souris s'additionnent. */
    @Test
    void dragSnapsPitchToSemitones() {
        Knobs.Drag drag = new Knobs.Drag(pitch, Knobs.range(state, pitch), 0.0);
        assertFalse(drag.move(0.3, false)); // 0,03 V : encore sous le quart de ton
        assertTrue(drag.move(0.3, false));
        assertEquals(1.0 / 12, drag.value(), EXACT);
        assertTrue(drag.move(1000, false));
        assertEquals(5.0, drag.value(), EXACT);
        drag.move(-1000, false);
        assertEquals(-5.0, drag.value(), EXACT);
    }

    @Test
    void shiftIsFineAndFree() {
        Knobs.Drag drag = new Knobs.Drag(pitch, Knobs.range(state, pitch), 0.0);
        drag.move(1, true);
        assertEquals(0.01, drag.value(), EXACT);
    }

    @Test
    void wheelSteps() {
        Knobs.Range range = Knobs.range(state, pitch);
        assertEquals(1.0 / 12, Knobs.stepped(range, pitch, 0.0, 1, false), EXACT);
        assertEquals(1.0 / 120, Knobs.stepped(range, pitch, 0.0, 1, true), EXACT);
        assertEquals(5.0, Knobs.stepped(range, pitch, 5.0, 1, false), EXACT);
        assertEquals(0.48, Knobs.stepped(Knobs.range(state, pot), pot, 0.5, -1, false), EXACT);
    }

    @Test
    void notes() {
        assertEquals(new Note(0, 0, 0), Note.of(0));
        assertEquals(new Note(1, 0, 0), Note.of(1.0 / 12));
        assertEquals(new Note(11, -1, 0), Note.of(-1.0 / 12));
        assertEquals(new Note(9, 0, 0), Note.of(0.75));
        assertEquals(new Note(0, 1, 0), Note.of(1.0));
        assertEquals(new Note(0, -5, 0), Note.of(-5.0));
        assertEquals(new Note(0, 0, 10), Note.of(1.0 / 120));
        assertEquals(new Note(0, 0, -40), Note.of(-0.4 / 12));
    }
}
