package eu.teovidal.siliciumcraft.sim.logicsheet;

import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.NOT;
import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.SPECS;
import static eu.teovidal.siliciumcraft.sim.logicsheet.SheetDrawing.model;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Tests des feuilles logiques : dessin → netlist → simulation, bus, sous-circuits et refus. */
class LogicSheetTest {

    private static final long NS = 1_000;
    private static final int BUDGET = 100_000;

    /** @return le premier (et seul) code d'erreur du plan */
    private static Code onlyIssue(LogicDesign design) {
        List<ErcIssue> issues = LogicValidator.verify(design);
        assertEquals(1, issues.size(), issues.toString());
        return issues.getFirst().code();
    }

    private static long read(LogicSession session, CompiledLogic logic, SheetDrawing drawing, String ref) {
        LogicPart part = drawing.parts.stream().filter(p -> p.ref().equals(ref)).findFirst().orElseThrow();
        return session.value(logic.wiresAt(part.origin()));
    }

    @Test
    @DisplayName("Additionneur 4 bits dessiné, avec bus et sous-circuit : les 512 cas")
    void drawnAdderAddsEverything() {
        SheetDrawing drawing = SheetDrawing.adder();
        LogicDesign design = drawing.design("adder");
        assertEquals(List.of(), LogicValidator.verify(design));
        CompiledLogic logic = SheetCompiler.compile(design);
        assertEquals(20, logic.netlist().gates().size(), "4 × 5 portes");
        LogicSession session = new LogicSession(logic);

        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                for (int carry = 0; carry < 2; carry++) {
                    session.setInput("A", 4, a);
                    session.setInput("B", 4, b);
                    session.setInput("CI", 1, carry);
                    assertTrue(session.advance(1_000 * NS, BUDGET));
                    long result = read(session, logic, drawing, "S")
                            + 16 * read(session, logic, drawing, "CO");
                    assertEquals(a + b + carry, result, a + " + " + b + " + " + carry);
                }
            }
        }
    }

    /*
     * Compteur 4 bits synchrone (jalon MVP) : Q ← (Q + 1)·/RST à chaque front montant.
     * La remise à zéro est nécessaire : les bascules démarrent à X.
     */
    @Test
    @DisplayName("Compteur 4 bits dessiné : compte de 0 à 15 et reboucle")
    void drawnCounterCounts() {
        SheetDrawing d = SheetDrawing.counter();
        LogicDesign design = d.design("counter");
        assertEquals(List.of(), LogicValidator.verify(design));
        CompiledLogic logic = SheetCompiler.compile(design);
        LogicSession session = new LogicSession(logic);

        assertTrue(session.advance(400 * NS, BUDGET));
        assertEquals(-1, read(session, logic, d, "Q"), "indéterminé avant la remise à zéro");
        session.setInput("RST", 1, 1);
        assertTrue(session.advance(500 * NS, BUDGET)); // t = 900 ns, après le front de 500 ns
        assertEquals(0, read(session, logic, d, "Q"));
        session.setInput("RST", 1, 0);
        for (int count = 1; count <= 20; count++) {
            assertTrue(session.advance(1_000 * NS, BUDGET));
            assertEquals(count % 16, read(session, logic, d, "Q"));
        }
    }

    @Test
    @DisplayName("Horloge plus rapide que le budget : la simulation rend la main")
    void fastClockCannotBlockTheGame() {
        SheetDrawing d = new SheetDrawing();
        LogicPart clock = d.add("CLK", new LogicElement.Clock(1));
        d.connect(clock, 0, d.gate("N1", NOT), 0);
        LogicSession session = new LogicSession(SheetCompiler.compile(d.design("fast")));

        assertFalse(session.advance(1_000_000 * NS, 10_000));
        assertTrue(session.timePs() > 0);
    }

    @Test
    @DisplayName("Conflit : deux sorties opposées sur un même fil donnent X")
    void opposedOutputsConflict() {
        SheetDrawing d = new SheetDrawing();
        LogicPart a = d.add("A", new LogicElement.Input(1));
        LogicPart n1 = d.gate("N1", NOT);
        LogicPart n2 = d.gate("N2", NOT);
        LogicPart y = d.add("Y", new LogicElement.Output(1));
        d.connect(a, 0, n1, 0).connect(n1, -1, n2, 0).connect(n1, -1, y, 0).connect(n2, -1, y, 0);
        CompiledLogic logic = SheetCompiler.compile(d.design("conflict"));
        LogicSession session = new LogicSession(logic);
        session.advance(1_000 * NS, 1_000);

        // N2 lit sa propre sortie : 1 d'un côté, son inverse de l'autre.
        assertEquals(List.of(Signal.X), session.signals(logic.nets().netAt(y.origin()).orElseThrow()));
    }

    @Test
    @DisplayName("Refus : largeurs différentes, récursion, entrées en court-circuit, puce absente")
    void validatorRejectsBadDesigns() {
        SheetDrawing widths = new SheetDrawing();
        widths.connect(widths.add("A", new LogicElement.Input(4)), 0,
                widths.add("Y", new LogicElement.Output(8)), 0);
        assertEquals(Code.WIDTH_MISMATCH, onlyIssue(widths.design("w")));

        // La puce « LOOP » se contient elle-même.
        SheetDrawing inside = new SheetDrawing(new LogicSheet("LOOP", List.of(), List.of()));
        inside.add("U1", new LogicElement.Chip("LOOP"));
        SheetDrawing recursive = new SheetDrawing(inside.design("LOOP").sheet());
        recursive.add("U1", new LogicElement.Chip("LOOP"));
        assertEquals(Code.BAD_CIRCUIT, onlyIssue(recursive.design("r")));

        SheetDrawing shorted = new SheetDrawing();
        LogicPart y = shorted.add("Y", new LogicElement.Output(1));
        shorted.connect(shorted.add("A", new LogicElement.Input(1)), 0, y, 0);
        shorted.connect(shorted.add("B", new LogicElement.Input(1)), 0, y, 0);
        assertEquals(Code.SHORTED_PORTS, onlyIssue(shorted.design("s")));

        SheetDrawing missing = new SheetDrawing();
        missing.add("U1", new LogicElement.Chip("absent"));
        assertEquals(Code.UNKNOWN_KIND, onlyIssue(missing.design("m")));

        SheetDrawing wide = new SheetDrawing();
        wide.add("A", new LogicElement.Input(33));
        assertEquals(Code.BAD_VALUE, onlyIssue(wide.design("b")));

        // Porte forgée sans retard : elle ferait tourner une boucle sans que le temps avance.
        GateModel instant = model(9, GateType.NOT, 1, GateSpecs.combinational(0, 0.0, 0.0, 1));
        assertEquals(Code.BAD_VALUE, onlyIssue(new LogicDesign(new LogicSheet("ok", List.of(), List.of()),
                List.of(), List.of(instant), Map.of())));
    }

    @Test
    @DisplayName("Nom d'une porte : tout ce que le banc accepte, « A/B » compris")
    void gateModelNameCanContainSlash() {
        GateModel model = new GateModel(NOT.id(), "A/B #1", GateType.NOT, 1, SPECS, Bom.EMPTY);
        LogicDesign design = new LogicDesign(new LogicSheet("ok", List.of(), List.of()), List.of(),
                List.of(model), Map.of());
        assertEquals(List.of(), LogicValidator.verify(design));

        // Pour une feuille, « / » reste réservé aux chemins.
        assertEquals(Code.BAD_NAME, onlyIssue(new LogicDesign(new LogicSheet("A/B", List.of(), List.of()),
                List.of(), List.of(), Map.of())));
    }

    @Test
    @DisplayName("Chaque type de porte a un symbole et le bon nombre de broches")
    void everyGateHasPinsAndSymbol() {
        for (GateType type : GateType.values()) {
            for (int inputs = type.minInputs(); inputs <= type.maxInputs(); inputs++) {
                GateModel model = model(9, type, inputs, SPECS);
                LogicDesign design = new LogicDesign(new LogicSheet("", List.of(), List.of()),
                        List.of(), List.of(model), Map.of());
                LogicPart part = new LogicPart(new LogicElement.Gate(model.id()), 0, 0,
                        Orientation.R0, "U1");

                assertEquals(inputs + 1, LogicSymbols.pins(part.element(), design).size());
                assertFalse(LogicSymbols.symbol(part, design).isEmpty());
            }
        }
    }
}
