package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Outil de la carte des usines : le séquenceur de BoardTestKit, dessiné pour être lu. */
final class SequencerDrawing {

    static final GateModel NOT = new GateModel(new UUID(0, 1), "", GateType.NOT, 1,
            GateSpecs.combinational(3_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 1, "pmos", 1)));
    static final GateModel FLIP_FLOP = new GateModel(new UUID(0, 2), "", GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5_000, 10_000, 1.0e-9, 1.0e-8, 50), new Bom(Map.of("nmos", 10, "pmos", 10)));
    static final GateModel AND = new GateModel(new UUID(0, 3), "", GateType.AND, 2,
            GateSpecs.combinational(6_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 3, "pmos", 3)));

    private SequencerDrawing() {
    }

    private static void part(List<LogicPart> parts, LogicElement element, int x, int y, Orientation o, String ref) {
        parts.add(new LogicPart(element, x, y, o, ref));
    }

    private static void wire(List<WireSegment> wires, int... xy) {
        for (int i = 0; i + 3 < xy.length; i += 2) {
            wires.add(new WireSegment(xy[i], xy[i + 1], xy[i + 2], xy[i + 3]));
        }
    }

    static LogicDesign design() {
        List<LogicPart> p = new ArrayList<>();
        List<WireSegment> w = new ArrayList<>();
        part(p, new LogicElement.Input(1), -4, -1, Orientation.R0, "RUN");
        wire(w, -4, -1, -3, -1);
        part(p, new LogicElement.Gate(AND.id()), 0, 0, Orientation.R0, "U2");
        wire(w, 3, 0, 6, 0);
        int[] rails = {-10, -8, -6, -4};
        for (int i = 0; i < 4; i++) {
            int cx = 9 + 9 * i;
            part(p, new LogicElement.Gate(FLIP_FLOP.id()), cx, 1, Orientation.R0, "U" + (3 + i));
            int node = cx + 4;
            wire(w, cx + 3, 1, node, 1, node, 0);
            wire(w, node, 0, node, rails[i], 47, rails[i]);
            if (i < 3) {
                wire(w, node, 0, node + 2, 0);
            }
            wire(w, cx - 3, 2, cx - 4, 2, cx - 4, 6); // horloge
        }
        part(p, new LogicElement.Clock(125_000_000_000L, true), 2, 6, Orientation.R0, "Y1");
        wire(w, 2, 6, 5, 6, 14, 6, 23, 6, 32, 6, 35, 6);
        part(p, new LogicElement.Label("clk", 1), 35, 6, Orientation.R0, "L1");
        // Rebouclage : Q3 inversé revient à la porte ET.
        wire(w, 40, 1, 40, 10, 23, 10);
        part(p, new LogicElement.Gate(NOT.id()), 20, 10, Orientation.R180, "U1");
        wire(w, 17, 10, -4, 10, -4, 1, -3, 1);
        // Le bus : un poids par bascule, la porte sur le conducteur 8, des zéros ailleurs.
        part(p, new LogicElement.Slicer(16, List.of(new Slice(4, 4, false), new Slice(2, 2, false),
                new Slice(3, 3, false), new Slice(5, 5, false), new Slice(8, 8, false), new Slice(1, 0, false),
                new Slice(7, 6, false), new Slice(15, 9, false))), 52, -10, Orientation.M0, "S1");
        part(p, new LogicElement.Label("clk", 1), 44, -2, Orientation.M0, "L2");
        wire(w, 44, -2, 47, -2);
        part(p, new LogicElement.Constant(2, 0), 44, 0, Orientation.R0, "K1");
        wire(w, 44, 0, 47, 0);
        part(p, new LogicElement.Constant(2, 0), 44, 2, Orientation.R0, "K2");
        wire(w, 44, 2, 47, 2);
        part(p, new LogicElement.Constant(7, 0), 44, 4, Orientation.R0, "K3");
        wire(w, 44, 4, 47, 4);
        wire(w, 52, -10, 55, -10, 55, -8);
        part(p, new LogicElement.Output(16), 55, -8, Orientation.R90, "N");
        return new LogicDesign(new LogicSheet("Séquenceur", p, w), List.of(), List.of(NOT, AND, FLIP_FLOP), Map.of());
    }

    static BoardDesign board() {
        LogicDesign design = design();
        return new BoardDesign.Logic(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
    }
}
