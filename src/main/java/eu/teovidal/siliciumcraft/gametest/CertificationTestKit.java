package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuPorts;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Un « processeur » inerte pour les GameTests du banc : les bons ports, des sorties constantes et une seule
 * bascule. Son essai échoue au premier test, en quelques millisecondes.
 */
final class CertificationTestKit {

    private static final GateModel FLIP_FLOP = new GateModel(new UUID(0, 11), "DFF", GateType.D_FLIP_FLOP, 2,
            GateSpecs.clocked(5_000, 20_000, 1.0e-12, 1.0e-7, 50), new Bom(Map.of("nmos", 10, "pmos", 10)));

    private final List<LogicPart> parts = new ArrayList<>();
    private final List<WireSegment> wires = new ArrayList<>();
    private int nextY;
    private int lane = 10;

    private CertificationTestKit() {
    }

    static LogicDesign inert(String name) {
        CertificationTestKit drawing = new CertificationTestKit();
        Map<String, LogicPart> ports = new HashMap<>();
        for (BoardPort port : CpuPorts.REQUIRED) {
            ports.put(port.name(), drawing.add(port.name(), port.input()
                    ? new LogicElement.Input(port.width()) : new LogicElement.Output(port.width())));
        }
        int constants = 0;
        for (BoardPort port : CpuPorts.REQUIRED) {
            if (!port.input() && !port.name().equals("debug_retire")) {
                drawing.connect(drawing.add("K" + constants++, new LogicElement.Constant(port.width(), 0)),
                        ports.get(port.name()), 0);
            }
        }
        LogicPart zero = drawing.add("Z", new LogicElement.Constant(1, 0));
        LogicPart flipFlop = drawing.add("Q", new LogicElement.Gate(FLIP_FLOP.id()));
        drawing.connect(zero, flipFlop, 0);
        drawing.connect(ports.get("clk"), flipFlop, 1);
        drawing.connect(flipFlop, ports.get("debug_retire"), 0);
        return drawing.design(name);
    }

    private LogicDesign design(String name) {
        return new LogicDesign(new LogicSheet(name, parts, wires), List.of(), List.of(FLIP_FLOP), Map.of());
    }

    private LogicPart add(String ref, LogicElement element) {
        LogicPart part = new LogicPart(element, 0, nextY + 2, Orientation.R0, ref);
        parts.add(part);
        nextY += 12;
        return part;
    }

    /** Relie la sortie de {@code from} à la broche {@code pin} de {@code to}, par des couloirs à elle. */
    private void connect(LogicPart from, LogicPart to, int pin) {
        List<LogicPin> sources = pins(from);
        GridPoint start = from.positionOf(sources.getLast());
        GridPoint end = to.positionOf(pins(to).get(pin));
        GridPoint[] path = {start, new GridPoint(lane, start.y()), new GridPoint(lane, -lane),
            new GridPoint(-lane, -lane), new GridPoint(-lane, end.y()), end};
        for (int i = 1; i < path.length; i++) {
            wires.add(new WireSegment(path[i - 1], path[i]));
        }
        lane++;
    }

    private List<LogicPin> pins(LogicPart part) {
        return LogicSymbols.pins(part.element(), design("pins"));
    }
}
