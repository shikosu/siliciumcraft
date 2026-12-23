package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MountingTest {

    private static PartsList parts(Map<String, Integer> counts) {
        return new PartsList(new Bom(counts), List.of(), 0);
    }

    @Test
    void oneRelayIsEnoughToNeedTheWave() {
        assertFalse(Mounting.needsThroughHole(parts(Map.of("nmos", 4, "resistor", 2))));
        assertTrue(Mounting.needsThroughHole(parts(Map.of("nmos", 4, "relay", 1))));
        assertFalse(Mounting.needsThroughHole(parts(Map.of())));
    }
}
