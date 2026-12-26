package eu.teovidal.siliciumcraft.sim.curves;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Réglages d'un balayage : ce qui varie, la famille de courbes, les deux axes. Les plages sont retenues composant par
 * composant. Un choix qui n'existe plus dans le schéma est remplacé par celui qu'on propose d'office, sans être oublié.
 */
public final class SweepSettings {

    /** Nombres de courbes proposés pour une famille. */
    private static final List<Integer> COUNTS = List.of(2, 3, 5, 8);
    private static final int DEFAULT_COUNT = 5;

    private final SheetMemory sheet = new SheetMemory();
    private String variable;
    private String family;
    private final Map<String, Range> ranges = new HashMap<>();
    private final Map<String, Range> familyRanges = new HashMap<>();
    private int count = DEFAULT_COUNT;
    private Reading y;
    private Reading x = new Reading.Variable();
    /** Allumé d'office : une hystérésis se voit sans qu'on ait à la chercher. */
    private boolean roundTrip = true;

    // ---- Grandeur balayée ----------------------------------------------------------------

    /** @return la grandeur balayée ; vide si le schéma n'en a aucune */
    public Optional<Stimulus> variable(SchematicDesign design) {
        List<Stimulus> all = sheet.variables(design);
        return Choices.named(all, variable).or(() -> all.stream().findFirst());
    }

    /** @param selection composant sélectionné sur la feuille */
    public void nextVariable(SchematicDesign design, Optional<Part> selection) {
        List<Stimulus> all = sheet.variables(design);
        if (!all.isEmpty()) {
            variable = Choices.next(all, variable(design).orElseThrow(),
                    Choices.selected(all, selection, design)).name();
        }
    }

    /** @return la plage de la grandeur balayée */
    public Optional<Range> range(SchematicDesign design) {
        return variable(design).map(each -> ranges.getOrDefault(each.name(),
                each.defaultRange(Technology.of(design).supply())));
    }

    /** @return faux, sans rien changer, si la grandeur ne peut pas parcourir cette plage */
    public boolean setRange(SchematicDesign design, Range range) {
        return store(ranges, variable(design), range);
    }

    // ---- Famille de courbes ----------------------------------------------------------------

    private List<Stimulus> families(SchematicDesign design) {
        Optional<Stimulus> swept = variable(design);
        // Le courant de base ou de grille d'abord : c'est l'usage le plus courant d'une famille.
        return sheet.variables(design).stream().filter(each -> !swept.equals(Optional.of(each)))
                .sorted(Comparator.comparing(each -> each.kind() != Stimulus.Kind.CURRENT)).toList();
    }

    /** @return la grandeur qui change d'une courbe à l'autre ; vide pour une seule courbe */
    public Optional<Stimulus> family(SchematicDesign design) {
        return Choices.named(families(design), family);
    }

    /** Une famille après l'autre, puis aucune. */
    public void nextFamily(SchematicDesign design, Optional<Part> selection) {
        List<Stimulus> all = families(design);
        List<Optional<Stimulus>> choices = new ArrayList<>();
        choices.add(Optional.empty());
        all.forEach(each -> choices.add(Optional.of(each)));
        family = Choices.next(choices, family(design), Choices.selected(all, selection, design).map(Optional::of))
                .map(Stimulus::name).orElse(null);
    }

    /** @return la plage de la famille, de la première à la dernière courbe */
    public Optional<Range> familyRange(SchematicDesign design) {
        return family(design).map(each -> familyRanges.getOrDefault(each.name(),
                each.defaultFamily(Technology.of(design).supply(), count)));
    }

    /** @return faux, sans rien changer, si la grandeur ne peut pas prendre ces valeurs */
    public boolean setFamilyRange(SchematicDesign design, Range range) {
        return store(familyRanges, family(design), range);
    }

    public int count() {
        return count;
    }

    public void nextCount() {
        count = Choices.next(COUNTS, count, Optional.empty());
    }

    private static boolean store(Map<String, Range> into, Optional<Stimulus> stimulus, Range range) {
        if (stimulus.isEmpty() || !stimulus.get().accepts(range)) {
            return false;
        }
        into.put(stimulus.get().name(), range);
        return true;
    }

    // ---- Axes ------------------------------------------------------------------------------

    /**
     * @return l'ordonnée ; d'office, une sonde ailleurs que sur la source balayée, sinon le courant de ce qui varie ;
     *         vide s'il n'y a rien à mesurer, quand c'est justement un courant qui varie
     */
    public Optional<Reading> y(SchematicDesign design) {
        return Optional.ofNullable(y).filter(each -> exists(each, design)).or(() -> defaultY(design));
    }

    private Optional<Reading> defaultY(SchematicDesign design) {
        Optional<Stimulus> swept = variable(design);
        if (swept.isEmpty()) {
            return Optional.empty();
        }
        Optional<Reading> probe = sheet.probeAwayFrom(swept.get(), design).map(Reading.AtProbe::new);
        return probe.isPresent() || swept.get().kind() == Stimulus.Kind.CURRENT ? probe
                : Optional.of(new Reading.Through(swept.get().name()));
    }

    /** Les sondes, puis le courant de la source balayée. Pour tout autre courant, le joueur sélectionne le composant. */
    public void nextY(SchematicDesign design, Optional<Part> selection) {
        List<Reading> all = new ArrayList<>(design.probes().stream().map(Reading.AtProbe::new).toList());
        variable(design).filter(swept -> swept.kind() != Stimulus.Kind.CURRENT)
                .ifPresent(swept -> all.add(new Reading.Through(swept.name())));
        Optional<Reading> selected = selection.flatMap(part -> Reading.through(part, design));
        if (!all.isEmpty() || selected.isPresent()) {
            y = Choices.next(all.isEmpty() ? List.of(selected.get()) : all, y(design).orElse(null), selected);
        }
    }

    /** @return l'abscisse : la grandeur balayée ou une sonde */
    public Reading x(SchematicDesign design) {
        return exists(x, design) ? x : new Reading.Variable();
    }

    public void nextX(SchematicDesign design) {
        List<Reading> all = new ArrayList<>();
        all.add(new Reading.Variable());
        design.probes().forEach(probe -> all.add(new Reading.AtProbe(probe)));
        x = Choices.next(all, x(design), Optional.empty());
    }

    private static boolean exists(Reading reading, SchematicDesign design) {
        return switch (reading) {
            case Reading.Variable ignored -> true;
            case Reading.AtProbe(GridPoint at) -> design.probes().contains(at);
            case Reading.Through through -> Reading.partOf(through, design).isPresent();
        };
    }

    public boolean roundTrip() {
        return roundTrip;
    }

    public void toggleRoundTrip() {
        roundTrip = !roundTrip;
    }

    // ---- Demande ---------------------------------------------------------------------------

    /** @return ce qui manque au schéma ; vide si {@link #request} peut être calculé */
    public Optional<CurveRequest.Missing> missing(SchematicDesign design) {
        return variable(design).isEmpty() ? Optional.of(CurveRequest.Missing.VARIABLE)
                : y(design).isEmpty() ? Optional.of(CurveRequest.Missing.PROBE) : Optional.empty();
    }

    /** @throws java.util.NoSuchElementException s'il manque quelque chose */
    public CurveRequest.Sweep request(SchematicDesign design) {
        return new CurveRequest.Sweep(variable(design).orElseThrow().name(), range(design).orElseThrow(),
                family(design).map(each -> new CurveRequest.Family(each.name(), familyRange(design).orElseThrow(),
                        count)), x(design), y(design).orElseThrow(), roundTrip);
    }
}
