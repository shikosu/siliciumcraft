package eu.teovidal.siliciumcraft.sim.logicsheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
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

    private static final GateSpecs SPECS = GateSpecs.combinational(10 * NS, 1.0e-12, 1.0e-7, 50);
    private static final GateModel NOT = model(1, GateType.NOT, 1, SPECS);
    private static final GateModel AND = model(2, GateType.AND, 2, SPECS);
    private static final GateModel OR = model(3, GateType.OR, 2, SPECS);
    private static final GateModel XOR = model(4, GateType.XOR, 2, SPECS);
    private static final GateModel FLIP_FLOP = model(5, GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5 * NS, 20 * NS, 1.0e-12, 1.0e-7, 50));
    private static final List<GateModel> MODELS = List.of(NOT, AND, OR, XOR, FLIP_FLOP);

    private static GateModel model(int id, GateType type, int inputs, GateSpecs specs) {
        return new GateModel(new UUID(0, id), type.name(), type, inputs, specs, Bom.EMPTY);
    }

    /**
     * Dessine une feuille sans se soucier du placement : chaque élément a ses propres lignes, et
     * chaque liaison ses propres couloirs, donc deux fils ne se touchent jamais par accident.
     * <pre>
     *   sortie ───┐ couloir de droite
     *   ┌─────────┘ ligne réservée à la liaison
     *   └──── entrée
     * </pre>
     */
    private static final class Drawing {
        final List<LogicSheet> chips;
        final List<LogicPart> parts = new ArrayList<>();
        final List<WireSegment> wires = new ArrayList<>();
        private int nextY = 0;
        private int lane = 10;

        Drawing(LogicSheet... chips) {
            this.chips = List.of(chips);
        }

        private LogicDesign design(String name) {
            return new LogicDesign(new LogicSheet(name, parts, wires), chips, MODELS);
        }

        LogicPart add(String ref, LogicElement element) {
            return add(ref, element, Orientation.R0);
        }

        LogicPart add(String ref, LogicElement element, Orientation orientation) {
            LogicPart part = new LogicPart(element, 0, nextY + 2, orientation, ref);
            parts.add(part);
            nextY += 12;
            return part;
        }

        LogicPart gate(String ref, GateModel model) {
            return add(ref, new LogicElement.Gate(model.id()));
        }

        /** Relie la broche {@code from} (à droite) à la broche {@code to} (à gauche). */
        Drawing connect(LogicPart from, int fromPin, LogicPart to, int toPin) {
            GridPoint start = pin(from, fromPin);
            GridPoint end = pin(to, toPin);
            int right = lane;
            int left = -lane;
            int row = -lane;
            lane++;
            path(start, new GridPoint(right, start.y()), new GridPoint(right, row),
                    new GridPoint(left, row), new GridPoint(left, end.y()), end);
            return this;
        }

        private GridPoint pin(LogicPart part, int index) {
            List<LogicPin> pins = LogicSymbols.pins(part.element(), design("x"));
            return part.positionOf(pins.get(index < 0 ? pins.size() + index : index));
        }

        private void path(GridPoint... points) {
            for (int i = 1; i < points.length; i++) {
                wires.add(new WireSegment(points[i - 1], points[i]));
            }
        }
    }

    /** Additionneur complet : S = A ⊕ B ⊕ CI, CO = A·B + CI·(A ⊕ B). */
    private static LogicSheet fullAdder() {
        Drawing d = new Drawing();
        LogicPart a = d.add("A", new LogicElement.Input(1));
        LogicPart b = d.add("B", new LogicElement.Input(1));
        LogicPart ci = d.add("CI", new LogicElement.Input(1));
        LogicPart s = d.add("S", new LogicElement.Output(1));
        LogicPart co = d.add("CO", new LogicElement.Output(1));
        LogicPart xor1 = d.gate("X1", XOR);
        LogicPart xor2 = d.gate("X2", XOR);
        LogicPart and1 = d.gate("U1", AND);
        LogicPart and2 = d.gate("U2", AND);
        LogicPart or = d.gate("U3", OR);
        d.connect(a, 0, xor1, 0).connect(b, 0, xor1, 1).connect(a, 0, and1, 0).connect(b, 0, and1, 1);
        d.connect(xor1, -1, xor2, 0).connect(ci, 0, xor2, 1).connect(xor2, -1, s, 0);
        d.connect(xor1, -1, and2, 0).connect(ci, 0, and2, 1);
        d.connect(and1, -1, or, 0).connect(and2, -1, or, 1).connect(or, -1, co, 0);
        return d.design("FA").sheet();
    }

    /** Additionneur 4 bits à bus : 4 fois la même puce « FA ». Broches de FA : A, B, CI, S, CO. */
    private static Drawing adder() {
        Drawing d = new Drawing(fullAdder());
        LogicPart a = d.add("A", new LogicElement.Input(4));
        LogicPart b = d.add("B", new LogicElement.Input(4));
        LogicPart splitA = d.add("SA", new LogicElement.Splitter(4));
        LogicPart splitB = d.add("SB", new LogicElement.Splitter(4));
        LogicPart join = d.add("SS", new LogicElement.Splitter(4), Orientation.M0);
        LogicPart sum = d.add("S", new LogicElement.Output(4));
        LogicPart carryIn = d.add("CI", new LogicElement.Input(1));
        LogicPart carryOut = d.add("CO", new LogicElement.Output(1));
        d.connect(a, 0, splitA, 0).connect(b, 0, splitB, 0).connect(join, 0, sum, 0);
        LogicPart carry = carryIn;
        int carryPin = 0;
        for (int bit = 0; bit < 4; bit++) {
            LogicPart adder = d.add("FA" + bit, new LogicElement.Chip("FA"));
            d.connect(splitA, 1 + bit, adder, 0).connect(splitB, 1 + bit, adder, 1);
            d.connect(carry, carryPin, adder, 2).connect(adder, 3, join, 1 + bit);
            carry = adder;
            carryPin = 4;
        }
        d.connect(carry, carryPin, carryOut, 0);
        return d;
    }

    /** @return le premier (et seul) code d'erreur du plan */
    private static Code onlyIssue(LogicDesign design) {
        List<ErcIssue> issues = LogicValidator.validate(design);
        assertEquals(1, issues.size(), issues.toString());
        return issues.getFirst().code();
    }

    private static long read(LogicSession session, CompiledLogic logic, Drawing drawing, String ref) {
        LogicPart part = drawing.parts.stream().filter(p -> p.ref().equals(ref)).findFirst().orElseThrow();
        return session.value(logic.wiresAt(part.origin()));
    }

    @Test
    @DisplayName("Additionneur 4 bits dessiné, avec bus et sous-circuit : les 512 cas")
    void drawnAdderAddsEverything() {
        Drawing drawing = adder();
        LogicDesign design = drawing.design("adder");
        assertEquals(List.of(), LogicValidator.validate(design));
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
        Drawing d = new Drawing(fullAdder(), adder().design("ADD4").sheet());
        LogicPart reset = d.add("RST", new LogicElement.Input(1));
        LogicPart clock = d.add("CLK", new LogicElement.Clock(500 * NS));
        LogicPart zero = d.add("K0", new LogicElement.Constant(4, 0));
        LogicPart one = d.add("K1", new LogicElement.Constant(1, 1));
        LogicPart notReset = d.gate("N1", NOT);
        LogicPart add = d.add("ADD", new LogicElement.Chip("ADD4")); // A, B, CI, S, CO
        LogicPart split = d.add("SD", new LogicElement.Splitter(4));
        LogicPart join = d.add("SQ", new LogicElement.Splitter(4), Orientation.M0);
        LogicPart q = d.add("Q", new LogicElement.Output(4));
        d.connect(reset, 0, notReset, 0);
        d.connect(join, 0, add, 0).connect(zero, 0, add, 1).connect(one, 0, add, 2);
        d.connect(add, 3, split, 0).connect(join, 0, q, 0);
        for (int bit = 0; bit < 4; bit++) {
            LogicPart and = d.gate("A" + bit, AND);
            LogicPart flipFlop = d.gate("Q" + bit, FLIP_FLOP);
            d.connect(split, 1 + bit, and, 0).connect(notReset, -1, and, 1);
            d.connect(and, -1, flipFlop, 0).connect(clock, 0, flipFlop, 1);
            d.connect(flipFlop, -1, join, 1 + bit);
        }
        LogicDesign design = d.design("counter");
        assertEquals(List.of(), LogicValidator.validate(design));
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
        Drawing d = new Drawing();
        LogicPart clock = d.add("CLK", new LogicElement.Clock(1));
        d.connect(clock, 0, d.gate("N1", NOT), 0);
        LogicSession session = new LogicSession(SheetCompiler.compile(d.design("fast")));

        assertFalse(session.advance(1_000_000 * NS, 10_000));
        assertTrue(session.timePs() > 0);
    }

    @Test
    @DisplayName("Conflit : deux sorties opposées sur un même fil donnent X")
    void opposedOutputsConflict() {
        Drawing d = new Drawing();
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
        Drawing widths = new Drawing();
        widths.connect(widths.add("A", new LogicElement.Input(4)), 0,
                widths.add("Y", new LogicElement.Output(8)), 0);
        assertEquals(Code.WIDTH_MISMATCH, onlyIssue(widths.design("w")));

        // La puce « LOOP » se contient elle-même.
        Drawing inside = new Drawing(new LogicSheet("LOOP", List.of(), List.of()));
        inside.add("U1", new LogicElement.Chip("LOOP"));
        Drawing recursive = new Drawing(inside.design("LOOP").sheet());
        recursive.add("U1", new LogicElement.Chip("LOOP"));
        assertEquals(Code.BAD_CIRCUIT, onlyIssue(recursive.design("r")));

        Drawing shorted = new Drawing();
        LogicPart y = shorted.add("Y", new LogicElement.Output(1));
        shorted.connect(shorted.add("A", new LogicElement.Input(1)), 0, y, 0);
        shorted.connect(shorted.add("B", new LogicElement.Input(1)), 0, y, 0);
        assertEquals(Code.SHORTED_PORTS, onlyIssue(shorted.design("s")));

        Drawing missing = new Drawing();
        missing.add("U1", new LogicElement.Chip("absent"));
        assertEquals(Code.UNKNOWN_KIND, onlyIssue(missing.design("m")));

        Drawing wide = new Drawing();
        wide.add("A", new LogicElement.Input(33));
        assertEquals(Code.BAD_VALUE, onlyIssue(wide.design("b")));

        // Porte forgée sans retard : elle ferait tourner une boucle sans que le temps avance.
        GateModel instant = model(9, GateType.NOT, 1, GateSpecs.combinational(0, 0.0, 0.0, 1));
        assertEquals(Code.BAD_VALUE, onlyIssue(new LogicDesign(new LogicSheet("ok", List.of(), List.of()),
                List.of(), List.of(instant))));
    }

    @Test
    @DisplayName("Nom d'une porte : tout ce que le banc accepte, « A/B » compris")
    void gateModelNameCanContainSlash() {
        GateModel model = new GateModel(NOT.id(), "A/B #1", GateType.NOT, 1, SPECS, Bom.EMPTY);
        LogicDesign design = new LogicDesign(new LogicSheet("ok", List.of(), List.of()), List.of(),
                List.of(model));
        assertEquals(List.of(), LogicValidator.validate(design));

        // Pour une feuille, « / » reste réservé aux chemins.
        assertEquals(Code.BAD_NAME, onlyIssue(new LogicDesign(new LogicSheet("A/B", List.of(), List.of()),
                List.of(), List.of())));
    }

    @Test
    @DisplayName("Chaque type de porte a un symbole et le bon nombre de broches")
    void everyGateHasPinsAndSymbol() {
        for (GateType type : GateType.values()) {
            for (int inputs = type.minInputs(); inputs <= type.maxInputs(); inputs++) {
                GateModel model = model(9, type, inputs, SPECS);
                LogicDesign design = new LogicDesign(new LogicSheet("", List.of(), List.of()),
                        List.of(), List.of(model));
                LogicPart part = new LogicPart(new LogicElement.Gate(model.id()), 0, 0,
                        Orientation.R0, "U1");

                assertEquals(inputs + 1, LogicSymbols.pins(part.element(), design).size());
                assertFalse(LogicSymbols.symbol(part, design).isEmpty());
            }
        }
    }
}
