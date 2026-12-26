package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Simulations gardées pendant qu'on regarde l'intérieur d'une puce. */
class ParkedSessionsTest {

    private static final List<String> TOP = List.of();
    private static final List<String> ALU = List.of("ALU");
    private static final List<String> ADDER = List.of("ALU", "ADD");

    private static LogicDesign design(String name) {
        return new LogicDesign(new LogicSheet(name, List.of(), List.of()), List.of(), List.of(), Map.of());
    }

    private static ParkedSessions.Parked session(LogicDesign design) {
        CompiledLogic logic = SheetCompiler.compilePreview(design);
        return new ParkedSessions.Parked(logic, new LogicSession(logic));
    }

    @Test
    @DisplayName("Descendre de deux niveaux puis remonter rend chaque simulation, là où elle en était")
    void parentsComeBack() {
        LogicDesign design = design("CPU");
        ParkedSessions parked = new ParkedSessions();
        ParkedSessions.Parked top = session(design);
        ParkedSessions.Parked alu = session(design);
        top.session().advance(1_000, 10);
        parked.park(design, TOP, ALU, top);
        parked.park(design, ALU, ADDER, alu);
        parked.park(design, ADDER, ALU, session(design));
        assertSame(alu, parked.resume(design, ALU).orElseThrow());
        parked.park(design, ALU, TOP, alu);
        assertSame(top, parked.resume(design, TOP).orElseThrow());
        assertEquals(1_000, top.session().timePs());
        assertTrue(parked.resume(design, TOP).isEmpty(), "rendue une seule fois");
        assertTrue(parked.resume(design, ALU).isEmpty(), "une feuille quittée vers le haut n'est pas gardée");
    }

    @Test
    @DisplayName("Un plan modifié repart de zéro")
    void changedDesignStartsAgain() {
        LogicDesign before = design("CPU");
        LogicDesign after = design("CPU2");
        ParkedSessions parked = new ParkedSessions();
        parked.park(before, TOP, ALU, session(before));
        assertTrue(parked.resume(after, TOP).isEmpty());
        parked.park(after, ALU, ADDER, session(after));
        assertTrue(parked.resume(after, TOP).isEmpty(), "simulation d'un autre plan");
    }
}
