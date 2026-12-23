package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.AND;
import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Presse-papiers entre feuilles et entre plans, et déplacement qui garde les fils. */
class EditorClipboardTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static final LogicSheet CELL = new LogicSheet("C", List.of(part(new LogicElement.Input(1), -3, 0, "A"),
            part(new LogicElement.Gate(NOT.id()), 0, 0, "U1"), part(new LogicElement.Output(1), 3, 0, "Y")),
            List.of());

    private static LogicEditor source() {
        return new LogicEditor(new LogicDesign(new LogicSheet("src", List.of(part(new LogicElement.Input(1), 0, 0, "A"),
                part(new LogicElement.Chip("C"), 10, 0, "IC1"), part(new LogicElement.Gate(AND.id()), 20, 0, "U1"),
                part(new LogicElement.Label("x", 1), 0, 0, "L1")), List.of(new WireSegment(0, 0, 7, 0))),
                List.of(CELL), List.of(NOT, AND), Map.of()));
    }

    private static LogicClip everything(LogicEditor editor) {
        editor.selectRect(-100, -100, 100, 100);
        return editor.copy().orElseThrow();
    }

    private static Optional<LogicClip.Refusal> paste(LogicEditor editor, LogicClip clip) {
        return editor.paste(clip, new GridPoint(0, 20), model -> true);
    }

    @Test
    @DisplayName("Coller dans un plan vide importe la puce et les portes ; un seul Ctrl+Z annule tout")
    void acrossDesigns() {
        LogicClip clip = everything(source());
        LogicEditor target = new LogicEditor(LogicDesign.EMPTY);
        assertEquals(Optional.empty(), paste(target, clip));
        assertEquals(4, target.sheet().parts().size());
        assertEquals(new WireSegment(0, 20, 7, 20), target.sheet().wires().getFirst());
        assertTrue(target.design().chip("C").isPresent());
        assertEquals(2, target.design().gateModels().size());
        assertEquals(4, target.selectedParts().size());
        // Coller une seconde fois : repères renumérotés, puce partagée, nom de net gardé.
        assertEquals(Optional.empty(), paste(target, clip));
        assertEquals(1, target.design().chips().size());
        assertEquals(8, target.sheet().parts().stream().map(LogicPart::ref).distinct().count());
        assertEquals(2, target.sheet().parts().stream().filter(p -> p.element()
                .equals(new LogicElement.Label("x", 1))).count());
        target.undo();
        target.undo();
        assertEquals(LogicDesign.EMPTY, target.design());
    }

    @Test
    @DisplayName("Puce de même nom et de contenu différent : importée sous un autre nom")
    void conflictingChipIsRenamed() {
        LogicSheet other = new LogicSheet("C", List.of(part(new LogicElement.Input(1), 0, 0, "Q")), List.of());
        LogicEditor target = new LogicEditor(new LogicDesign(new LogicSheet("t", List.of(), List.of()),
                List.of(other), List.of(), Map.of()));
        assertEquals(Optional.empty(), paste(target, everything(source())));
        assertEquals(new LogicElement.Chip("C_2"), target.sheet().parts().get(1).element());
    }

    @Test
    @DisplayName("Refus : porte non permise, puce dans elle-même, horloge dans une puce, plan plein")
    void refusals() {
        LogicEditor source = source();
        LogicClip clip = everything(source);
        LogicEditor target = new LogicEditor(LogicDesign.EMPTY);
        assertEquals(Optional.of(LogicClip.Refusal.GATE),
                target.paste(clip, new GridPoint(0, 0), model -> model.equals(AND)));
        assertEquals(LogicDesign.EMPTY, target.design());

        source.openChip("C");
        assertEquals(Optional.of(LogicClip.Refusal.RECURSION), paste(source, clip));
        LogicEditor clocked = new LogicEditor(LogicDesign.EMPTY.withSheet(new LogicSheet("k",
                List.of(part(new LogicElement.Clock(1000), 0, 0, "CLK")), List.of())));
        assertEquals(Optional.of(LogicClip.Refusal.CLOCK), paste(source, everything(clocked)));

        LogicEditor full = new LogicEditor(LogicDesign.EMPTY.withSheet(new LogicSheet("f", java.util.stream.IntStream
                .range(0, LogicLimits.MAX_PARTS).mapToObj(i -> part(new LogicElement.Input(1), i % 32, i / 32, "I" + i))
                .toList(), List.of())));
        assertEquals(Optional.of(LogicClip.Refusal.LIMIT), paste(full, clip));
    }

    /** A → NON → Y, avec de vrais fils. */
    private static LogicEditor inverter() {
        return new LogicEditor(new LogicDesign(new LogicSheet("t", List.of(part(new LogicElement.Input(1), 0, 0, "A"),
                part(new LogicElement.Gate(NOT.id()), 10, 0, "U1"), part(new LogicElement.Output(1), 20, 0, "Y")),
                List.of(new WireSegment(0, 0, 7, 0), new WireSegment(13, 0, 20, 0))), List.of(), List.of(NOT),
                Map.of()));
    }

    @Test
    @DisplayName("Glisser une porte retrace ses fils en équerre et garde les connexions")
    void dragKeepsWires() {
        LogicEditor editor = inverter();
        editor.selectPart(1);
        assertTrue(editor.dragged(2, 5).sameConnections());
        assertTrue(editor.drag(2, 5));
        assertEquals(List.of(), LogicValidator.verify(editor.design()));
        assertEquals(4, editor.sheet().wires().size());
        editor.undo();
        assertEquals(inverter().design(), editor.design());
    }

    @Test
    @DisplayName("Sans les fils (M), ils restent ; un fil glissé garde ses voisins attachés")
    void moveWithoutWiresAndWireDrag() {
        LogicEditor editor = inverter();
        editor.selectPart(1);
        assertTrue(editor.move(0, 5));
        assertEquals(inverter().sheet().wires(), editor.sheet().wires());

        editor = inverter();
        editor.selectWire(0);
        assertTrue(editor.drag(0, 3));
        assertEquals(List.of(), LogicValidator.verify(editor.design()));
        assertEquals(1, editor.selectedWires().size());
    }

    @Test
    @DisplayName("Broches posées l'une sur l'autre : le glissé ajoute le fil qui manque")
    void dragAddsAWireBetweenTouchingPins() {
        LogicEditor editor = new LogicEditor(new LogicDesign(new LogicSheet("t", List.of(
                part(new LogicElement.Input(1), 7, 0, "A"), part(new LogicElement.Gate(NOT.id()), 10, 0, "U1"),
                part(new LogicElement.Output(1), 13, 0, "Y")), List.of()), List.of(), List.of(NOT), Map.of()));
        editor.selectPart(1);
        assertTrue(editor.drag(0, 4));
        assertEquals(List.of(), LogicValidator.verify(editor.design()));
        assertTrue(!editor.sheet().wires().isEmpty());
    }
}
