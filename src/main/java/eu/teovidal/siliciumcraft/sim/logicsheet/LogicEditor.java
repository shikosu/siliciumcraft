package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.logic.GateScale;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.History;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Selection;
import eu.teovidal.siliciumcraft.sim.sheet.SheetEditing;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * État d'édition d'un plan logique, sans affichage : le pendant de
 * {@link eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor}. On édite une feuille à la fois, la
 * principale ou un sous-circuit ; l'historique porte sur le plan entier.
 *
 * <p>Une opération qui dépasserait {@link LogicLimits} est refusée et ne change rien. Les modèles de
 * porte que plus aucune feuille n'utilise sont retirés du plan. On peut ouvrir une puce de silicium pour la
 * regarder, pas la modifier.
 */
public final class LogicEditor implements SheetEditing {

    /** Décalage d'une copie, en pas de grille. */
    private static final int DUPLICATE_OFFSET = 2;
    private static final Pattern REF =
            Pattern.compile("[A-Za-z0-9_]{1," + LogicLimits.MAX_REF_LENGTH + "}");

    private final History<LogicDesign> history;
    private final Selection selection = new Selection();
    /** Sous-circuits ouverts, du premier au plus profond ; vide sur la feuille principale. */
    private final List<String> path = new ArrayList<>();

    public LogicEditor(LogicDesign design) {
        this.history = new History<>(design);
    }

    public LogicDesign design() {
        return history.present();
    }

    /** @return la feuille en cours d'édition */
    public LogicSheet sheet() {
        return path.isEmpty() ? design().sheet() : design().chip(path.getLast()).orElseThrow();
    }

    /** @return le plan vu depuis la feuille éditée : de quoi la simuler seule */
    public LogicDesign view() {
        return design().withSheet(sheet());
    }

    // ---- Hiérarchie ------------------------------------------------------------

    public List<String> path() {
        return List.copyOf(path);
    }

    public boolean isTop() {
        return path.isEmpty();
    }

    /** @return vrai dans une puce de silicium : la feuille se regarde, sans plus */
    public boolean isReadOnly() {
        return !path.isEmpty() && design().etchedChips().contains(path.getLast());
    }

    /** @return ce que gagnent les portes de cette feuille, si elle est dans une puce de silicium */
    public GateScale scale() {
        return path.stream().map(design().silicon()::get).filter(Objects::nonNull).findFirst()
                .map(Lithography::scale).orElse(GateScale.NONE);
    }

    /** Entre dans un sous-circuit. */
    public boolean openChip(String name) {
        if (design().chip(name).isEmpty() || path.contains(name)) {
            return false;
        }
        path.add(name);
        clearSelection();
        return true;
    }

    /** Remonte d'un niveau. */
    public boolean up() {
        if (path.isEmpty()) {
            return false;
        }
        path.removeLast();
        clearSelection();
        return true;
    }

    /** @return {@code true} si ce nom peut désigner une nouvelle puce */
    public boolean isFreeChipName(String name) {
        return !name.isBlank() && isValidName(name) && design().chip(name).isEmpty();
    }

    /** Ajoute au plan une puce vide, sans la poser. */
    public boolean createChip(String name) {
        if (!isFreeChipName(name)) {
            return false;
        }
        List<LogicSheet> chips = new ArrayList<>(design().chips());
        chips.add(new LogicSheet(name, List.of(), List.of()));
        return commit(design().withChips(chips));
    }

    /** @return {@code false} si poser cette puce ici ferait qu'un circuit se contienne lui-même */
    public boolean canPlaceChip(String name) {
        return path.isEmpty() || !contains(design(), name, path.getLast(), new HashSet<>());
    }

    /** La puce {@code from} est-elle, ou contient-elle, la puce {@code target} ? */
    private static boolean contains(LogicDesign design, String from, String target, Set<String> seen) {
        if (from.equals(target)) {
            return true;
        }
        return seen.add(from) && design.chip(from).stream().flatMap(chip -> chip.parts().stream())
                .anyMatch(part -> part.element() instanceof LogicElement.Chip inner
                        && contains(design, inner.sheetName(), target, seen));
    }

    /** Renomme la feuille éditée ; pour une puce, toutes ses instances suivent. */
    public boolean setName(String name) {
        if (!isValidName(name)) {
            return false;
        }
        if (path.isEmpty()) {
            return commit(design().withSheet(design().sheet().withName(name)));
        }
        String old = path.getLast();
        if (name.equals(old)) {
            return true;
        }
        if (!isFreeChipName(name)) {
            return false;
        }
        List<LogicSheet> chips = design().chips().stream()
                .map(chip -> renamed(chip.name().equals(old) ? chip.withName(name) : chip, old, name))
                .toList();
        LogicDesign next = design().withSheet(renamed(design().sheet(), old, name)).withChips(chips);
        path.set(path.size() - 1, name);
        if (!commit(next)) {
            path.set(path.size() - 1, old);
            return false;
        }
        return true;
    }

    private static LogicSheet renamed(LogicSheet sheet, String old, String name) {
        return sheet.withParts(sheet.parts().stream().map(part ->
                part.element() instanceof LogicElement.Chip chip && chip.sheetName().equals(old)
                        ? with(part, new LogicElement.Chip(name, chip.repeat())) : part).toList());
    }

    /** Remplace tout le plan (puce importée, par exemple) ; annulable. */
    public void replace(LogicDesign design) {
        history.push(design);
        trimPath();
        clearSelection();
    }

    // ---- Sélection ---------------------------------------------------------------

    @Override
    public Set<Integer> selectedParts() {
        return selection.parts();
    }

    @Override
    public Set<Integer> selectedWires() {
        return selection.wires();
    }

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

    @Override
    public void selectPart(int index) {
        selection.set(List.of(index), List.of());
    }

    @Override
    public void selectWire(int index) {
        selection.set(List.of(), List.of(index));
    }

    @Override
    public void togglePartSelection(int index) {
        selection.togglePart(index);
    }

    @Override
    public void selectRect(double x1, double y1, double x2, double y2) {
        selection.selectRect(x1, y1, x2, y2, origins(), sheet().wires());
    }

    private List<GridPoint> origins() {
        return sheet().parts().stream().map(LogicPart::origin).toList();
    }

    /** @return la boîte du dessin d'un élément, orientation comprise, broches incluses */
    public static SheetGeometry.Box bounds(LogicPart part, LogicDesign design) {
        return SheetGeometry.bounds(LogicSymbols.symbol(part, design),
                LogicSymbols.pins(part.element(), design).stream().map(LogicPin::position).toList(),
                part.orientation(), part.x(), part.y());
    }

    @Override
    public OptionalInt partAt(double x, double y) {
        LogicDesign design = design();
        return SheetGeometry.smallestAt(
                sheet().parts().stream().map(part -> bounds(part, design)).toList(), x, y);
    }

    @Override
    public OptionalInt wireAt(double x, double y) {
        return SheetGeometry.wireAt(sheet().wires(), x, y);
    }

    // ---- Connexions ----------------------------------------------------------------

    /** @return les positions des broches d'une feuille, doublons compris */
    public static List<GridPoint> pinPositions(LogicSheet sheet, LogicDesign design) {
        return LogicWiring.pinPositions(sheet, design);
    }

    // ---- Modifications -------------------------------------------------------------

    /**
     * Pose un élément avec son repère automatique, et le sélectionne. Pour une porte, utiliser
     * {@link #placeGate}.
     *
     * @return {@code false} si une limite est atteinte, si la puce provoquerait une récursion, ou pour
     *         une horloge dans un sous-circuit
     */
    public boolean place(LogicElement element, GridPoint at, Orientation orientation) {
        return place(element, at, orientation, design().gateModels());
    }

    /** Pose une porte, en ajoutant son modèle au plan s'il n'y est pas encore. */
    public boolean placeGate(GateModel model, GridPoint at, Orientation orientation) {
        List<GateModel> models = new ArrayList<>(design().gateModels());
        if (design().gateModel(model.id()).isEmpty()) {
            models.add(model);
        }
        return place(new LogicElement.Gate(model.id()), at, orientation, models);
    }

    private boolean place(LogicElement element, GridPoint at, Orientation orientation,
                          List<GateModel> models) {
        if (element instanceof LogicElement.Clock && !isTop()
                || element instanceof LogicElement.Chip chip
                && (design().chip(chip.sheetName()).isEmpty() || !canPlaceChip(chip.sheetName()))) {
            return false;
        }
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        LogicElement placed = element instanceof LogicElement.Label label ? fitted(label, at) : element;
        parts.add(new LogicPart(placed, at.x(), at.y(), orientation, nextRef(placed, parts)));
        if (!commit(withSheet(sheet().withParts(parts), models))) {
            return false;
        }
        selectPart(parts.size() - 1);
        return true;
    }

    /**
     * Une étiquette prend la largeur de ce qu'elle touche : celle des broches du fil visé, sinon celle
     * des étiquettes de même nom.
     */
    private LogicElement.Label fitted(LogicElement.Label label, GridPoint at) {
        LogicSheet sheet = sheet();
        NetMap nets = LogicWiring.netMap(sheet, design());
        OptionalInt net = nets.netAt(at);
        if (net.isPresent()) {
            for (LogicPart part : sheet.parts()) {
                for (LogicPin pin : LogicSymbols.pins(part.element(), design())) {
                    if (nets.netAt(part.positionOf(pin)).equals(net)) {
                        return new LogicElement.Label(label.name(), pin.width());
                    }
                }
            }
        }
        return sheet.parts().stream().map(LogicPart::element)
                .filter(element -> element instanceof LogicElement.Label other && other.name().equals(label.name()))
                .map(LogicElement.Label.class::cast).findFirst().orElse(label);
    }

    /** @return un nom de net encore libre sur la feuille : « N1 », « N2 »… */
    public String freeLabelName() {
        Set<String> used = new HashSet<>();
        sheet().parts().forEach(part -> {
            if (part.element() instanceof LogicElement.Label label) {
                used.add(label.name());
            }
        });
        int number = 1;
        while (used.contains("N" + number)) {
            number++;
        }
        return "N" + number;
    }

    /** Entrées A, B, C…, sorties Y, Y1…, horloges CLK, CLK1… ; les autres sont numérotés. */
    private static String nextRef(LogicElement element, List<LogicPart> parts) {
        Set<String> used = new HashSet<>();
        parts.forEach(part -> used.add(part.ref()));
        Stream<String> preferred = switch (element) {
            case LogicElement.Input input ->
                    "ABCDEFGHIJKLMNOPQRSTUVWXZ".chars().mapToObj(c -> String.valueOf((char) c));
            case LogicElement.Output output -> Stream.of("Y");
            case LogicElement.Clock clock -> Stream.of("CLK");
            default -> Stream.empty();
        };
        String prefix = switch (element) {
            case LogicElement.Gate gate -> "U";
            case LogicElement.Input input -> "IN";
            case LogicElement.Output output -> "Y";
            case LogicElement.Constant constant -> "K";
            case LogicElement.Clock clock -> "CLK";
            case LogicElement.Splitter splitter -> "SP";
            case LogicElement.Slicer slicer -> "SP";
            case LogicElement.Label label -> "L";
            case LogicElement.Chip chip -> "IC";
        };
        return preferred.filter(ref -> !used.contains(ref)).findFirst().orElseGet(() -> {
            int number = 1;
            while (used.contains(prefix + number)) {
                number++;
            }
            return prefix + number;
        });
    }

    /** @return ce que donnerait le déplacement de la sélection ; les autres fils ne suivent pas */
    public LogicSheet moved(int dx, int dy) {
        return transformed(point -> point.plus(dx, dy), UnaryOperator.identity());
    }

    @Override
    public boolean move(int dx, int dy) {
        LogicSheet next = moved(dx, dy);
        selection.forgetPivot();
        return commit(withSheet(next, design().gateModels()));
    }

    @Override
    public boolean rotate() {
        return commit(withSheet(transformed(selection.quarterTurn(origins(), sheet().wires()),
                Orientation::rotated), design().gateModels()));
    }

    @Override
    public boolean flip() {
        return commit(withSheet(transformed(selection.mirror(origins(), sheet().wires()),
                Orientation::flipped), design().gateModels()));
    }

    private LogicSheet transformed(UnaryOperator<GridPoint> move, UnaryOperator<Orientation> turn) {
        LogicSheet sheet = sheet();
        List<LogicPart> parts = new ArrayList<>(sheet.parts());
        for (int i : selection.parts()) {
            LogicPart part = parts.get(i);
            GridPoint at = move.apply(part.origin());
            parts.set(i, new LogicPart(part.element(), at.x(), at.y(),
                    turn.apply(part.orientation()), part.ref()));
        }
        List<WireSegment> wires = new ArrayList<>(sheet.wires());
        for (int i : selection.wires()) {
            wires.set(i, new WireSegment(move.apply(wires.get(i).start()),
                    move.apply(wires.get(i).end())));
        }
        return sheet.withParts(parts).withWires(wires);
    }

    @Override
    public boolean delete() {
        if (!hasSelection()) {
            return false;
        }
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        selection.parts().stream().sorted((a, b) -> b - a).forEach(i -> parts.remove((int) i));
        List<WireSegment> wires = new ArrayList<>(sheet().wires());
        selection.wires().stream().sorted((a, b) -> b - a).forEach(i -> wires.remove((int) i));
        boolean done = commit(withSheet(sheet().withParts(parts).withWires(wires),
                design().gateModels()));
        clearSelection();
        return done;
    }

    @Override
    public boolean duplicate() {
        if (!hasSelection()) {
            return false;
        }
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        List<WireSegment> wires = new ArrayList<>(sheet().wires());
        List<Integer> newParts = new ArrayList<>();
        List<Integer> newWires = new ArrayList<>();
        for (int i : selection.parts().stream().sorted().toList()) {
            LogicPart part = sheet().parts().get(i);
            newParts.add(parts.size());
            parts.add(new LogicPart(part.element(), part.x() + DUPLICATE_OFFSET,
                    part.y() + DUPLICATE_OFFSET, part.orientation(), nextRef(part.element(), parts)));
        }
        for (int i : selection.wires().stream().sorted().toList()) {
            newWires.add(wires.size());
            wires.add(sheet().wires().get(i).translated(DUPLICATE_OFFSET, DUPLICATE_OFFSET));
        }
        if (!commit(withSheet(sheet().withParts(parts).withWires(wires), design().gateModels()))) {
            return false;
        }
        selection.set(newParts, newWires);
        return true;
    }

    // ---- Déplacement avec les fils -------------------------------------------------

    /** @return ce que donnerait le déplacement de la sélection avec les fils qui y tiennent */
    public WireDrag.Result dragged(int dx, int dy) {
        return WireDrag.drag(design(), sheet(), selectedParts(), selectedWires(), dx, dy);
    }

    /**
     * Déplace la sélection en gardant ses fils attachés.
     *
     * @return {@code false} si la feuille est en consultation ou si une limite est dépassée
     */
    public boolean drag(int dx, int dy) {
        Set<Integer> parts = selectedParts();
        WireDrag.Result result = dragged(dx, dy);
        selection.forgetPivot();
        if (!commit(withSheet(result.sheet(), design().gateModels()))) {
            return false;
        }
        selection.set(parts, result.selectedWires());
        return true;
    }

    // ---- Presse-papiers ------------------------------------------------------------

    /** @return la sélection, ou vide s'il n'y en a pas */
    public Optional<LogicClip> copy() {
        if (!hasSelection()) {
            return Optional.empty();
        }
        List<LogicPart> parts = selection.parts().stream().sorted().map(sheet().parts()::get).toList();
        List<WireSegment> wires = selection.wires().stream().sorted().map(sheet().wires()::get).toList();
        List<GridPoint> points = new ArrayList<>(parts.stream().map(LogicPart::origin).toList());
        wires.forEach(wire -> points.add(wire.start()));
        GridPoint anchor = new GridPoint(points.stream().mapToInt(GridPoint::x).min().orElse(0),
                points.stream().mapToInt(GridPoint::y).min().orElse(0));
        return Optional.of(new LogicClip(design(), parts, wires, anchor, this));
    }

    /**
     * Colle une copie et la sélectionne. Les sous-circuits et les portes qui manquent au plan y sont
     * ajoutés. Les repères déjà pris sont renumérotés ; les étiquettes gardent leur nom.
     *
     * @param at        où poser le coin haut gauche de la copie
     * @param permitted les portes que le joueur a le droit d'utiliser
     * @return vide si la copie est collée
     */
    public Optional<LogicClip.Refusal> paste(LogicClip clip, GridPoint at, Predicate<GateModel> permitted) {
        if (isReadOnly()) {
            return Optional.of(LogicClip.Refusal.READ_ONLY);
        }
        if (!isTop() && clip.parts().stream().anyMatch(part -> part.element() instanceof LogicElement.Clock)) {
            return Optional.of(LogicClip.Refusal.CLOCK);
        }
        // Refus avant de renuméroter : une feuille ne prend pas plus de pièces que sa limite.
        if (sheet().parts().size() + clip.parts().size() > LogicLimits.MAX_PARTS
                || sheet().wires().size() + clip.wires().size() > LogicLimits.MAX_WIRES) {
            return Optional.of(LogicClip.Refusal.LIMIT);
        }
        ChipLibrary.Adoption adopted;
        try {
            LogicDesign fragment = clip.source().withSheet(new LogicSheet("", clip.parts(), List.of()));
            adopted = ChipLibrary.adopt(design(), fragment.withGateModels(usedModels(fragment)),
                    clip.owner() == this);
        } catch (ErcException impossible) {
            return Optional.of(LogicClip.Refusal.CONFLICT);
        }
        LogicDesign library = adopted.design();
        Set<String> brought = new HashSet<>();
        for (LogicPart part : adopted.parts()) {
            if (part.element() instanceof LogicElement.Chip chip) {
                if (!path.isEmpty() && contains(library, chip.sheetName(), path.getLast(), new HashSet<>())) {
                    return Optional.of(LogicClip.Refusal.RECURSION);
                }
                brought.add(chip.sheetName());
            }
        }
        Set<UUID> gates = new HashSet<>();
        Stream.concat(Stream.of(adopted.parts()), brought.stream().flatMap(name -> Stream.concat(Stream.of(name),
                library.chip(name).map(library::chipsInside).orElse(Set.of()).stream()))
                .flatMap(name -> library.chip(name).stream()).map(LogicSheet::parts))
                .flatMap(List::stream).forEach(part -> {
                    if (part.element() instanceof LogicElement.Gate gate) {
                        gates.add(gate.modelId());
                    }
                });
        if (!gates.stream().allMatch(id -> library.gateModel(id).map(permitted::test).orElse(false))) {
            return Optional.of(LogicClip.Refusal.GATE);
        }

        int dx = at.x() - clip.anchor().x();
        int dy = at.y() - clip.anchor().y();
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        List<WireSegment> wires = new ArrayList<>(sheet().wires());
        List<Integer> newParts = new ArrayList<>();
        List<Integer> newWires = new ArrayList<>();
        for (LogicPart part : adopted.parts()) {
            boolean taken = parts.stream().anyMatch(other -> other.ref().equals(part.ref()));
            newParts.add(parts.size());
            parts.add(new LogicPart(part.element(), part.x() + dx, part.y() + dy, part.orientation(),
                    taken ? nextRef(part.element(), parts) : part.ref()));
        }
        for (WireSegment wire : clip.wires()) {
            newWires.add(wires.size());
            wires.add(wire.translated(dx, dy));
        }
        LogicDesign next = library;
        LogicSheet pasted = sheet().withParts(parts).withWires(wires);
        next = path.isEmpty() ? next.withSheet(pasted) : next.withChips(next.chips().stream()
                .map(chip -> chip.name().equals(path.getLast()) ? pasted : chip).toList());
        if (!commit(next)) {
            return Optional.of(LogicClip.Refusal.LIMIT);
        }
        selection.set(newParts, newWires);
        return Optional.empty();
    }

    /** @return les modèles que les pièces à coller et leurs sous-circuits utilisent */
    private static List<GateModel> usedModels(LogicDesign fragment) {
        Set<UUID> used = new HashSet<>();
        Stream.concat(Stream.of(fragment.sheet()), fragment.chipsInside(fragment.sheet()).stream()
                        .flatMap(name -> fragment.chip(name).stream()))
                .flatMap(sheet -> sheet.parts().stream()).forEach(part -> {
                    if (part.element() instanceof LogicElement.Gate gate) {
                        used.add(gate.modelId());
                    }
                });
        return fragment.gateModels().stream().filter(model -> used.contains(model.id())).toList();
    }

    /** Trace un fil en L, puis range les segments alignés. */
    @Override
    public boolean addWire(GridPoint from, GridPoint to, boolean horizontalFirst) {
        List<WireSegment> added = SheetGeometry.route(from, to, horizontalFirst);
        if (added.isEmpty()) {
            return false;
        }
        List<WireSegment> wires = new ArrayList<>(sheet().wires());
        wires.addAll(added);
        SheetGeometry.merge(wires, new HashSet<>(pinPositions(sheet(), design())));
        boolean done = commit(withSheet(sheet().withWires(wires), design().gateModels()));
        if (done) {
            clearSelection(); // les numéros de fils ont pu changer
        }
        return done;
    }

    /** Renomme un élément : pour une entrée ou une sortie, c'est le nom du port. */
    public boolean setRef(int index, String ref) {
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        LogicPart part = parts.get(index);
        if (part.ref().equals(ref)) {
            return true;
        }
        if (!REF.matcher(ref).matches() || parts.stream().anyMatch(p -> p.ref().equals(ref))) {
            return false;
        }
        parts.set(index, new LogicPart(part.element(), part.x(), part.y(), part.orientation(), ref));
        LogicDesign next = withSheet(sheet().withParts(parts), design().gateModels());
        if (!path.isEmpty() && part.element() instanceof LogicElement.Input) {
            next = renamedCommon(next, path.getLast(), part.ref(), ref);
        }
        return commit(next);
    }

    /** Un port renommé reste commun sur les copies de sa puce. */
    private static LogicDesign renamedCommon(LogicDesign design, String chipName, String old, String name) {
        UnaryOperator<LogicSheet> follow = sheet -> sheet.withParts(sheet.parts().stream().map(part ->
                part.element() instanceof LogicElement.Chip chip && chip.sheetName().equals(chipName)
                        && chip.repeat().common().contains(old)
                        ? with(part, new LogicElement.Chip(chipName, new Repeat(chip.repeat().copies(),
                                chip.repeat().common().stream().map(c -> c.equals(old) ? name : c).toList())))
                        : part).toList());
        return design.withSheet(follow.apply(design.sheet()))
                .withChips(design.chips().stream().map(follow).toList());
    }

    /**
     * Règle un élément (largeur, valeur, période).
     *
     * @return {@code false} si la largeur, la valeur ou la période est hors bornes
     */
    public boolean setElement(int index, LogicElement element) {
        if (!isValid(element)) {
            return false;
        }
        List<LogicPart> parts = new ArrayList<>(sheet().parts());
        parts.set(index, with(parts.get(index), element));
        return commit(withSheet(sheet().withParts(parts), design().gateModels()));
    }

    private boolean isValid(LogicElement element) {
        return switch (element) {
            case LogicElement.Input input -> isWidth(input.width(), 1);
            case LogicElement.Output output -> isWidth(output.width(), 1);
            case LogicElement.Constant constant -> isWidth(constant.width(), 1)
                    && (constant.width() == 32 || constant.value() >>> constant.width() == 0);
            case LogicElement.Splitter splitter -> isWidth(splitter.width(), 2);
            case LogicElement.Slicer slicer -> isWidth(slicer.width(), 2) && LogicValidator.isValidSlices(slicer);
            case LogicElement.Clock clock -> isTop() && clock.isValid();
            case LogicElement.Label label -> isWidth(label.width(), 1) && LogicValidator.isValidLabel(label.name());
            case LogicElement.Gate gate -> design().gateModel(gate.modelId()).isPresent() && isValidRepeat(gate);
            case LogicElement.Chip chip -> design().chip(chip.sheetName()).isPresent() && isValidRepeat(chip);
        };
    }

    /** Les copies tiennent sur les bus, et seules des entrées sont communes. */
    private boolean isValidRepeat(LogicElement element) {
        Repeat repeat = element.repeat();
        List<LogicPin> base = LogicSymbols.basePins(element, design());
        Set<String> inputs = new HashSet<>();
        for (int i = 0; i < base.size(); i++) {
            if (LogicSymbols.isInput(base.get(i))) {
                inputs.add(LogicSymbols.pinKey(base.get(i), i));
            }
        }
        return repeat.isValid() && inputs.containsAll(repeat.common())
                && LogicSymbols.pins(element, design()).stream()
                        .allMatch(pin -> pin.width() <= LogicLimits.MAX_WIDTH || repeat.copies() == 1);
    }

    private static boolean isWidth(int width, int min) {
        return width >= min && width <= LogicLimits.MAX_WIDTH;
    }

    private static boolean isValidName(String name) {
        return name.length() <= LogicLimits.MAX_NAME_LENGTH && !name.contains("/")
                && !name.contains("#") && name.chars().noneMatch(c -> c < ' ' || c == '§');
    }

    private static LogicPart with(LogicPart part, LogicElement element) {
        return new LogicPart(element, part.x(), part.y(), part.orientation(), part.ref());
    }

    // ---- Historique ------------------------------------------------------------------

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
        trimPath();
        clearSelection();
    }

    @Override
    public void redo() {
        history.redo();
        trimPath();
        clearSelection();
    }

    /** Referme les puces qui n'existent plus après une annulation. */
    private void trimPath() {
        for (int i = 0; i < path.size(); i++) {
            if (design().chip(path.get(i)).isEmpty()) {
                path.subList(i, path.size()).clear();
            }
        }
    }

    /** @return le plan où la feuille éditée est remplacée */
    private LogicDesign withSheet(LogicSheet sheet, List<GateModel> models) {
        if (path.isEmpty()) {
            return design().withSheet(sheet).withGateModels(models);
        }
        String open = path.getLast();
        return design().withGateModels(models).withChips(design().chips().stream()
                .map(chip -> chip.name().equals(open) ? sheet : chip).toList());
    }

    /** Enregistre un nouvel état s'il respecte les tailles maximales. */
    private boolean commit(LogicDesign next) {
        Set<UUID> used = new HashSet<>();
        Stream.concat(Stream.of(next.sheet()), next.chips().stream())
                .flatMap(sheet -> sheet.parts().stream()).forEach(part -> {
                    if (part.element() instanceof LogicElement.Gate gate) {
                        used.add(gate.modelId());
                    }
                });
        LogicDesign pruned = next.withGateModels(
                next.gateModels().stream().filter(model -> used.contains(model.id())).toList());
        if (changesSilicon(next) || pruned.chips().size() > LogicLimits.MAX_CHIPS
                || pruned.gateModels().size() > LogicLimits.MAX_GATE_MODELS
                || Stream.concat(Stream.of(pruned.sheet()), pruned.chips().stream())
                        .anyMatch(LogicEditor::tooLarge)) {
            return false;
        }
        history.push(pruned);
        return true;
    }

    /** Une puce gravée ne change plus : sinon elle ne correspondrait plus à l'item à souder. */
    private boolean changesSilicon(LogicDesign next) {
        return design().etchedChips().stream().anyMatch(name -> !design().chip(name).equals(next.chip(name)));
    }

    private static boolean tooLarge(LogicSheet sheet) {
        return sheet.parts().size() > LogicLimits.MAX_PARTS
                || sheet.wires().size() > LogicLimits.MAX_WIRES
                || sheet.parts().stream().anyMatch(part -> outside(part.origin()))
                || sheet.wires().stream()
                        .anyMatch(wire -> outside(wire.start()) || outside(wire.end()));
    }

    private static boolean outside(GridPoint point) {
        int max = LogicLimits.MAX_COORDINATE;
        return Math.abs(point.x()) > max || Math.abs(point.y()) > max;
    }
}
