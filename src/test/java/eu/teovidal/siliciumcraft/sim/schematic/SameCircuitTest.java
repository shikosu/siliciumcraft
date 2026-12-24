package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import org.junit.jupiter.api.Test;

/** La comparaison qu'utilise la recette du module de rack. */
class SameCircuitTest {

    private static final Part RESISTOR = new Part("resistor", 0, 0, Orientation.R0, "R1", Map.of("ohms", 1.0e3));
    private static final Part GROUND = new Part("ground", 2, 0, Orientation.R0, "GND1", Map.of());
    private static final WireSegment WIRE = new WireSegment(0, 0, 2, 0);
    private static final SchematicDesign DESIGN =
            new SchematicDesign("RC", "AUDIO", List.of(RESISTOR, GROUND), List.of(WIRE), List.of());

    @Test
    void nameProbesAndOrderDoNotCount() {
        assertTrue(DESIGN.sameCircuit(new SchematicDesign("autre", "AUDIO",
                List.of(GROUND, RESISTOR), List.of(WIRE), List.of(new GridPoint(0, 0)))));
    }

    @Test
    void valuesPositionsAndWiresCount() {
        Part other = new Part("resistor", 0, 0, Orientation.R0, "R1", Map.of("ohms", 2.2e3));
        for (SchematicDesign different : List.of(DESIGN.withParts(List.of(other, GROUND)),
                DESIGN.withParts(List.of(RESISTOR.movedBy(1, 0), GROUND)),
                DESIGN.withParts(List.of(RESISTOR, GROUND, GROUND)), DESIGN.withWires(List.of()),
                DESIGN.withFamily("CMOS_5V"))) {
            assertFalse(DESIGN.sameCircuit(different), different.toString());
        }
    }
}
