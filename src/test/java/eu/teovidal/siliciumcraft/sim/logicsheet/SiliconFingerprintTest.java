package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.AND;
import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.OR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** L'empreinte silicium suit le circuit, pas le dessin. */
class SiliconFingerprintTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    /** Une cellule A·B, câblée par des fils ; ses ports peuvent être placés où l'on veut. */
    private static LogicSheet cell(int aY, int bY) {
        // La porte est en (10, 0) : entrées en (7, −1) et (7, 1), sortie en (13, 0).
        return new LogicSheet("C", List.of(part(new LogicElement.Input(1), 0, aY, "A"),
                part(new LogicElement.Input(1), 0, bY, "B"), part(new LogicElement.Gate(AND.id()), 10, 0, "U1"),
                part(new LogicElement.Output(1), 20, 0, "Y")),
                List.of(new WireSegment(0, aY, 5, aY), new WireSegment(5, aY, 5, -1), new WireSegment(5, -1, 7, -1),
                        new WireSegment(0, bY, 6, bY), new WireSegment(6, bY, 6, 1), new WireSegment(6, 1, 7, 1),
                        new WireSegment(13, 0, 20, 0)));
    }

    /**
     * Le sommet : X et Z vers la puce C, par étiquettes ; {@code first} et {@code second} nomment les nets
     * reliés aux broches du haut et du bas de la puce.
     */
    private static LogicDesign design(LogicSheet cell, String first, String second, String net) {
        LogicDesign library = new LogicDesign(new LogicSheet("top", List.of(), List.of()), List.of(cell),
                List.of(AND, OR), Map.of());
        LogicPart chip = part(new LogicElement.Chip("C"), 20, 0, "IC1");
        List<LogicPin> pins = LogicSymbols.pins(chip.element(), library);
        List<LogicPart> parts = new ArrayList<>(List.of(part(new LogicElement.Input(1), 0, 0, "X"),
                part(new LogicElement.Input(1), 0, 8, "Z"), chip, part(new LogicElement.Output(1), 40, 0, "Y"),
                part(new LogicElement.Label(net, 1), 0, 0, "L1"), part(new LogicElement.Label("z", 1), 0, 8, "L2")));
        int i = 3;
        for (LogicPin pin : pins) {
            String name = !LogicSymbols.isInput(pin) ? "y" : pin.name().equals("A") ? first : second;
            parts.add(part(new LogicElement.Label(name, 1), chip.positionOf(pin).x(), chip.positionOf(pin).y(),
                    "L" + i++));
        }
        parts.add(part(new LogicElement.Label("y", 1), 40, 0, "L" + i));
        return library.withSheet(library.sheet().withParts(parts));
    }

    private static String print(LogicDesign design) {
        return Fingerprint.silicon(design);
    }

    private static LogicDesign mapParts(LogicDesign design, UnaryOperator<LogicPart> map) {
        return design.withSheet(design.sheet().withParts(design.sheet().parts().stream().map(map).toList()));
    }

    @Test
    @DisplayName("Déplacer, retracer, réordonner ou renommer une étiquette ne change pas l'empreinte")
    void drawingDoesNotMatter() {
        LogicDesign design = design(cell(-4, 4), "x", "z", "x");
        String print = print(design);
        assertEquals(print, print(design(cell(-4, 4), "n", "z", "n")), "étiquette renommée");
        assertEquals(print, print(design(cell(-6, 9), "x", "z", "x")), "fils retracés, ports déplacés");
        List<LogicPart> shuffled = new ArrayList<>(design.sheet().parts());
        Collections.reverse(shuffled);
        assertEquals(print, print(design.withSheet(design.sheet().withParts(shuffled))), "ordre des pièces");
        assertEquals(print, print(mapParts(design, p -> p.ref().equals("Y")
                ? part(p.element(), p.x(), p.y(), "Y") : p)));
        // Des ports échangés de place, et les étiquettes du parent suivent : même circuit.
        assertEquals(print, print(design(cell(4, -4), "x", "z", "x")), "ordre des broches de la puce");
        // Carte posée : son empreinte, elle, suit toujours le dessin.
        assertNotEquals(Fingerprint.of(design, Pinout.EMPTY), Fingerprint.of(design(cell(-6, 9), "x", "z", "x"),
                Pinout.EMPTY));
    }

    @Test
    @DisplayName("Changer une connexion, une porte, un port ou une largeur la change")
    void circuitMatters() {
        LogicDesign design = design(cell(-4, 4), "x", "z", "x");
        String print = print(design);
        assertNotEquals(print, print(design(cell(-4, 4), "z", "x", "x")), "entrées de la puce échangées");
        assertNotEquals(print, print(design(cell(-4, 4), "x", "x", "x")), "connexion changée");
        LogicSheet or = cell(-4, 4);
        or = or.withParts(or.parts().stream().map(p -> p.ref().equals("U1")
                ? part(new LogicElement.Gate(OR.id()), 10, 0, "U1") : p).toList());
        assertNotEquals(print, print(design(or, "x", "z", "x")), "porte changée");
        assertNotEquals(print, print(mapParts(design, p -> p.ref().equals("Z")
                ? part(p.element(), p.x(), p.y(), "W") : p)), "port renommé");
        assertNotEquals(print, print(mapParts(design, p -> p.ref().equals("Y")
                ? part(new LogicElement.Output(2), p.x(), p.y(), "Y") : p)), "largeur");
        LogicSheet constant = new LogicSheet("k", List.of(part(new LogicElement.Constant(1, 0), 0, 0, "K1"),
                part(new LogicElement.Output(1), 0, 0, "Y")), List.of());
        LogicSheet one = constant.withParts(List.of(part(new LogicElement.Constant(1, 1), 0, 0, "K1"),
                part(new LogicElement.Output(1), 0, 0, "Y")));
        assertNotEquals(print(LogicDesign.EMPTY.withSheet(constant)), print(LogicDesign.EMPTY.withSheet(one)));
    }

    @Test
    @DisplayName("Plan hostile : récursion ou démesure, abandonnées sans s'épuiser")
    void hostile() {
        LogicSheet self = new LogicSheet("S", List.of(part(new LogicElement.Chip("S"), 0, 0, "U1")), List.of());
        assertThrows(IllegalArgumentException.class, () -> Fingerprint.silicon(
                new LogicDesign(self, List.of(self), List.of(), Map.of())));
        assertThrows(IllegalArgumentException.class, () -> Fingerprint.silicon(LogicDesign.EMPTY.withSheet(
                new LogicSheet("t", List.of(part(new LogicElement.Gate(AND.id(), new Repeat(Integer.MAX_VALUE,
                        List.of())), 0, 0, "U1")), List.of()))));
    }
}
