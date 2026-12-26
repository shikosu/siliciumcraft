package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import org.junit.jupiter.api.Test;

class SelectorsTest {

    /** Le faux convertisseur a 16 bits : il commence en 0, 8 ou 16. */
    @Test
    void stepsGoRound() {
        RackState state = FakeRacks.rack(FakeRacks.module(FakeRacks.DAC, "D", 0));
        Control converter = new Control.ConverterTap(0);
        assertEquals(new RackEdit.TapConverter(0, 8), Selectors.step(state, converter, 1));
        assertEquals(new RackEdit.TapConverter(0, 16), Selectors.step(state, converter, -1));
        Control gate = new Control.GateTap(0);
        assertEquals(new RackEdit.TapGate(0, 9), Selectors.step(state, gate, 1));
        assertEquals(new RackEdit.TapGate(0, 31), Selectors.step(state, gate, -9));
        assertEquals(new RackEdit.TapGate(1, 0), Selectors.step(state, new Control.GateTap(1), 23));
    }
}
