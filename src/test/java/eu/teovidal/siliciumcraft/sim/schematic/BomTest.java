package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

class BomTest {

    private static Part part(String kind, int x, String ref) {
        return new Part(kind, x, 0, Orientation.R0, ref, Map.of());
    }

    private static SchematicDesign design(List<Part> parts) {
        return SchematicDesign.EMPTY.withParts(parts);
    }

    @Test
    @DisplayName("Seuls les composants du circuit comptent, triés par identifiant")
    void countsCircuitPartsOnly() {
        Bom bom = Bom.of(design(List.of(part("resistor", 0, "R1"),
                new Part("resistor", 5, 0, Orientation.R0, "R2", Map.of("ohms", 47.0)),
                part("nmos", 10, "M1"), part("ground", 0, "GND1"), part("supply", 0, "VCC1"),
                part("input", 0, "A"), part("output", 0, "Y"), part("dc_source", 0, "V1"),
                part("current_source", 0, "I1"), part("ammeter", 0, "A1"), part("memristor", 0, "X1"))));
        assertEquals(List.of("nmos", "resistor"), List.copyOf(bom.counts().keySet()));
        assertEquals(Map.of("nmos", 1, "resistor", 2), bom.counts());
    }

    @Test
    @DisplayName("Manquants : un défaut par type, avec les repères et le compte")
    void listsMissingParts() {
        SchematicDesign design = design(List.of(part("nmos", 3, "M1"), part("resistor", 0, "R1"),
                part("nmos", 9, "M3")));
        Bom bom = Bom.of(design);
        assertEquals(List.of(new ErcIssue(ErcIssue.Code.MISSING_PARTS, new GridPoint(3, 0), "M1, M3 : 0/2")),
                bom.missing(design, kind -> kind.equals("resistor") ? 1 : 0));
        assertTrue(bom.missing(design, kind -> 2).isEmpty());
    }

    @Test
    @DisplayName("Un détail trop long garde le compte")
    void longDetailKeepsTally() {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            parts.add(part("diode", i, "D" + i));
        }
        SchematicDesign design = design(parts);
        String detail = Bom.of(design).missing(design, kind -> 7).getFirst().detail();
        assertEquals(SchematicLimits.MAX_DETAIL_LENGTH, detail.length());
        assertTrue(detail.endsWith("… : 7/100"), detail);
    }
}
