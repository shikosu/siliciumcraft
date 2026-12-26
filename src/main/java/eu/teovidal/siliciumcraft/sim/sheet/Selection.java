package eu.teovidal.siliciumcraft.sim.sheet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Sélection d'une feuille : numéros de composants et de fils, et centre des rotations. Elle n'est pas
 * dans l'historique.
 */
public final class Selection {

    private final Set<Integer> parts = new LinkedHashSet<>();
    private final Set<Integer> wires = new LinkedHashSet<>();
    /**
     * Centre des rotations et des miroirs, gardé tant que la sélection ne change pas : le recalculer
     * après chaque quart de tour ferait dériver le groupe d'un pas à cause des arrondis.
     */
    private GridPoint pivot;

    /** @return les composants sélectionnés (vue, dans l'ordre de sélection) */
    public Set<Integer> parts() {
        return Set.copyOf(parts);
    }

    public Set<Integer> wires() {
        return Set.copyOf(wires);
    }

    public OptionalInt singlePart() {
        return parts.size() == 1 && wires.isEmpty()
                ? OptionalInt.of(parts.iterator().next()) : OptionalInt.empty();
    }

    public boolean isEmpty() {
        return parts.isEmpty() && wires.isEmpty();
    }

    public void clear() {
        pivot = null;
        parts.clear();
        wires.clear();
    }

    /** Remplace la sélection. */
    public void set(Collection<Integer> newParts, Collection<Integer> newWires) {
        clear();
        parts.addAll(newParts);
        wires.addAll(newWires);
    }

    public void togglePart(int index) {
        pivot = null;
        if (!parts.remove(index)) {
            parts.add(index);
        }
    }

    /** Sélection au rectangle : les composants dont l'origine et les fils dont les bouts sont dedans. */
    public void selectRect(double x1, double y1, double x2, double y2,
                           List<GridPoint> origins, List<WireSegment> segments) {
        clear();
        SheetGeometry.Box box = new SheetGeometry.Box(Math.min(x1, x2), Math.min(y1, y2),
                Math.max(x1, x2), Math.max(y1, y2));
        for (int i = 0; i < origins.size(); i++) {
            if (box.contains(origins.get(i).x(), origins.get(i).y())) {
                parts.add(i);
            }
        }
        for (int i = 0; i < segments.size(); i++) {
            WireSegment wire = segments.get(i);
            if (box.contains(wire.x1(), wire.y1()) && box.contains(wire.x2(), wire.y2())) {
                wires.add(i);
            }
        }
    }

    /** Oublie le centre des rotations : après un déplacement. */
    public void forgetPivot() {
        pivot = null;
    }

    /** @return le quart de tour horaire autour du centre de la sélection */
    public UnaryOperator<GridPoint> quarterTurn(List<GridPoint> origins, List<WireSegment> segments) {
        GridPoint c = center(origins, segments);
        return p -> new GridPoint(c.x() - (p.y() - c.y()), c.y() + (p.x() - c.x()));
    }

    /** @return le miroir gauche-droite autour du centre de la sélection */
    public UnaryOperator<GridPoint> mirror(List<GridPoint> origins, List<WireSegment> segments) {
        GridPoint c = center(origins, segments);
        return p -> new GridPoint(2 * c.x() - p.x(), p.y());
    }

    private GridPoint center(List<GridPoint> origins, List<WireSegment> segments) {
        if (pivot != null) {
            return pivot;
        }
        List<GridPoint> points = new ArrayList<>();
        parts.forEach(i -> points.add(origins.get(i)));
        wires.forEach(i -> {
            points.add(segments.get(i).start());
            points.add(segments.get(i).end());
        });
        int minX = points.stream().mapToInt(GridPoint::x).min().orElse(0);
        int maxX = points.stream().mapToInt(GridPoint::x).max().orElse(0);
        int minY = points.stream().mapToInt(GridPoint::y).min().orElse(0);
        int maxY = points.stream().mapToInt(GridPoint::y).max().orElse(0);
        pivot = new GridPoint(Math.floorDiv(minX + maxX, 2), Math.floorDiv(minY + maxY, 2));
        return pivot;
    }
}
