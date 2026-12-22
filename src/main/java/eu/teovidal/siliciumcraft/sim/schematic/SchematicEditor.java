package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.UnaryOperator;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.History;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * État d'édition d'un schéma, sans affichage : le dessin, son historique et la sélection. L'écran
 * traduit la souris et le clavier en appels de cette classe.
 *
 * <p>La sélection désigne les composants et les fils par leur numéro dans les listes du schéma ; elle
 * n'est pas dans l'historique, et annuler la vide. Une opération qui dépasserait
 * {@link SchematicLimits} est refusée et ne change rien.
 */
public final class SchematicEditor {

    /** Boîte englobante d'un composant, en pas de grille. */
    public record Box(double minX, double minY, double maxX, double maxY) {
        public boolean contains(double x, double y) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY;
        }
    }

    /** Noms des broches d'entrée, dans l'ordre où ils sont donnés. */
    private static final List<String> INPUT_NAMES = List.of("A", "B", "C", "D");
    private static final String OUTPUT_NAME = "Y";
    /** Marge autour du dessin d'un symbole, pour le viser à la souris, en pas de grille. */
    private static final double HIT_MARGIN = 0.15;
    /** Distance à un fil en dessous de laquelle on le vise, en pas de grille. */
    private static final double WIRE_REACH = 0.4;
    /** Décalage d'une copie, en pas de grille. */
    private static final int DUPLICATE_OFFSET = 2;

    private final History<SchematicDesign> history;
    private final Set<Integer> selectedParts = new LinkedHashSet<>();
    private final Set<Integer> selectedWires = new LinkedHashSet<>();
    /**
     * Centre des rotations et des miroirs, gardé tant que la sélection ne change pas : le recalculer
     * après chaque quart de tour ferait dériver le groupe d'un pas à cause des arrondis.
     */
    private GridPoint pivot;

    public SchematicEditor(SchematicDesign design) {
        this.history = new History<>(design);
    }

    public SchematicDesign design() {
        return history.present();
    }

    // ---- Sélection -------------------------------------------------------------

    public Set<Integer> selectedParts() {
        return Set.copyOf(selectedParts);
    }

    public Set<Integer> selectedWires() {
        return Set.copyOf(selectedWires);
    }

    /** @return le composant sélectionné, s'il est le seul élément sélectionné */
    public OptionalInt singlePart() {
        return selectedParts.size() == 1 && selectedWires.isEmpty()
                ? OptionalInt.of(selectedParts.iterator().next()) : OptionalInt.empty();
    }

    public boolean hasSelection() {
        return !selectedParts.isEmpty() || !selectedWires.isEmpty();
    }

    public void clearSelection() {
        pivot = null;
        selectedParts.clear();
        selectedWires.clear();
    }

    /** Sélectionne un seul composant, à la place de la sélection courante. */
    public void selectPart(int index) {
        clearSelection();
        selectedParts.add(index);
    }

    /** Sélectionne un seul fil, à la place de la sélection courante. */
    public void selectWire(int index) {
        clearSelection();
        selectedWires.add(index);
    }

    /** Ajoute le composant à la sélection, ou l'en retire. */
    public void togglePartSelection(int index) {
        pivot = null;
        if (!selectedParts.remove(index)) {
            selectedParts.add(index);
        }
    }

    /** Sélection au rectangle : les composants dont l'origine et les fils dont les bouts sont dedans. */
    public void selectRect(double x1, double y1, double x2, double y2) {
        clearSelection();
        Box box = new Box(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2));
        List<Part> parts = design().parts();
        for (int i = 0; i < parts.size(); i++) {
            if (box.contains(parts.get(i).x(), parts.get(i).y())) {
                selectedParts.add(i);
            }
        }
        List<WireSegment> wires = design().wires();
        for (int i = 0; i < wires.size(); i++) {
            WireSegment wire = wires.get(i);
            if (box.contains(wire.x1(), wire.y1()) && box.contains(wire.x2(), wire.y2())) {
                selectedWires.add(i);
            }
        }
    }

    /** @return la boîte du dessin d'un composant, orientation comprise, broches incluses */
    public static Box bounds(Part part) {
        List<double[]> points = new ArrayList<>();
        ComponentCatalog.find(part.kind()).ifPresent(kind -> {
            for (Stroke stroke : kind.symbol().apply(part)) {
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
            kind.pins().forEach(pin -> points.add(
                    new double[] {pin.position().x(), pin.position().y()}));
        });
        if (points.isEmpty()) {
            points.add(new double[] {0, 0});
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] point : points) {
            double x = part.x() + part.orientation().applyX(point[0], point[1]);
            double y = part.y() + part.orientation().applyY(point[0], point[1]);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        return new Box(minX - HIT_MARGIN, minY - HIT_MARGIN, maxX + HIT_MARGIN, maxY + HIT_MARGIN);
    }

    /** @return le composant visé ; le plus petit si plusieurs boîtes se recouvrent */
    public OptionalInt partAt(double x, double y) {
        int best = -1;
        double bestArea = Double.MAX_VALUE;
        List<Part> parts = design().parts();
        for (int i = 0; i < parts.size(); i++) {
            Box box = bounds(parts.get(i));
            double area = (box.maxX() - box.minX()) * (box.maxY() - box.minY());
            if (box.contains(x, y) && area <= bestArea) {
                best = i;
                bestArea = area;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    /** @return le fil le plus proche, à portée de la souris */
    public OptionalInt wireAt(double x, double y) {
        int best = -1;
        double bestDistance = WIRE_REACH;
        List<WireSegment> wires = design().wires();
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

    // ---- Connexions -----------------------------------------------------------

    /** @return les positions des broches de tous les composants connus, doublons compris */
    public static List<GridPoint> pinPositions(SchematicDesign design) {
        List<GridPoint> pins = new ArrayList<>();
        for (Part part : design.parts()) {
            ComponentCatalog.find(part.kind()).ifPresent(kind ->
                    kind.pins().forEach(pin -> pins.add(part.positionOf(pin))));
        }
        return pins;
    }

    /**
     * Nombre de branches en chaque extrémité (broche ou bout de fil) : un fil qui finit là compte 1,
     * un fil qui passe compte 2, une broche compte 1. À 1, rien n'est relié ; à 3 ou plus, on dessine
     * un point de jonction.
     */
    public static Map<GridPoint, Integer> branches(SchematicDesign design) {
        Map<GridPoint, Integer> count = new LinkedHashMap<>();
        pinPositions(design).forEach(pin -> count.merge(pin, 1, Integer::sum));
        for (WireSegment wire : design.wires()) {
            count.putIfAbsent(wire.start(), 0);
            count.putIfAbsent(wire.end(), 0);
        }
        count.replaceAll((point, pins) -> {
            int total = pins;
            for (WireSegment wire : design.wires()) {
                if (wire.contains(point)) {
                    total += point.equals(wire.start()) || point.equals(wire.end()) ? 1 : 2;
                }
            }
            return total;
        });
        return count;
    }

    // ---- Modifications ---------------------------------------------------------

    /** Pose un composant avec son repère automatique, et le sélectionne. */
    public boolean place(String kindId, GridPoint at, Orientation orientation) {
        Optional<ComponentKind> kind = ComponentCatalog.find(kindId);
        if (kind.isEmpty()) {
            return false;
        }
        Optional<String> ref = nextRef(kind.get(), design().parts());
        if (ref.isEmpty()) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        parts.add(new Part(kindId, at.x(), at.y(), orientation, ref.get(), Map.of()));
        if (!commit(design().withParts(parts))) {
            return false;
        }
        selectPart(parts.size() - 1);
        return true;
    }

    /** @return le premier repère libre ; vide si les quatre entrées sont déjà posées */
    private static Optional<String> nextRef(ComponentKind kind, List<Part> parts) {
        Set<String> used = new HashSet<>();
        parts.forEach(part -> used.add(part.ref()));
        return switch (kind.role()) {
            case GROUND, SUPPLY -> Optional.of(kind.refPrefix()); // toutes reliées : même nom
            case OUTPUT -> Optional.of(OUTPUT_NAME);
            case INPUT -> INPUT_NAMES.stream().filter(name -> !used.contains(name)).findFirst();
            default -> {
                int number = 1;
                while (used.contains(kind.refPrefix() + number)) {
                    number++;
                }
                yield Optional.of(kind.refPrefix() + number);
            }
        };
    }

    /**
     * Ce que donnerait le déplacement de la sélection, sans l'enregistrer : sert à l'afficher pendant
     * le glissé. Les fils non sélectionnés ne suivent pas ; les sondes posées sur la sélection, oui.
     */
    public SchematicDesign moved(int dx, int dy) {
        return transformed(point -> point.plus(dx, dy), UnaryOperator.identity());
    }

    public boolean move(int dx, int dy) {
        SchematicDesign next = moved(dx, dy);
        pivot = null;
        return commit(next);
    }

    /** Tourne la sélection d'un quart de tour horaire autour de son centre. */
    public boolean rotate() {
        GridPoint c = selectionCenter();
        return commit(transformed(
                p -> new GridPoint(c.x() - (p.y() - c.y()), c.y() + (p.x() - c.x())),
                Orientation::rotated));
    }

    /** Retourne la sélection de gauche à droite. */
    public boolean flip() {
        GridPoint c = selectionCenter();
        return commit(transformed(p -> new GridPoint(2 * c.x() - p.x(), p.y()),
                Orientation::flipped));
    }

    private GridPoint selectionCenter() {
        if (pivot != null) {
            return pivot;
        }
        List<GridPoint> points = new ArrayList<>();
        selectedParts.forEach(i -> points.add(
                new GridPoint(design().parts().get(i).x(), design().parts().get(i).y())));
        selectedWires.forEach(i -> {
            points.add(design().wires().get(i).start());
            points.add(design().wires().get(i).end());
        });
        int minX = points.stream().mapToInt(GridPoint::x).min().orElse(0);
        int maxX = points.stream().mapToInt(GridPoint::x).max().orElse(0);
        int minY = points.stream().mapToInt(GridPoint::y).min().orElse(0);
        int maxY = points.stream().mapToInt(GridPoint::y).max().orElse(0);
        pivot = new GridPoint(Math.floorDiv(minX + maxX, 2), Math.floorDiv(minY + maxY, 2));
        return pivot;
    }

    /** Applique une transformation de la feuille à la sélection et aux sondes qu'elle porte. */
    private SchematicDesign transformed(UnaryOperator<GridPoint> move,
                                        UnaryOperator<Orientation> turn) {
        SchematicDesign design = design();
        List<Part> parts = new ArrayList<>(design.parts());
        for (int i : selectedParts) {
            Part part = parts.get(i);
            GridPoint at = move.apply(new GridPoint(part.x(), part.y()));
            parts.set(i, new Part(part.kind(), at.x(), at.y(), turn.apply(part.orientation()),
                    part.ref(), part.values()));
        }
        List<WireSegment> wires = new ArrayList<>(design.wires());
        for (int i : selectedWires) {
            wires.set(i, new WireSegment(move.apply(wires.get(i).start()),
                    move.apply(wires.get(i).end())));
        }
        List<GridPoint> probes = design.probes().stream()
                .map(probe -> onSelection(probe) ? move.apply(probe) : probe).toList();
        return new SchematicDesign(design.name(), design.family(), parts, wires, probes);
    }

    private boolean onSelection(GridPoint probe) {
        for (int i : selectedWires) {
            if (design().wires().get(i).contains(probe)) {
                return true;
            }
        }
        for (int i : selectedParts) {
            Part part = design().parts().get(i);
            if (new GridPoint(part.x(), part.y()).equals(probe)
                    || pinPositions(design().withParts(List.of(part))).contains(probe)) {
                return true;
            }
        }
        return false;
    }

    /** Supprime la sélection, et les sondes qui ne touchent plus rien. */
    public boolean delete() {
        if (!hasSelection()) {
            return false;
        }
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < design().parts().size(); i++) {
            if (!selectedParts.contains(i)) {
                parts.add(design().parts().get(i));
            }
        }
        List<WireSegment> wires = new ArrayList<>();
        for (int i = 0; i < design().wires().size(); i++) {
            if (!selectedWires.contains(i)) {
                wires.add(design().wires().get(i));
            }
        }
        SchematicDesign rest = design().withParts(parts).withWires(wires);
        boolean done = commit(rest.withProbes(
                rest.probes().stream().filter(probe -> touches(rest, probe)).toList()));
        clearSelection();
        return done;
    }

    /** Copie la sélection, décalée, avec de nouveaux repères ; la copie devient la sélection. */
    public boolean duplicate() {
        if (!hasSelection()) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        List<WireSegment> wires = new ArrayList<>(design().wires());
        List<Integer> newParts = new ArrayList<>();
        List<Integer> newWires = new ArrayList<>();
        for (int i : selectedParts.stream().sorted().toList()) {
            Part part = design().parts().get(i);
            Optional<String> ref = ComponentCatalog.find(part.kind())
                    .flatMap(kind -> nextRef(kind, parts));
            if (ref.isPresent()) {
                newParts.add(parts.size());
                parts.add(part.movedBy(DUPLICATE_OFFSET, DUPLICATE_OFFSET).withRef(ref.get()));
            }
        }
        for (int i : selectedWires.stream().sorted().toList()) {
            newWires.add(wires.size());
            wires.add(design().wires().get(i).translated(DUPLICATE_OFFSET, DUPLICATE_OFFSET));
        }
        if (!commit(design().withParts(parts).withWires(wires))) {
            return false;
        }
        clearSelection();
        selectedParts.addAll(newParts);
        selectedWires.addAll(newWires);
        return true;
    }

    /**
     * Trace un fil en L : un segment horizontal et un vertical, puis range les segments alignés.
     *
     * @param horizontalFirst {@code true} pour partir à l'horizontale
     * @return {@code false} si les deux points sont confondus ou si une limite est dépassée
     */
    public boolean addWire(GridPoint from, GridPoint to, boolean horizontalFirst) {
        List<WireSegment> added = route(from, to, horizontalFirst);
        if (added.isEmpty()) {
            return false;
        }
        List<WireSegment> wires = new ArrayList<>(design().wires());
        wires.addAll(added);
        merge(wires, new HashSet<>(pinPositions(design())));
        boolean done = commit(design().withWires(wires));
        if (done) {
            clearSelection(); // les numéros de fils ont pu changer
        }
        return done;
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
    private static void merge(List<WireSegment> wires, Set<GridPoint> pins) {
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

    /** Pose une sonde, ou retire celle qui est déjà là. Elle doit toucher un fil ou un composant. */
    public boolean toggleProbe(GridPoint at) {
        List<GridPoint> probes = new ArrayList<>(design().probes());
        if (!probes.remove(at)) {
            if (probes.size() >= SchematicLimits.MAX_PROBES || !touches(design(), at)) {
                return false;
            }
            probes.add(at);
        }
        return commit(design().withProbes(probes));
    }

    private static boolean touches(SchematicDesign design, GridPoint point) {
        return pinPositions(design).contains(point)
                || design.wires().stream().anyMatch(wire -> wire.contains(point))
                || design.parts().stream().anyMatch(part -> part.kind().equals("ammeter")
                        && part.x() == point.x() && part.y() == point.y());
    }

    /** @return {@code false} si la valeur est hors bornes ou incohérente avec les autres */
    public boolean setValue(int index, ParamSpec param, double value) {
        if (!param.accepts(value)) {
            return false;
        }
        Part changed = design().parts().get(index).withValue(param, value);
        SchematicDesign alone = SchematicDesign.EMPTY.withParts(List.of(changed));
        if (!DesignValidator.validate(alone).isEmpty()) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        parts.set(index, changed);
        return commit(design().withParts(parts));
    }

    /** Bascule un interrupteur, ou le niveau d'une entrée. */
    public boolean toggle(int index) {
        Part part = design().parts().get(index);
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null) {
            return false;
        }
        ParamSpec param = kind.role() == Role.INPUT ? ComponentCatalog.LEVEL
                : ComponentCatalog.CLOSED;
        return kind.params().contains(param)
                && setValue(index, param, part.value(param) >= 0.5 ? 0.0 : 1.0);
    }

    public boolean setName(String name) {
        return name.length() <= SchematicLimits.MAX_NAME_LENGTH && commit(design().withName(name));
    }

    public boolean setFamily(String family) {
        return commit(design().withFamily(family));
    }

    public boolean canUndo() {
        return history.canUndo();
    }

    public boolean canRedo() {
        return history.canRedo();
    }

    public void undo() {
        history.undo();
        clearSelection();
    }

    public void redo() {
        history.redo();
        clearSelection();
    }

    /** Enregistre un nouvel état s'il respecte les tailles maximales. */
    private boolean commit(SchematicDesign next) {
        if (next.parts().size() > SchematicLimits.MAX_PARTS
                || next.wires().size() > SchematicLimits.MAX_WIRES
                || next.parts().stream().anyMatch(part -> outside(part.x(), part.y()))
                || next.wires().stream().anyMatch(wire -> outside(wire.x1(), wire.y1())
                        || outside(wire.x2(), wire.y2()))
                || next.probes().stream().anyMatch(probe -> outside(probe.x(), probe.y()))) {
            return false;
        }
        history.push(next);
        return true;
    }

    private static boolean outside(int x, int y) {
        int max = SchematicLimits.MAX_COORDINATE;
        return Math.abs(x) > max || Math.abs(y) > max;
    }
}
