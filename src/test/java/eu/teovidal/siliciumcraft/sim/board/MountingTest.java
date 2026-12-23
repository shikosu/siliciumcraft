package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MountingTest {

    private static final PartsList.Chips SMALL =
            new PartsList.Chips(new ChipKey("petite", Lithography.T1), "ALU", 3, 40);
    private static final PartsList.Chips LARGE =
            new PartsList.Chips(new ChipKey("grande", Lithography.T1), "CPU", 1, 41);
    private static final PartsList BOARD =
            new PartsList(new Bom(Map.of("nmos", 4, "relay", 2, "triode", 1)), List.of(SMALL, LARGE), 2);

    @Test
    void discretePartsAreSplitByTheirLegs() {
        for (boolean dip : new boolean[] {false, true}) {
            assertEquals(Map.of("nmos", 4), Mounting.surface(BOARD, dip).discrete().counts());
            assertEquals(Map.of("relay", 2, "triode", 1), Mounting.throughHole(BOARD, dip).discrete().counts());
        }
    }

    /** Jusqu'à 40 broches, le joueur choisit ; au-delà, seul un QFP convient. */
    @Test
    void onlySmallChipsMayBeDip() {
        assertEquals(List.of(SMALL, LARGE), Mounting.surface(BOARD, false).chips());
        assertEquals(List.of(), Mounting.throughHole(BOARD, false).chips());
        assertEquals(List.of(LARGE), Mounting.surface(BOARD, true).chips());
        assertEquals(List.of(SMALL), Mounting.throughHole(BOARD, true).chips());
    }

    /** Rien n'est oublié ni monté deux fois. */
    @Test
    void theTwoSharesMakeTheWholeBoard() {
        for (boolean dip : new boolean[] {false, true}) {
            assertEquals(BOARD.total(),
                    Mounting.surface(BOARD, dip).total() + Mounting.throughHole(BOARD, dip).total());
        }
    }

    @Test
    void knowsWhetherThereIsAChoice() {
        assertTrue(Mounting.hasSmallChips(BOARD));
        assertFalse(Mounting.hasSmallChips(new PartsList(BOARD.discrete(), List.of(LARGE), 0)));
    }
}
