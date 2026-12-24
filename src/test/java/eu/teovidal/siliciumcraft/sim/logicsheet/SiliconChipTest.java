package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.CompiledLogicBoard;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/** Une puce de silicium dans un plan : import, verrou, vitesse et pièces à souder. */
class SiliconChipTest {

    /** Additionneur 4 bits : quatre fois la puce « FA ». */
    private static final LogicDesign ADDER = SheetDrawing.adder().design("ADD4");
    /** Compteur : il contient ADD4, qui contient FA, et une horloge. */
    private static final LogicDesign COUNTER = SheetDrawing.counter().design("CNT");

    private static LogicDesign board(LogicDesign library, String... chips) {
        SheetDrawing drawing = new SheetDrawing(library.chips().toArray(LogicSheet[]::new));
        for (int i = 0; i < chips.length; i++) {
            drawing.add("U" + i, new LogicElement.Chip(chips[i]));
        }
        return library.withSheet(drawing.design("carte").sheet());
    }

    @Test
    @DisplayName("Import : la puce garde son identité, son horloge devient une entrée")
    void importKeepsIdentity() {
        ChipLibrary.Import result = ChipLibrary.importSilicon(LogicDesign.EMPTY, COUNTER, Lithography.T2);
        LogicDesign design = result.design();

        assertEquals("CNT", result.chipName());
        assertEquals(Map.of("CNT", Lithography.T2), design.silicon());
        assertEquals(Set.of("CNT", "ADD4", "FA"), design.etchedChips());
        assertEquals(DieReport.of(COUNTER).fingerprint(), Fingerprint.silicon(design, "CNT"));
        assertTrue(design.chip("CNT").orElseThrow().parts().stream()
                .noneMatch(part -> part.element() instanceof LogicElement.Clock));
        assertEquals(design, ChipLibrary.importSilicon(design, COUNTER, Lithography.T2).design());
    }

    @Test
    @DisplayName("Brouillon jamais posé : ni importé, ni compilé, ni dans l'empreinte")
    void ignoresDrafts() {
        // Un fil pend entre une entrée d'un bit et une sortie de quatre : ce sous-circuit ne compile pas.
        LogicSheet draft = new LogicSheet("BROUILLON", List.of(
                new LogicPart(new LogicElement.Input(1), 0, 0, Orientation.R0, "A"),
                new LogicPart(new LogicElement.Output(4), 10, 0, Orientation.R0, "Y")),
                List.of(new WireSegment(0, 0, 10, 0)));
        List<LogicSheet> chips = new ArrayList<>(ADDER.chips());
        chips.add(draft);
        LogicDesign drafted = ADDER.withChips(chips);

        assertThrows(ErcException.class, () -> SheetCompiler.compile(drafted));
        assertEquals(Fingerprint.silicon(ADDER), Fingerprint.silicon(drafted));
        assertEquals(CompiledLogicBoard.compileDie(ADDER).netlist().gates().size(),
                CompiledLogicBoard.compileDie(drafted).netlist().gates().size());
        LogicDesign once = ChipLibrary.importSilicon(LogicDesign.EMPTY, drafted, Lithography.T1).design();
        assertTrue(once.chip("BROUILLON").isEmpty());
        assertEquals(once, ChipLibrary.importSilicon(once, drafted, Lithography.T1).design());
    }

    @Test
    @DisplayName("Le même dessin en transistors, en T1 et en T2 : trois feuilles distinctes")
    void sameDrawingDifferentTechnology() {
        LogicDesign discrete = ChipLibrary.importChip(LogicDesign.EMPTY, ADDER).design();
        ChipLibrary.Import first = ChipLibrary.importSilicon(discrete, ADDER, Lithography.T1);
        ChipLibrary.Import second = ChipLibrary.importSilicon(first.design(), ADDER, Lithography.T2);

        assertEquals("ADD4_2", first.chipName());
        assertEquals("ADD4_3", second.chipName());
        LogicDesign design = second.design();
        // L'additionneur complet modifiable n'est pas celui des puces.
        assertFalse(design.etchedChips().contains("FA"));
        assertTrue(design.etchedChips().contains("FA_2"));
        assertEquals(Fingerprint.silicon(design, "ADD4_2"), Fingerprint.silicon(design, "ADD4_3"));
    }

    @Test
    @DisplayName("Un plan qui contient déjà une puce : elle le reste, sauf si on grave le tout")
    void nestedSilicon() {
        LogicDesign plan = board(ChipLibrary.importSilicon(LogicDesign.EMPTY, ADDER, Lithography.T1).design(),
                "ADD4");
        assertEquals(Map.of("ADD4", Lithography.T1),
                ChipLibrary.importChip(LogicDesign.EMPTY, plan).design().silicon());
        assertEquals(Map.of("carte", Lithography.T3),
                ChipLibrary.importSilicon(LogicDesign.EMPTY, plan, Lithography.T3).design().silicon());
        // Gravé, il compte tous ses transistors, y compris ceux de la puce qu'il contenait.
        assertEquals(DieReport.of(ADDER).transistors(), DieReport.of(plan).transistors());
    }

    @Test
    @DisplayName("Pièces : une puce compte pour une, le reste en transistors")
    void partsList() {
        LogicDesign library = ChipLibrary.importSilicon(
                ChipLibrary.importChip(LogicDesign.EMPTY, ADDER).design(), ADDER, Lithography.T1).design();
        PartsList parts = PartsList.of(board(library, "ADD4", "ADD4_2", "ADD4_2"));

        assertEquals(PartsList.of(ADDER).discrete(), parts.discrete());
        assertEquals(4 * 5, parts.discreteGates()); // 4 additionneurs complets de 5 portes
        assertEquals(List.of(new PartsList.Chips(new ChipKey(DieReport.of(ADDER).fingerprint(), Lithography.T1),
                "ADD4_2", 2, DieReport.of(ADDER).pins())), parts.chips());
        assertEquals(DieReport.of(ADDER).transistors() + 2, parts.total());
        assertEquals(Bom.EMPTY, PartsList.of(board(library, "ADD4_2")).discrete());
    }

    @Test
    @DisplayName("Vitesse : portes internes accélérées, portes reliées à une broche inchangées")
    void onlyInnerGatesAreFaster() {
        LogicDesign chip = ChipLibrary.importSilicon(LogicDesign.EMPTY, ADDER, Lithography.T2).design();
        LogicDesign plain = ChipLibrary.importChip(LogicDesign.EMPTY, ADDER).design();
        GateSpecs scaled = Lithography.T2.scale().apply(SheetDrawing.SPECS);
        Predicate<Gate> drivesPin = gate -> gate.name().endsWith("/X2") // les bits de somme
                || gate.name().endsWith("FA3/U3"); // la retenue finale

        List<Gate> gates = gatesOf(chip);
        assertEquals(20, gates.size());
        for (Gate gate : gates) {
            assertEquals(drivesPin.test(gate) ? SheetDrawing.SPECS : scaled, gate.specs(), gate.name());
        }
        assertTrue(gatesOf(plain).stream().allMatch(gate -> gate.specs().equals(SheetDrawing.SPECS)));

        // Vu de l'intérieur, l'aperçu donne les mêmes vitesses.
        LogicEditor editor = new LogicEditor(chip);
        editor.openChip("ADD4");
        List<Gate> inside = SheetCompiler.compile(editor.view(), editor.scale(), false).netlist().gates();
        assertEquals(gates.stream().map(Gate::specs).toList(), inside.stream().map(Gate::specs).toList());
    }

    /** Le plan « une seule puce ADD4, tous ses ports ramenés sur la feuille ». */
    private static List<Gate> gatesOf(LogicDesign library) {
        SheetDrawing drawing = new SheetDrawing(library.chips().toArray(LogicSheet[]::new));
        LogicPart a = drawing.add("A", new LogicElement.Input(4));
        LogicPart b = drawing.add("B", new LogicElement.Input(4));
        LogicPart carryIn = drawing.add("CI", new LogicElement.Input(1));
        LogicPart sum = drawing.add("S", new LogicElement.Output(4));
        LogicPart carryOut = drawing.add("CO", new LogicElement.Output(1));
        LogicPart chip = drawing.add("U", new LogicElement.Chip("ADD4"));
        List<LogicPin> pins = LogicSymbols.pins(chip.element(), library);
        for (LogicPart port : List.of(a, b, carryIn)) {
            drawing.connect(port, 0, chip, indexOf(pins, port.ref()));
        }
        for (LogicPart port : List.of(sum, carryOut)) {
            drawing.connect(chip, indexOf(pins, port.ref()), port, 0);
        }
        return SheetCompiler.compile(library.withSheet(drawing.design("carte").sheet())).netlist().gates();
    }

    private static int indexOf(List<LogicPin> pins, String name) {
        return pins.stream().map(LogicPin::name).toList().indexOf(name);
    }

    @Test
    @DisplayName("Éditeur : une puce se regarde mais ne se modifie pas ; rien ne perd la marque")
    void editorLocksSilicon() {
        LogicDesign start = board(ChipLibrary.importSilicon(LogicDesign.EMPTY, ADDER, Lithography.T1).design(),
                "ADD4");
        LogicEditor editor = new LogicEditor(start);
        GridPoint free = new GridPoint(100, 100);

        assertFalse(editor.isReadOnly());
        assertTrue(editor.openChip("ADD4") && editor.isReadOnly());
        assertFalse(editor.place(new LogicElement.Input(1), free, Orientation.R0));
        assertFalse(editor.setName("AUTRE"));
        assertTrue(editor.openChip("FA") && editor.isReadOnly());
        assertFalse(editor.addWire(free, new GridPoint(110, 100), true));
        editor.selectPart(0);
        assertFalse(editor.delete());
        assertEquals(start, editor.design());

        editor.up();
        editor.up();
        assertTrue(editor.place(new LogicElement.Input(1), free, Orientation.R0));
        assertTrue(editor.createChip("libre") && editor.setName("renommée"));
        assertEquals(start.silicon(), editor.design().silicon());
        editor.undo();
        editor.undo();
        editor.undo();
        assertEquals(start, editor.design());
    }

    @Test
    @DisplayName("Empreinte d'une carte : elle dépend du tier, et ne change pas sans silicium")
    void boardFingerprint() {
        LogicDesign plan = board(ChipLibrary.importSilicon(LogicDesign.EMPTY, ADDER, Lithography.T1).design(),
                "ADD4");
        LogicDesign finer = new LogicDesign(plan.sheet(), plan.chips(), plan.gateModels(),
                Map.of("ADD4", Lithography.T2));
        assertNotEquals(Fingerprint.of(plan, Pinout.EMPTY), Fingerprint.of(finer, Pinout.EMPTY));
        assertNotEquals(Fingerprint.of(plan, Pinout.EMPTY), Fingerprint.of(plan.withoutSilicon(), Pinout.EMPTY));
    }

    @Test
    @DisplayName("Marque sur une feuille absente : plan refusé")
    void unknownSilicon() {
        LogicDesign forged = new LogicDesign(ADDER.sheet(), ADDER.chips(), ADDER.gateModels(),
                Map.of("absente", Lithography.T1));
        assertTrue(LogicValidator.validate(forged).stream()
                .anyMatch(issue -> issue.code() == ErcIssue.Code.UNKNOWN_KIND));
    }
}
