package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Sous-circuit de pur câblage : il soude les deux fils du parent ; les courts-circuits restent vus. */
class PassThroughTest {

    private static LogicPart part(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private static LogicPart label(String name, int x, int y, String ref) {
        return part(new LogicElement.Label(name, 1), x, y, ref);
    }

    /** I → O, directement. Broches de la puce posée en (x, y) : I en (x − 3, y), O en (x + 3, y). */
    private static final LogicSheet WIRE = new LogicSheet("WIRE",
            List.of(part(new LogicElement.Input(1), 0, 0, "I"), part(new LogicElement.Output(1), 10, 0, "O"),
                    label("n", 0, 0, "L1"), label("n", 10, 0, "L2")), List.of());

    private static LogicDesign design(LogicPart... parts) {
        return new LogicDesign(new LogicSheet("t", List.of(parts), List.of()), List.of(WIRE), List.of(NOT),
                Map.of());
    }

    @Test
    @DisplayName("Une entrée passe à travers la puce jusqu'à la porte et la sortie")
    void passesThrough() {
        LogicDesign design = design(part(new LogicElement.Input(1), -3, 0, "A"),
                part(new LogicElement.Chip("WIRE"), 0, 0, "U1"), label("x", 3, 0, "L1"), label("x", 17, 0, "L2"),
                part(new LogicElement.Gate(NOT.id()), 20, 0, "U2"), part(new LogicElement.Output(1), 23, 0, "Y"),
                label("x", 30, 9, "L3"), part(new LogicElement.Output(1), 30, 9, "Z"));
        assertEquals(List.of(), LogicValidator.verify(design));
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);
        for (int a : new int[] {1, 0, 1}) {
            session.setInput("A", 1, a);
            assertTrue(session.advance(100_000, 1000));
            assertEquals(1 - a, session.value(logic.wiresAt(new GridPoint(23, 0))));
            assertEquals(a, session.value(logic.wiresAt(new GridPoint(30, 9))));
        }
    }

    @Test
    @DisplayName("Deux entrées, ou une entrée et une constante, soudées par la puce : court-circuit")
    void shortsAreStillRefused() {
        for (LogicElement other : new LogicElement[] {new LogicElement.Input(1), new LogicElement.Constant(1, 0)}) {
            LogicDesign design = design(part(new LogicElement.Input(1), -3, 0, "A"),
                    part(new LogicElement.Chip("WIRE"), 0, 0, "U1"), part(other, 3, 0, "B"));
            assertEquals(Code.SHORTED_PORTS, LogicValidator.verify(design).getFirst().code(), other.toString());
        }
    }

    @Test
    @DisplayName("Une porte qui force une entrée à travers la puce donne X, comme sans la puce")
    void gateAgainstInputConflicts() {
        LogicDesign design = design(part(new LogicElement.Input(1), -3, 0, "A"),
                part(new LogicElement.Chip("WIRE"), 0, 0, "U1"), label("y", 3, 0, "L1"), label("y", 23, 8, "L2"),
                part(new LogicElement.Constant(1, 0), 17, 8, "K1"),
                part(new LogicElement.Gate(NOT.id()), 20, 8, "U2"));
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);
        session.setInput("A", 1, 0); // la porte sort 1
        assertTrue(session.advance(100_000, 1000));
        int net = logic.nets().netAt(new GridPoint(3, 0)).orElseThrow();
        assertTrue(session.isInConflict(net));
    }
}
