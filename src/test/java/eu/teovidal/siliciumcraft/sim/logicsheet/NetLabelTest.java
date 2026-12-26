package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Étiquettes de net : même nom, même net ; deux largeurs pour un nom sont refusées à la bonne place. */
class NetLabelTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static LogicPart label(String name, int width, int x, int y, String ref) {
        return part(new LogicElement.Label(name, width), x, y, ref);
    }

    private static LogicDesign design(LogicPart... parts) {
        return new LogicDesign(new LogicSheet("t", List.of(parts), List.of()), List.of(), List.of(NOT), Map.of());
    }

    @Test
    @DisplayName("Deux étiquettes de même nom relient sans fil, et les aperçus voient le même net")
    void sameNameConnects() {
        LogicDesign design = design(part(new LogicElement.Input(1), 0, 0, "A"), label("x", 1, 0, 0, "L1"),
                label("x", 1, 17, 0, "L2"), part(new LogicElement.Gate(NOT.id()), 20, 0, "U1"),
                part(new LogicElement.Output(1), 23, 0, "Y"));
        assertEquals(List.of(), LogicValidator.verify(design));
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);
        session.setInput("A", 1, 1);
        assertTrue(session.advance(100_000, 1000));
        assertEquals(0, session.value(logic.wiresAt(new GridPoint(23, 0))));
        assertEquals(logic.wiresAt(new GridPoint(0, 0)), logic.wiresAt(new GridPoint(17, 0)));
        assertTrue(LogicWiring.loneLabels(design.sheet()).isEmpty());
    }

    @Test
    @DisplayName("Deux largeurs sous un même nom : erreur placée sur la seconde étiquette")
    void widthsMustAgree() {
        LogicDesign design = design(label("bus", 8, 0, 0, "L1"), label("bus", 5, 30, 4, "L2"));
        List<ErcIssue> issues = LogicValidator.verify(design);
        assertEquals(Code.WIDTH_MISMATCH, issues.getFirst().code());
        assertEquals(new GridPoint(30, 4), issues.getFirst().at());
        assertEquals("bus : 8 ≠ 5", issues.getFirst().detail());
    }

    @Test
    @DisplayName("Une étiquette seule de son nom est signalée ; le plan reste valable")
    void loneLabel() {
        LogicDesign design = design(part(new LogicElement.Input(1), 0, 0, "A"), label("x", 1, 0, 0, "L1"));
        assertEquals(List.of("L1"), LogicWiring.loneLabels(design.sheet()).stream().map(LogicPart::ref).toList());
        assertEquals(List.of(), LogicValidator.verify(design));
    }

    @Test
    @DisplayName("Noms hostiles refusés : vide, blanc aux bouts, §, trop long")
    void hostileNames() {
        for (String name : new String[] {"", " x", "x ", "a§b", "a\nb", "x".repeat(33)}) {
            assertEquals(Code.BAD_VALUE, LogicValidator.validate(design(label(name, 1, 0, 0, "L1")))
                    .getFirst().code(), name);
        }
        assertFalse(LogicValidator.validate(design(label("x", 33, 0, 0, "L1"))).isEmpty());
    }

    @Test
    @DisplayName("Posée sur une broche, une étiquette prend sa largeur ; l'éditeur l'annule")
    void takesTheWidthItTouches() {
        LogicEditor editor = new LogicEditor(design(part(new LogicElement.Input(8), 0, 0, "A")));
        assertTrue(editor.place(new LogicElement.Label("d", 1), new GridPoint(0, 0), Orientation.R0));
        assertEquals(new LogicElement.Label("d", 8), editor.sheet().parts().getLast().element());
        assertTrue(editor.place(new LogicElement.Label("d", 1), new GridPoint(10, 10), Orientation.R0));
        assertEquals(new LogicElement.Label("d", 8), editor.sheet().parts().getLast().element());
        assertEquals("L2", editor.sheet().parts().getLast().ref());
        assertEquals("N1", editor.freeLabelName());
        editor.undo();
        editor.undo();
        assertEquals(1, editor.sheet().parts().size());
        assertFalse(editor.setElement(0, new LogicElement.Label("", 1)));
    }
}
