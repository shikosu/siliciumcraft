package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.CompiledLogicBoard;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Un défaut enfoui montre la pièce de la feuille affichée et le chemin jusqu'à lui. */
class PartPathTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static LogicSheet sheet(String name, LogicPart... parts) {
        return new LogicSheet(name, List.of(parts), List.of());
    }

    /** « top » pose A en U3, et A pose {@code inner} en U7. */
    private static LogicDesign nested(LogicSheet inner, GateModel... models) {
        LogicSheet a = sheet("A", part(new LogicElement.Chip(inner.name()), 0, 0, "U7"));
        return new LogicDesign(sheet("top", part(new LogicElement.Chip("A"), 40, 8, "U3")), List.of(inner, a),
                List.of(models), Map.of());
    }

    private static ErcIssue issue(Runnable action) {
        return assertThrows(ErcException.class, action::run).issue();
    }

    private static void assertAt(ErcIssue issue, Code code, String path) {
        assertEquals(code, issue.code(), issue.toString());
        assertEquals(path, issue.path(), issue.toString());
        assertEquals(new GridPoint(40, 8), issue.at(), issue.toString());
    }

    @Test
    @DisplayName("Largeurs, court-circuit et fil sans source au fond d'un sous-circuit")
    void compileErrorsAreLocated() {
        LogicDesign width = nested(sheet("B", part(new LogicElement.Label("n", 4), 0, 0, "L1"),
                part(new LogicElement.Label("n", 8), 5, 0, "L2")));
        assertAt(issue(() -> SheetCompiler.compile(width)), Code.WIDTH_MISMATCH, "U3 › U7 › L2");
        assertAt(LogicValidator.verify(width).getFirst(), Code.WIDTH_MISMATCH, "U3 › U7 › L2");

        LogicDesign shorted = nested(sheet("B", part(new LogicElement.Input(1), 0, 0, "I"),
                part(new LogicElement.Constant(1, 0), 0, 0, "K1")));
        assertAt(issue(() -> SheetCompiler.compile(shorted)), Code.SHORTED_PORTS, "U3 › U7 › K1");

        LogicDesign open = nested(sheet("B", part(new LogicElement.Gate(NOT.id()), 0, 0, "U1")), NOT);
        ErcIssue undriven = issue(() -> SheetCompiler.compile(open));
        assertAt(undriven, Code.UNDRIVEN, "U3 › U7 › U1");
        assertEquals("", undriven.detail(), "aucun nom interne");
    }

    @Test
    @DisplayName("Plan forgé pour contenir des milliers de défauts : contrôle rapide, liste plafonnée")
    void forgedPlanIsCheckedQuickly() {
        List<LogicPart> ports = new ArrayList<>();
        for (int i = 0; i < LogicLimits.MAX_PARTS; i++) {
            ports.add(part(new LogicElement.Input(1), i % 32, i / 32, "I" + i));
        }
        List<LogicPart> copies = new ArrayList<>();
        for (int i = 0; i < LogicLimits.MAX_PARTS - 1; i++) {
            copies.add(part(new LogicElement.Chip("B"), i % 32, i / 32, "U" + i));
        }
        int outside = LogicLimits.MAX_COORDINATE + 1;
        List<WireSegment> wires = new ArrayList<>();
        for (int i = 0; i < LogicLimits.MAX_WIRES; i++) {
            wires.add(new WireSegment(new GridPoint(outside, i), new GridPoint(outside + 1, i)));
        }
        LogicDesign forged = new LogicDesign(sheet("top", part(new LogicElement.Chip("E"), 40, 8, "U3")),
                List.of(new LogicSheet("B", ports, List.of()), new LogicSheet("E", copies, wires)),
                List.of(), Map.of());
        // 14 s avant le plafond ; quelques millisecondes depuis. La marge évite un test capricieux.
        List<ErcIssue> issues = assertTimeout(Duration.ofSeconds(1), () -> LogicValidator.validate(forged));
        assertEquals(LogicValidator.MAX_ISSUES, issues.size());
        assertAt(issues.getFirst(), Code.OUT_OF_SHEET, "U3");
    }

    @Test
    @DisplayName("Sortance dépassée dans une copie d'un sous-circuit : pièce et chemin, pas un nom interne")
    void fanOutIsLocated() {
        GateModel weak = SheetDrawing.model(9, eu.teovidal.siliciumcraft.sim.logic.GateType.NOT, 1,
                eu.teovidal.siliciumcraft.sim.logic.GateSpecs.combinational(1000, 0, 0, 2));
        // U1 pilote les trois copies de U2.
        LogicSheet inner = sheet("B", part(new LogicElement.Constant(1, 0), -3, 0, "K1"),
                part(new LogicElement.Gate(weak.id()), 0, 0, "U1"),
                part(new LogicElement.Label("n", 1), 3, 0, "L1"), part(new LogicElement.Label("n", 1), 17, 0, "L2"),
                part(new LogicElement.Gate(weak.id(), new Repeat(3, List.of("1"))), 20, 0, "U2"));
        ErcIssue issue = issue(() -> CompiledLogicBoard.compileDie(nested(inner, weak)));
        assertAt(issue, Code.FAN_OUT, "U3 › U7 › U1");
        assertEquals("3 > 2", issue.detail());
    }

    @Test
    @DisplayName("Récursion et puce en l'air")
    void recursionAndDrafts() {
        LogicDesign recursive = nested(sheet("B", part(new LogicElement.Chip("A"), 0, 0, "U9")));
        ErcIssue issue = issue(() -> SheetCompiler.compile(recursive));
        assertEquals(Code.BAD_CIRCUIT, issue.code());
        assertEquals(new GridPoint(40, 8), issue.at());
        assertEquals("U3 › U7 › U9", issue.path());
    }
}
