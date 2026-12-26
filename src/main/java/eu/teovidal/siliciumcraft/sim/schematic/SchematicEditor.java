package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.function.UnaryOperator;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.History;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Selection;
import eu.teovidal.siliciumcraft.sim.sheet.SheetEditing;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry.Box;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * État d'édition d'un schéma, sans affichage : le dessin, son historique et la sélection. L'écran
 * traduit la souris et le clavier en appels de cette classe.
 *
 * <p>La sélection désigne les composants et les fils par leur numéro dans les listes du schéma ; elle
 * n'est pas dans l'historique, et annuler la vide. Une opération qui dépasserait
 * {@link SchematicLimits} est refusée et ne change rien.
 */
public final class SchematicEditor implements SheetEditing {

    /** Noms des broches d'entrée, dans l'ordre où ils sont donnés. */
    private static final List<String> INPUT_NAMES = List.of("A", "B", "C", "D");
    private static final String OUTPUT_NAME = "Y";
    /** Décalage d'une copie, en pas de grille. */
    private static final int DUPLICATE_OFFSET = 2;

    private final History<SchematicDesign> history;
    private final Selection selection = new Selection();

    public SchematicEditor(SchematicDesign design) {
        this.history = new History<>(design);
    }

    public SchematicDesign design() {
        return history.present();
    }

    // ---- Sélection -------------------------------------------------------------

    @Override
    public Set<Integer> selectedParts() {
        return selection.parts();
    }

    @Override
    public Set<Integer> selectedWires() {
        return selection.wires();
    }

    /** @return le composant sélectionné, s'il est le seul élément sélectionné */
    @Override
    public OptionalInt singlePart() {
        return selection.singlePart();
    }

    @Override
    public boolean hasSelection() {
        return !selection.isEmpty();
    }

    @Override
    public void clearSelection() {
        selection.clear();
    }

    /** Sélectionne un seul composant, à la place de la sélection courante. */
    @Override
    public void selectPart(int index) {
        selection.set(List.of(index), List.of());
    }

    /** Sélectionne un seul fil, à la place de la sélection courante. */
    @Override
    public void selectWire(int index) {
        selection.set(List.of(), List.of(index));
    }

    /** Ajoute le composant à la sélection, ou l'en retire. */
    @Override
    public void togglePartSelection(int index) {
        selection.togglePart(index);
    }

    /** Sélection au rectangle : les composants dont l'origine et les fils dont les bouts sont dedans. */
    @Override
    public void selectRect(double x1, double y1, double x2, double y2) {
        selection.selectRect(x1, y1, x2, y2, origins(), design().wires());
    }

    private List<GridPoint> origins() {
        return design().parts().stream().map(part -> new GridPoint(part.x(), part.y())).toList();
    }

    /** @return la boîte du dessin d'un composant, orientation comprise, broches incluses */
    public static Box bounds(Part part) {
        Optional<ComponentKind> kind = ComponentCatalog.find(part.kind());
        return SheetGeometry.bounds(
                kind.map(k -> k.symbol().apply(part)).orElse(List.of()),
                kind.map(k -> k.pins().stream().map(Pin::position).toList()).orElse(List.of()),
                part.orientation(), part.x(), part.y());
    }

    /** @return la boîte de tout le dessin, composants et fils ; il en faut au moins un */
    public static Box bounds(SchematicDesign design) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (Box box : boxes(design)) {
            minX = Math.min(minX, box.minX());
            minY = Math.min(minY, box.minY());
            maxX = Math.max(maxX, box.maxX());
            maxY = Math.max(maxY, box.maxY());
        }
        return new Box(minX, minY, maxX, maxY);
    }

    /** @return la boîte de chaque composant, puis de chaque fil */
    public static List<Box> boxes(SchematicDesign design) {
        List<Box> boxes = new ArrayList<>(design.parts().stream().map(SchematicEditor::bounds).toList());
        design.wires().forEach(wire -> boxes.add(new Box(wire.x1(), wire.y1(), wire.x2(), wire.y2())));
        return boxes;
    }

    /** @return le composant visé ; le plus petit si plusieurs boîtes se recouvrent */
    @Override
    public OptionalInt partAt(double x, double y) {
        return SheetGeometry.smallestAt(design().parts().stream().map(SchematicEditor::bounds).toList(), x, y);
    }

    /** @return le fil le plus proche, à portée de la souris */
    @Override
    public OptionalInt wireAt(double x, double y) {
        return SheetGeometry.wireAt(design().wires(), x, y);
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

    /** Voir {@link SheetGeometry#branches}. */
    public static Map<GridPoint, Integer> branches(SchematicDesign design) {
        return SheetGeometry.branches(pinPositions(design), design.wires());
    }

    // ---- Modifications ---------------------------------------------------------

    /**
     * @return {@code true} si les deux dessins ne diffèrent que par des réglages (valeurs, interrupteurs,
     *         sondes, nom) : mêmes composants aux mêmes places, mêmes fils, même technologie. La simulation
     *         en cours peut alors continuer.
     */
    public static boolean sameLayout(SchematicDesign a, SchematicDesign b) {
        if (!a.family().equals(b.family()) || !a.wires().equals(b.wires()) || a.parts().size() != b.parts().size()) {
            return false;
        }
        for (int i = 0; i < a.parts().size(); i++) {
            Part first = a.parts().get(i);
            Part second = b.parts().get(i);
            if (!first.kind().equals(second.kind()) || first.x() != second.x() || first.y() != second.y()
                    || first.orientation() != second.orientation() || !first.ref().equals(second.ref())) {
                return false;
            }
        }
        return true;
    }

    /** Remplace tout le plan, nom compris. Annulable. */
    public boolean replace(SchematicDesign other) {
        clearSelection();
        return commit(other);
    }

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
            case GROUND, SUPPLY, SUPPLY_NEGATIVE -> Optional.of(kind.refPrefix()); // toutes reliées : même nom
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

    @Override
    public boolean move(int dx, int dy) {
        SchematicDesign next = moved(dx, dy);
        selection.forgetPivot();
        return commit(next);
    }

    /** Tourne la sélection d'un quart de tour horaire autour de son centre. */
    @Override
    public boolean rotate() {
        return commit(transformed(selection.quarterTurn(origins(), design().wires()),
                Orientation::rotated));
    }

    /** Retourne la sélection de gauche à droite. */
    @Override
    public boolean flip() {
        return commit(transformed(selection.mirror(origins(), design().wires()),
                Orientation::flipped));
    }

    /** Applique une transformation de la feuille à la sélection et aux sondes qu'elle porte. */
    private SchematicDesign transformed(UnaryOperator<GridPoint> move,
                                        UnaryOperator<Orientation> turn) {
        SchematicDesign design = design();
        List<Part> parts = new ArrayList<>(design.parts());
        for (int i : selection.parts()) {
            Part part = parts.get(i);
            GridPoint at = move.apply(new GridPoint(part.x(), part.y()));
            parts.set(i, new Part(part.kind(), at.x(), at.y(), turn.apply(part.orientation()),
                    part.ref(), part.values()));
        }
        List<WireSegment> wires = new ArrayList<>(design.wires());
        for (int i : selection.wires()) {
            wires.set(i, new WireSegment(move.apply(wires.get(i).start()),
                    move.apply(wires.get(i).end())));
        }
        List<GridPoint> probes = design.probes().stream()
                .map(probe -> onSelection(probe) ? move.apply(probe) : probe).toList();
        return new SchematicDesign(design.name(), design.family(), parts, wires, probes);
    }

    private boolean onSelection(GridPoint probe) {
        for (int i : selection.wires()) {
            if (design().wires().get(i).contains(probe)) {
                return true;
            }
        }
        for (int i : selection.parts()) {
            Part part = design().parts().get(i);
            if (new GridPoint(part.x(), part.y()).equals(probe)
                    || pinPositions(design().withParts(List.of(part))).contains(probe)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Retire un composant grillé, et les sondes qui ne touchent plus rien. Le reste de la sélection
     * est conservé. Annulable, comme un effacement.
     *
     * @return {@code false} si ce composant n'est plus sur le schéma
     */
    public boolean burn(Part part) {
        // Sans les valeurs : un réglage a pu changer pendant que la simulation le voyait griller.
        int index = IntStream.range(0, design().parts().size()).filter(i -> {
            Part each = design().parts().get(i);
            return each.kind().equals(part.kind()) && each.ref().equals(part.ref()) && each.x() == part.x()
                    && each.y() == part.y();
        }).findFirst().orElse(-1);
        if (index < 0) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        parts.remove(index);
        SchematicDesign rest = design().withParts(parts);
        boolean done = commit(rest.withProbes(
                rest.probes().stream().filter(probe -> touches(rest, probe)).toList()));
        // Les composants suivants ont reculé d'un rang.
        selection.set(selection.parts().stream().filter(i -> i != index)
                .map(i -> i > index ? i - 1 : i).toList(), selection.wires());
        return done;
    }

    /** Supprime la sélection, et les sondes qui ne touchent plus rien. */
    @Override
    public boolean delete() {
        if (!hasSelection()) {
            return false;
        }
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < design().parts().size(); i++) {
            if (!selection.parts().contains(i)) {
                parts.add(design().parts().get(i));
            }
        }
        List<WireSegment> wires = new ArrayList<>();
        for (int i = 0; i < design().wires().size(); i++) {
            if (!selection.wires().contains(i)) {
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
    @Override
    public boolean duplicate() {
        if (!hasSelection()) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        List<WireSegment> wires = new ArrayList<>(design().wires());
        List<Integer> newParts = new ArrayList<>();
        List<Integer> newWires = new ArrayList<>();
        for (int i : selection.parts().stream().sorted().toList()) {
            Part part = design().parts().get(i);
            Optional<String> ref = ComponentCatalog.find(part.kind())
                    .flatMap(kind -> nextRef(kind, parts));
            if (ref.isPresent()) {
                newParts.add(parts.size());
                parts.add(part.movedBy(DUPLICATE_OFFSET, DUPLICATE_OFFSET).withRef(ref.get()));
            }
        }
        for (int i : selection.wires().stream().sorted().toList()) {
            newWires.add(wires.size());
            wires.add(design().wires().get(i).translated(DUPLICATE_OFFSET, DUPLICATE_OFFSET));
        }
        if (!commit(design().withParts(parts).withWires(wires))) {
            return false;
        }
        selection.set(newParts, newWires);
        return true;
    }

    /**
     * Trace un fil en L : un segment horizontal et un vertical, puis range les segments alignés.
     *
     * @param horizontalFirst {@code true} pour partir à l'horizontale
     * @return {@code false} si les deux points sont confondus ou si une limite est dépassée
     */
    @Override
    public boolean addWire(GridPoint from, GridPoint to, boolean horizontalFirst) {
        List<WireSegment> added = SheetGeometry.route(from, to, horizontalFirst);
        if (added.isEmpty()) {
            return false;
        }
        List<WireSegment> wires = new ArrayList<>(design().wires());
        wires.addAll(added);
        SheetGeometry.merge(wires, new HashSet<>(pinPositions(design())));
        boolean done = commit(design().withWires(wires));
        if (done) {
            clearSelection(); // les numéros de fils ont pu changer
        }
        return done;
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
        if (!param.acceptsTyped(value)) {
            return false;
        }
        Part part = design().parts().get(index);
        // Un convertisseur décoché ne laisse pas de trace : le plan redevient celui d'avant, empreinte comprise.
        Part changed = param == ComponentCatalog.ADC && value == param.defaultValue()
                ? part.withoutValue(param) : part.withValue(param, value);
        SchematicDesign alone = SchematicDesign.EMPTY.withParts(List.of(changed));
        if (!DesignValidator.validate(alone).isEmpty()) {
            return false;
        }
        List<Part> parts = new ArrayList<>(design().parts());
        parts.set(index, changed);
        return commit(design().withParts(parts));
    }

    /** Bascule le réglage à deux positions d'un composant : interrupteur, niveau d'une entrée, sens d'un jack. */
    public boolean toggle(int index) {
        Part part = design().parts().get(index);
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null) {
            return false;
        }
        // Le convertisseur ne se coche pas d'un double-clic : il change la largeur d'une broche.
        return kind.params().stream()
                .filter(param -> ComponentCatalog.isToggle(param) && param != ComponentCatalog.ADC).findFirst()
                .filter(param -> cycle(index, param)).isPresent();
    }

    /** Passe un réglage à positions à la suivante ; après la dernière, il revient à la première. */
    public boolean cycle(int index, ParamSpec param) {
        int positions = ComponentCatalog.positionsOf(param);
        if (positions == 0) {
            return false;
        }
        long position = Math.round(design().parts().get(index).value(param));
        return setValue(index, param, (position + 1) % positions);
    }

    public boolean setName(String name) {
        return name.length() <= SchematicLimits.MAX_NAME_LENGTH && commit(design().withName(name));
    }

    public boolean setFamily(String family) {
        return commit(design().withFamily(family));
    }

    @Override
    public boolean canUndo() {
        return history.canUndo();
    }

    @Override
    public boolean canRedo() {
        return history.canRedo();
    }

    @Override
    public void undo() {
        history.undo();
        clearSelection();
    }

    @Override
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
