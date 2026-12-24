package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Dessine une feuille sans se soucier du placement : chaque élément a ses propres lignes, et
 * chaque liaison ses propres couloirs, donc deux fils ne se touchent jamais par accident.
 * <pre>
 *   sortie ───┐ couloir de droite
 *   ┌─────────┘ ligne réservée à la liaison
 *   └──── entrée
 * </pre>
 */
public final class SheetDrawing {

    private static final long NS = 1_000;

    public static final GateSpecs SPECS = GateSpecs.combinational(10 * NS, 1.0e-12, 1.0e-7, 50);
    public static final GateModel NOT = model(1, GateType.NOT, 1, SPECS);
    public static final GateModel AND = model(2, GateType.AND, 2, SPECS, 3);
    public static final GateModel OR = model(3, GateType.OR, 2, SPECS, 3);
    public static final GateModel XOR = model(4, GateType.XOR, 2, SPECS, 4);
    public static final GateModel FLIP_FLOP = model(5, GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5 * NS, 20 * NS, 1.0e-12, 1.0e-7, 50), 10);
    private static final List<GateModel> MODELS = List.of(NOT, AND, OR, XOR, FLIP_FLOP);

    public static GateModel model(int id, GateType type, int inputs, GateSpecs specs) {
        return model(id, type, inputs, specs, 1);
    }

    /** @param pairs paires NMOS + PMOS de la porte */
    private static GateModel model(int id, GateType type, int inputs, GateSpecs specs, int pairs) {
        return new GateModel(new UUID(0, id), type.name(), type, inputs, specs,
                new Bom(Map.of("nmos", pairs, "pmos", pairs)));
    }

    final List<LogicSheet> chips;
    final List<LogicPart> parts = new ArrayList<>();
    final List<WireSegment> wires = new ArrayList<>();
    private int nextY = 0;
    private int lane = 10;

    public SheetDrawing(LogicSheet... chips) {
        this.chips = List.of(chips);
    }

    public LogicDesign design(String name) {
        return new LogicDesign(new LogicSheet(name, parts, wires), chips, MODELS, Map.of());
    }

    public LogicPart add(String ref, LogicElement element) {
        return add(ref, element, Orientation.R0);
    }

    public LogicPart add(String ref, LogicElement element, Orientation orientation) {
        LogicPart part = new LogicPart(element, 0, nextY + 2, orientation, ref);
        parts.add(part);
        nextY += 12;
        return part;
    }

    public LogicPart gate(String ref, GateModel model) {
        return add(ref, new LogicElement.Gate(model.id()));
    }

    /** Relie la broche {@code from} (à droite) à la broche {@code to} (à gauche). */
    public SheetDrawing connect(LogicPart from, int fromPin, LogicPart to, int toPin) {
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

    // ---- Circuits d'exemple -------------------------------------------------

    /** Additionneur complet : S = A ⊕ B ⊕ CI, CO = A·B + CI·(A ⊕ B). */
    static LogicSheet fullAdder() {
        SheetDrawing d = new SheetDrawing();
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
    static SheetDrawing adder() {
        SheetDrawing d = new SheetDrawing(fullAdder());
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

    /**
     * Compteur 4 bits synchrone (jalon MVP) : Q ← (Q + 1)·/RST à chaque front montant de CLK.
     * La remise à zéro est nécessaire : les bascules démarrent à X.
     */
    public static SheetDrawing counter() {
        SheetDrawing d = new SheetDrawing(fullAdder(), adder().design("ADD4").sheet());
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
        return d;
    }
}
