package eu.teovidal.siliciumcraft.sim.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BrownoutGuardTest {

    @Test
    @DisplayName("Sur une source trop faible, les essais s'espacent : 2 s, 4 s, 8 s… jusqu'à 64 s")
    void retriesGetFurtherApart() {
        BrownoutGuard guard = new BrownoutGuard();
        List<Integer> starts = new ArrayList<>();
        boolean wasLit = false;
        double voltageV = 12.0;
        for (int tick = 0; tick < 6000; tick++) {
            boolean lit = guard.update(voltageV);
            if (lit && !wasLit) {
                starts.add(tick);
            }
            wasLit = lit;
            voltageV = lit ? 8.7 : 11.9; // ce que donne la source au tick suivant
        }
        List<Integer> gaps = new ArrayList<>();
        for (int i = 1; i < starts.size(); i++) {
            gaps.add(starts.get(i) - starts.get(i - 1));
        }
        assertEquals(List.of(42, 82, 162, 322, 642, 1282, 1282, 1282), gaps.subList(0, 8));
    }

    @Test
    @DisplayName("Une coupure franche n'est pas comptée, et un long allumage remet le délai au début")
    void cutsAreFreeAndStabilityResets() {
        BrownoutGuard guard = new BrownoutGuard();
        assertTrue(guard.update(12.0));
        assertFalse(guard.update(0.0));
        assertFalse(guard.tripped());
        assertTrue(guard.update(12.0), "retour immédiat");

        assertFalse(guard.update(8.0));
        assertTrue(guard.tripped());
        for (int tick = 0; tick < BrownoutGuard.FIRST_DELAY_TICKS; tick++) {
            assertFalse(guard.update(12.0), "attente, tick " + tick);
        }
        assertTrue(guard.update(12.0));
        for (int tick = 0; tick < BrownoutGuard.STABLE_TICKS; tick++) {
            guard.update(12.0);
        }
        guard.update(8.0);
        for (int tick = 0; tick < BrownoutGuard.FIRST_DELAY_TICKS; tick++) {
            guard.update(12.0);
        }
        assertTrue(guard.update(12.0), "de nouveau le premier délai");
    }
}
