package eu.teovidal.siliciumcraft.sim.silicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.logic.GateScale;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Du plan logique à la puce : surface, broches, rendement, empreinte. */
class SiliconTest {

    private static final LogicDesign COUNTER = SheetDrawing.counter().design("compteur");

    /** Une feuille qui ne contient que le compteur, importé comme puce {@code name} avec ses sous-circuits. */
    private static LogicDesign using(String name) {
        LogicSheet chip = new LogicSheet(name, COUNTER.sheet().parts(), COUNTER.sheet().wires());
        LogicPart part = new LogicPart(new LogicElement.Chip(name), 0, 0, Orientation.R0, "U1");
        List<LogicSheet> chips = new ArrayList<>(COUNTER.chips());
        chips.add(chip);
        return new LogicDesign(new LogicSheet("carte", List.of(part), List.of()), chips, COUNTER.gateModels(),
                Map.of());
    }

    @Test
    @DisplayName("Puce : transistors, broches, surface et boîtier")
    void dieReport() {
        DieReport die = DieReport.of(COUNTER);
        assertEquals(PartsList.of(COUNTER).total(),
                die.transistors());
        assertTrue(die.fitsDip());
        double pads = die.pins() * 4.0e-4;
        assertEquals(die.transistors() * 1.0e-4 + pads, die.areaCm2(Lithography.T1), 1.0e-12);
        assertEquals(die.transistors() * 1.0e-6 + pads, die.areaCm2(Lithography.T3), 1.0e-12);
        assertEquals(DieReport.MAX_DIES, die.diesPerWafer(Lithography.T1));
        // 70 cm² de wafer utile, 30 cm² par puce : deux puces entières.
        assertEquals(2, new DieReport("", 300_000 - 16, 4).diesPerWafer(Lithography.T1));
        assertEquals(0, new DieReport("", 1_000_000, 4).diesPerWafer(Lithography.T1));
    }

    @Test
    @DisplayName("Seules les portes en NMOS et PMOS sont intégrables")
    void onlyCmosFits() {
        for (Map<String, Integer> parts : List.of(Map.of("nmos", 1, "resistor", 1),
                Map.of("nmos", 2), Map.of("nmos", 1, "pmos", 1, "resistor", 1))) {
            LogicDesign design = new LogicDesign(COUNTER.sheet(), COUNTER.chips(), COUNTER.gateModels().stream()
                    .map(model -> new GateModel(model.id(), model.name(), model.type(), model.inputCount(),
                            model.specs(), new Bom(parts))).toList(), Map.of());
            assertEquals(ErcIssue.Code.NOT_CMOS,
                    assertThrows(ErcException.class, () -> DieReport.of(design)).issue().code(), parts.toString());
        }
    }

    @Test
    @DisplayName("Empreinte : la même gravée seule ou importée sous un autre nom")
    void siliconFingerprint() {
        String alone = Fingerprint.silicon(COUNTER);
        assertEquals(alone, Fingerprint.silicon(using("CNT"), "CNT"));
        assertEquals(alone, Fingerprint.silicon(using("autre nom"), "autre nom"));
        assertEquals(Fingerprint.silicon(using("CNT")), Fingerprint.silicon(using("autre nom")));
        assertNotEquals(alone, Fingerprint.silicon(using("CNT")));

        List<LogicPart> fewer = COUNTER.sheet().parts().subList(1, COUNTER.sheet().parts().size());
        assertNotEquals(alone, Fingerprint.silicon(COUNTER.withSheet(
                new LogicSheet("compteur", fewer, COUNTER.sheet().wires()))));
    }

    @Test
    @DisplayName("Rendement : les deux exemples de la doc, et un tirage conforme")
    void yield() {
        assertEquals(0.905, ChipYield.of(0.2, 50), 1.0e-3); // 0,5 défaut/cm²
        assertEquals(0.368, ChipYield.of(2.0, 50), 1.0e-3);
        assertEquals(40_000, ChipYield.draw(100_000, 0.4, new Random(1)), 1_000);
    }

    @Test
    @DisplayName("Salle blanche : elle ne change rien pour une petite puce, tout pour une grosse")
    void cleanRoomPaysOff() {
        double small = 0.03;
        double large = 0.31; // 3 000 transistors au tier 1
        assertTrue(finalYield(Lithography.T1, large, CleanAir.OPEN_AIR_ISO) < 0.10);
        assertTrue(finalYield(Lithography.T1, large, 7) > 0.80);
        assertTrue(finalYield(Lithography.T1, small, CleanAir.OPEN_AIR_ISO) > 0.70);
        // Un tier plus fin craint des poussières plus petites : il lui faut un air plus propre.
        assertTrue(finalYield(Lithography.T3, small, CleanAir.OPEN_AIR_ISO) < 0.05);
        assertTrue(finalYield(Lithography.T3, small, 6) > 0.95);
    }

    /** Wafer raffiné, deux passages par couche. */
    private static double finalYield(Lithography tier, double areaCm2, int isoClass) {
        int defects = ChipYield.REFINED_WAFER_DEFECTS
                + 2 * tier.steps().size() * ChipYield.addedDefects(tier, isoClass);
        return ChipYield.of(areaCm2, defects);
    }

    @Test
    @DisplayName("Air : classes ISO 14644-1, de 3 à 9")
    void isoClasses() {
        assertEquals(9, CleanAir.isoClass(35_200_000));
        assertEquals(8, CleanAir.isoClass(3_520_000));
        assertEquals(9, CleanAir.isoClass(3_600_000));
        assertEquals(5, CleanAir.isoClass(3_520));
        assertEquals(CleanAir.BEST_ISO, CleanAir.isoClass(0));
        assertEquals(CleanAir.OPEN_AIR_ISO, CleanAir.isoClass(1.0e12));
    }

    @Test
    @DisplayName("Tiers : 7, 9 et 11 masques ; une porte gravée est plus rapide et plus économe")
    void tiers() {
        assertEquals(List.of(7, 9, 11),
                List.of(Lithography.values()).stream().map(tier -> tier.steps().size()).toList());
        GateSpecs specs = new GateSpecs(3_000, 0, 1, 2.0e-11, 1.0e-7, 10);
        assertEquals(new GateSpecs(1_500, 0, 1, 2.0e-12, 1.0e-8, 10), Lithography.T1.scale().apply(specs));
        assertEquals(specs, GateScale.NONE.apply(specs));
    }

    @Test
    @DisplayName("Rebuts : un wafer raté rend au plus le silicium qu'il a coûté")
    void scrapConservesMatter() {
        for (int dies = 1; dies <= DieReport.MAX_DIES; dies++) {
            assertEquals(ChipYield.SCRAP_PER_WAFER, ChipYield.scrap(dies, dies));
            assertEquals(0, ChipYield.scrap(0, dies));
        }
        assertEquals(4, ChipYield.scrap(32, 64));
    }
}
