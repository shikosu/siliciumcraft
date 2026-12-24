package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/** Géométrie commune aux feuilles électroniques et logiques : boîtes, visée, fils en L, connexions. */
public final class SheetGeometry {

    /** Boîte englobante, en pas de grille. */
    public record Box(double minX, double minY, double maxX, double maxY) {
        public boolean contains(double x, double y) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY;
        }
    }

    /** Marge autour du dessin d'un symbole, pour le viser à la souris, en pas de grille. */
    private static final double HIT_MARGIN = 0.15;
    /** Distance à un fil en dessous de laquelle on le vise, en pas de grille. */
    private static final double WIRE_REACH = 0.4;

    private SheetGeometry() {
    }

    /**
     * @param strokes traits du symbole, avant orientation
     * @param pins    broches, avant orientation
     * @return la boîte du dessin posé en (x, y), orientation comprise, broches incluses
     */
    public static Box bounds(List<Stroke> strokes, List<GridPoint> pins, Orientation orientation,
                             int x, int y) {
        List<double[]> points = new ArrayList<>();
        for (Stroke stroke : strokes) {
            switch (stroke) {
                case Stroke.Polyline line -> line.vertices()
                        .forEach(v -> points.add(new double[] {v.x(), v.y()}));
                case Stroke.Circle circle -> {
                    double r = circle.radius();
                    points.add(new double[] {circle.centerX() - r, circle.centerY() - r});
                    points.add(new double[] {circle.centerX() + r, circle.centerY() + r});
                }
                case Stroke.Text text -> points.add(new double[] {text.x(), text.y()});
            }
        }
        pins.forEach(pin -> points.add(new double[] {pin.x(), pin.y()}));
        if (points.isEmpty()) {
            points.add(new double[] {0, 0});
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] point : points) {
            double px = x + orientation.applyX(point[0], point[1]);
            double py = y + orientation.applyY(point[0], point[1]);
            minX = Math.min(minX, px);
            minY = Math.min(minY, py);
            maxX = Math.max(maxX, px);
            maxY = Math.max(maxY, py);
        }
        return new Box(minX - HIT_MARGIN, minY - HIT_MARGIN, maxX + HIT_MARGIN, maxY + HIT_MARGIN);
    }

    /** @return la boîte visée ; la plus petite si plusieurs se recouvrent */
    public static OptionalInt smallestAt(List<Box> boxes, double x, double y) {
        int best = -1;
        double bestArea = Double.MAX_VALUE;
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            double area = (box.maxX() - box.minX()) * (box.maxY() - box.minY());
            if (box.contains(x, y) && area <= bestArea) {
                best = i;
                bestArea = area;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    /** @return le fil le plus proche, à portée de la souris */
    public static OptionalInt wireAt(List<WireSegment> wires, double x, double y) {
        int best = -1;
        double bestDistance = WIRE_REACH;
        for (int i = 0; i < wires.size(); i++) {
            WireSegment wire = wires.get(i);
            double dx = x - Math.clamp(x, wire.x1(), wire.x2());
            double dy = y - Math.clamp(y, wire.y1(), wire.y2());
            double distance = Math.hypot(dx, dy);
            if (distance <= bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    /**
     * Nombre de branches en chaque extrémité (broche ou bout de fil) : un fil qui finit là compte 1,
     * un fil qui passe compte 2, une broche compte 1. À 1, rien n'est relié ; à 3 ou plus, on dessine
     * un point de jonction.
     */
    public static Map<GridPoint, Integer> branches(List<GridPoint> pins, List<WireSegment> wires) {
        Map<GridPoint, Integer> count = new LinkedHashMap<>();
        pins.forEach(pin -> count.merge(pin, 1, Integer::sum));
        for (WireSegment wire : wires) {
            count.putIfAbsent(wire.start(), 0);
            count.putIfAbsent(wire.end(), 0);
        }
        count.replaceAll((point, own) -> {
            int total = own;
            for (WireSegment wire : wires) {
                if (wire.contains(point)) {
                    total += point.equals(wire.start()) || point.equals(wire.end()) ? 1 : 2;
                }
            }
            return total;
        });
        return count;
    }

    /** @return les segments d'un fil en L ; un seul s'il est droit, aucun si les points se confondent */
    public static List<WireSegment> route(GridPoint from, GridPoint to, boolean horizontalFirst) {
        GridPoint corner = horizontalFirst ? new GridPoint(to.x(), from.y())
                : new GridPoint(from.x(), to.y());
        List<WireSegment> segments = new ArrayList<>(2);
        if (!from.equals(corner)) {
            segments.add(new WireSegment(from, corner));
        }
        if (!corner.equals(to)) {
            segments.add(new WireSegment(corner, to));
        }
        return segments;
    }

    /**
     * Réunit les segments alignés qui se touchent ou se recouvrent, <b>sauf</b> si un point qui
     * cesserait d'être une extrémité est touché par un troisième fil ou par une broche : un fil qui
     * le traverse ne serait alors plus connecté.
     */
    public static void merge(List<WireSegment> wires, Set<GridPoint> pins) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < wires.size() && !changed; i++) {
                for (int j = i + 1; j < wires.size() && !changed; j++) {
                    WireSegment union = union(wires, i, j, pins);
                    if (union != null) {
                        wires.set(i, union);
                        wires.remove(j);
                        changed = true;
                    }
                }
            }
        }
    }

    /** @return le segment qui remplace les fils i et j, ou {@code null} s'il faut les garder */
    private static WireSegment union(List<WireSegment> wires, int i, int j, Set<GridPoint> pins) {
        WireSegment a = wires.get(i);
        WireSegment b = wires.get(j);
        boolean horizontal = a.y1() == a.y2() && b.y1() == b.y2() && a.y1() == b.y1()
                && a.x1() <= b.x2() && b.x1() <= a.x2();
        boolean vertical = a.x1() == a.x2() && b.x1() == b.x2() && a.x1() == b.x1()
                && a.y1() <= b.y2() && b.y1() <= a.y2();
        if (!horizontal && !vertical) {
            return null;
        }
        WireSegment union = new WireSegment(Math.min(a.x1(), b.x1()), Math.min(a.y1(), b.y1()),
                Math.max(a.x2(), b.x2()), Math.max(a.y2(), b.y2()));
        for (GridPoint end : List.of(a.start(), a.end(), b.start(), b.end())) {
            if (end.equals(union.start()) || end.equals(union.end())) {
                continue;
            }
            if (pins.contains(end)) {
                return null;
            }
            for (int k = 0; k < wires.size(); k++) {
                if (k != i && k != j && wires.get(k).contains(end)) {
                    return null;
                }
            }
        }
        return union;
    }
}
