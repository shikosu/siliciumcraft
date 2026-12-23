package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Tests de l'état d'édition logique, et de l'aperçu d'un circuit inachevé. */
class LogicEditorTest {

    private static final GateModel NOT = new GateModel(new UUID(0, 1), "inv", GateType.NOT, 1,
            GateSpecs.combinational(10_000, 1.0e-12, 1.0e-7, 4), Bom.EMPTY);

    private final LogicEditor editor = new LogicEditor(LogicDesign.EMPTY);

    private boolean place(LogicElement element, int x, int y) {
        return editor.place(element, new GridPoint(x, y), Orientation.R0);
    }

    /** Entrée A → inverseur → sortie Y, en ligne. */
    private void inverter() {
        place(new LogicElement.Input(1), 0, 0);
        editor.placeGate(NOT, new GridPoint(10, 0), Orientation.R0);
        place(new LogicElement.Output(1), 20, 0);
        editor.addWire(new GridPoint(0, 0), new GridPoint(7, 0), true);
        editor.addWire(new GridPoint(13, 0), new GridPoint(20, 0), true);
    }

    private List<String> refs() {
        return editor.sheet().parts().stream().map(LogicPart::ref).toList();
    }

    @Test
    @DisplayName("Repères automatiques, renommage, et refus d'un nom déjà pris")
    void automaticRefs() {
        place(new LogicElement.Input(1), 0, 0);
        place(new LogicElement.Input(4), 0, 4);
        place(new LogicElement.Output(1), 9, 0);
        place(new LogicElement.Output(1), 9, 4);
        place(new LogicElement.Clock(500), 0, 8);
        assertEquals(List.of("A", "B", "Y", "Y1", "CLK"), refs());
        assertFalse(editor.setRef(1, "A"));
        assertFalse(editor.setRef(1, "un_nom_trop_long_")); // 17 caractères, 16 au plus
        assertTrue(editor.setRef(1, "DATA"));
        assertEquals("DATA", refs().get(1));
    }

    @Test
    @DisplayName("Le modèle d'une porte suit la porte : ajouté à la pose, retiré avec elle")
    void gateModels() {
        editor.placeGate(NOT, new GridPoint(0, 0), Orientation.R0);
        editor.placeGate(NOT, new GridPoint(9, 0), Orientation.R0);
        assertEquals(List.of(NOT), editor.design().gateModels());
        editor.selectRect(-5, -5, 20, 5);
        assertTrue(editor.delete());
        assertEquals(List.of(), editor.design().gateModels());
        editor.undo();
        assertEquals(2, editor.sheet().parts().size());
    }

    @Test
    @DisplayName("Déplacer un composant ne déplace pas les fils ; dupliquer renomme")
    void moveAndDuplicate() {
        inverter();
        var wires = editor.sheet().wires();
        editor.selectPart(1);
        assertTrue(editor.move(0, 4));
        assertEquals(wires, editor.sheet().wires());
        assertTrue(editor.duplicate());
        assertEquals("U2", editor.sheet().parts().getLast().ref());
    }

    @Test
    @DisplayName("Valeurs hors bornes refusées")
    void bounds() {
        place(new LogicElement.Constant(4, 3), 0, 0);
        assertFalse(editor.setElement(0, new LogicElement.Constant(4, 16)));
        assertFalse(editor.setElement(0, new LogicElement.Constant(33, 0)));
        assertTrue(editor.setElement(0, new LogicElement.Constant(8, 200)));
        assertFalse(place(new LogicElement.Chip("absente"), 0, 9));
    }

    @Test
    @DisplayName("Sous-circuits : entrer, refuser la récursion, renommer partout, remonter")
    void chips() {
        assertTrue(editor.createChip("FA"));
        assertFalse(editor.createChip("FA"));
        assertFalse(editor.createChip(" "));
        assertTrue(editor.createChip("ADD"));
        assertTrue(editor.openChip("ADD"));
        assertTrue(place(new LogicElement.Chip("FA"), 0, 0));
        assertFalse(editor.canPlaceChip("ADD"));
        assertFalse(place(new LogicElement.Chip("ADD"), 0, 9));
        assertFalse(place(new LogicElement.Clock(500), 0, 9), "horloge dans une puce");
        editor.up();
        editor.openChip("FA");
        assertFalse(editor.canPlaceChip("ADD"), "récursion indirecte");
        assertTrue(editor.setName("FA1"));
        assertEquals("FA1", editor.sheet().name());
        assertEquals(new LogicElement.Chip("FA1"),
                editor.design().chip("ADD").orElseThrow().parts().getFirst().element());
        editor.up();
        assertTrue(editor.isTop());
    }

    @Test
    @DisplayName("Annuler la création d'une puce ouverte ramène à la feuille principale")
    void undoClosesMissingChip() {
        editor.createChip("X");
        editor.openChip("X");
        editor.undo();
        assertTrue(editor.isTop());
    }

    @Test
    @DisplayName("Aperçu d'un circuit inachevé : les fils sans pilote valent Z, la sortie X")
    void previewOfUnfinishedCircuit() {
        editor.placeGate(NOT, new GridPoint(10, 0), Orientation.R0);
        place(new LogicElement.Output(1), 20, 0);
        editor.addWire(new GridPoint(13, 0), new GridPoint(20, 0), true);
        assertEquals(List.of(), LogicValidator.validate(editor.design()), "s'enregistre inachevé");
        assertFalse(LogicValidator.verify(editor.design()).isEmpty(), "mais ne se fabrique pas");

        CompiledLogic logic = SheetCompiler.compilePreview(editor.design());
        LogicSession session = new LogicSession(logic);
        assertTrue(session.advance(100_000, 1000));
        int input = logic.nets().netAt(new GridPoint(7, 0)).orElseThrow();
        int output = logic.nets().netAt(new GridPoint(20, 0)).orElseThrow();
        assertEquals(List.of(Signal.Z), session.signals(input));
        assertEquals(List.of(Signal.X), session.signals(output));
    }

    @Test
    @DisplayName("En pause, settle propage une entrée ; stepEdge avance d'un front d'horloge")
    void settleAndStep() {
        inverter();
        place(new LogicElement.Clock(1_000_000), 0, 8);
        place(new LogicElement.Output(1), 20, 8);
        editor.addWire(new GridPoint(0, 8), new GridPoint(20, 8), true);
        CompiledLogic logic = SheetCompiler.compilePreview(editor.design());
        LogicSession session = new LogicSession(logic);
        int y = logic.nets().netAt(new GridPoint(20, 0)).orElseThrow();
        int clock = logic.nets().netAt(new GridPoint(20, 8)).orElseThrow();

        session.settle(1000);
        assertEquals(List.of(Signal.HIGH), session.signals(y));
        session.setInput("A", 1, 1);
        session.settle(1000);
        assertEquals(List.of(Signal.LOW), session.signals(y));
        assertEquals(List.of(Signal.LOW), session.signals(clock));
        assertTrue(session.stepEdge(1000));
        assertEquals(List.of(Signal.HIGH), session.signals(clock));
        assertTrue(session.stepEdge(1000));
        assertEquals(List.of(Signal.LOW), session.signals(clock));
    }
}
