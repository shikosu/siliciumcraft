package eu.teovidal.siliciumcraft.sim.cpu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CpuSpecTest {

    @Test
    @DisplayName("Période : le chemin le plus lent, mémoires comprises, plus 5 %")
    void periodFollowsTheSlowestPath() {
        CpuTiming singleCycle = new CpuTiming(100_000, 60_000, CpuTiming.NONE, 90_000);
        assertEquals(105_000, singleCycle.periodPs(10_000, 0));               // cœur : 100 ns
        assertEquals(1.05 * (90_000 + 45_000 + 10_000), singleCycle.periodPs(45_000, 10_000)); // LW
        CpuTiming pipeline = new CpuTiming(30_000, 5_000, 8_000, CpuTiming.NONE);
        assertEquals(1.05 * 53_000, pipeline.periodPs(45_000, 45_000));       // la RAM seule
        assertThrows(IllegalArgumentException.class, () -> new CpuTiming(0, 1, 1, 1));
    }

    @Test
    @DisplayName("Familles d'instructions")
    void classifies() {
        assertEquals(InstrClass.LOAD, InstrClass.of(0x0000_2083, false));
        assertEquals(InstrClass.STORE, InstrClass.of(0x0000_A023, false));
        assertEquals(InstrClass.BRANCH_TAKEN, InstrClass.of(0xFE00_08E3, true));
        assertEquals(InstrClass.BRANCH_NOT_TAKEN, InstrClass.of(0xFE00_08E3, false));
        assertEquals(InstrClass.JUMP, InstrClass.of(0x0040_00EF, true));
        assertEquals(InstrClass.ALU, InstrClass.of(0x0000_000F, false));
    }

    @Test
    @DisplayName("Coûts : un par famille, de 1 à 64 cycles")
    void checksCosts() {
        assertEquals(4 * CycleCosts.ONE, CycleCosts.uniform(4).of(InstrClass.JUMP));
        assertThrows(IllegalArgumentException.class, () -> CycleCosts.uniform(0));
        assertThrows(IllegalArgumentException.class, () -> CycleCosts.uniform(65));
        assertThrows(IllegalArgumentException.class, () -> new CycleCosts(List.of(256)));
    }
}
