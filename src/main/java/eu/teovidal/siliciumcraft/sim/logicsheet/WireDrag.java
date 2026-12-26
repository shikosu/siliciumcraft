package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Déplacement d'une sélection qui emmène ses fils, comme la touche « G » de KiCad : tout fil attaché à ce
 * qui bouge est retracé en équerre jusqu'à sa nouvelle place.
 */
public final class WireDrag {

    /**
     * @param sheet            feuille après déplacement : les fils non sélectionnés d'abord
     * @param selectedWires    nouveaux numéros des fils sélectionnés
     * @param sameConnections  faux si le tracé a relié ou détaché des broches
     */
    public record Result(LogicSheet sheet, List<Integer> selectedWires, boolean sameConnections) {
    }

    private WireDrag() {
    }

    public static Result drag(LogicDesign design, LogicSheet sheet, Set<Integer> parts, Set<Integer> wires,
                              int dx, int dy) {
        // Ce qui ne bouge pas, et les points par lesquels ce qui bouge peut y être attaché.
        Set<GridPoint> anchors = new LinkedHashSet<>();
        Set<GridPoint> fixedPins = new HashSet<>();
        List<LogicPart> moved = new ArrayList<>(sheet.parts());
        for (int i = 0; i < sheet.parts().size(); i++) {
            LogicPart part = sheet.parts().get(i);
            for (LogicPin pin : LogicSymbols.pins(part.element(), design)) {
                (parts.contains(i) ? anchors : fixedPins).add(part.positionOf(pin));
            }
            if (parts.contains(i)) {
                moved.set(i, new LogicPart(part.element(), part.x() + dx, part.y() + dy, part.orientation(),
                        part.ref()));
            }
        }
        List<WireSegment> selected = new ArrayList<>();
        List<WireSegment> fixed = new ArrayList<>();
        for (int i = 0; i < sheet.wires().size(); i++) {
            (wires.contains(i) ? selected : fixed).add(sheet.wires().get(i));
        }
        for (WireSegment wire : selected) {
            anchors.add(wire.start());
            anchors.add(wire.end());
        }
        // Ce qui est posé au milieu d'un fil emmené doit rester au contact.
        for (WireSegment wire : selected) {
            fixedPins.stream().filter(wire::contains).forEach(anchors::add);
            fixed.stream().flatMap(w -> List.of(w.start(), w.end()).stream()).filter(wire::contains)
                    .forEach(anchors::add);
        }

        // Un fil tenu aux deux bouts suit d'un bloc.
        List<WireSegment> carried = new ArrayList<>();
        fixed.removeIf(wire -> {
            boolean held = anchors.contains(wire.start()) && anchors.contains(wire.end());
            if (held) {
                carried.add(wire.translated(dx, dy));
            }
            return held;
        });

        Set<GridPoint> obstacles = new HashSet<>(fixedPins);
        fixed.forEach(wire -> {
            obstacles.add(wire.start());
            obstacles.add(wire.end());
        });
        List<WireSegment> routed = new ArrayList<>(carried);
        for (GridPoint anchor : anchors) {
            GridPoint target = anchor.plus(dx, dy);
            List<WireSegment> ending = fixed.stream()
                    .filter(w -> w.start().equals(anchor) || w.end().equals(anchor)).toList();
            boolean passing = fixed.stream()
                    .anyMatch(w -> w.contains(anchor) && !w.start().equals(anchor) && !w.end().equals(anchor));
            if (ending.isEmpty() && !passing && !fixedPins.contains(anchor)) {
                continue; // rien d'immobile ici
            }
            if (ending.size() == 1 && !passing && !fixedPins.contains(anchor)) {
                // Un seul fil arrive : on le retrace depuis son autre bout, dans sa direction d'origine.
                WireSegment wire = ending.getFirst();
                GridPoint from = wire.start().equals(anchor) ? wire.end() : wire.start();
                fixed.remove(wire);
                routed.addAll(route(from, target, wire.y1() == wire.y2(), obstacles));
            } else {
                routed.addAll(route(anchor, target, Math.abs(dx) >= Math.abs(dy), obstacles));
            }
        }

        List<WireSegment> result = new ArrayList<>(fixed);
        result.addAll(routed);
        List<WireSegment> movedWires = selected.stream().map(wire -> wire.translated(dx, dy)).toList();
        LogicSheet unmerged = sheet.withParts(moved);
        Set<GridPoint> kept = new HashSet<>(LogicWiring.pinPositions(unmerged, design));
        movedWires.forEach(wire -> {
            kept.add(wire.start());
            kept.add(wire.end());
        });
        SheetGeometry.merge(result, kept);
        List<Integer> chosen = new ArrayList<>();
        for (WireSegment wire : movedWires) {
            chosen.add(result.size());
            result.add(wire);
        }
        LogicSheet after = sheet.withParts(moved).withWires(result);
        return new Result(after, chosen, connections(design, sheet).equals(connections(design, after)));
    }

    /** L'équerre qui touche le moins de broches et de bouts de fils étrangers. */
    private static List<WireSegment> route(GridPoint from, GridPoint to, boolean horizontalFirst,
                                           Set<GridPoint> obstacles) {
        List<WireSegment> first = SheetGeometry.route(from, to, horizontalFirst);
        List<WireSegment> other = SheetGeometry.route(from, to, !horizontalFirst);
        return contacts(other, from, to, obstacles) < contacts(first, from, to, obstacles) ? other : first;
    }

    private static long contacts(List<WireSegment> segments, GridPoint from, GridPoint to,
                                 Set<GridPoint> obstacles) {
        return obstacles.stream().filter(point -> !point.equals(from) && !point.equals(to))
                .filter(point -> segments.stream().anyMatch(segment -> segment.contains(point))).count();
    }

    /** @return pour chaque broche, dans l'ordre de la feuille, la première broche de son équipotentielle */
    private static List<Integer> connections(LogicDesign design, LogicSheet sheet) {
        List<GridPoint> pins = LogicWiring.pinPositions(sheet, design);
        NetMap nets = LogicWiring.netMap(sheet, pins);
        Map<Integer, Integer> firstPin = new HashMap<>();
        List<Integer> result = new ArrayList<>(pins.size());
        for (int i = 0; i < pins.size(); i++) {
            int index = i;
            result.add(firstPin.computeIfAbsent(nets.netAt(pins.get(i)).orElseThrow(), net -> index));
        }
        return result;
    }
}
