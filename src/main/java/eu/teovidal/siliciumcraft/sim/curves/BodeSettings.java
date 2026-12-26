package eu.teovidal.siliciumcraft.sim.curves;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Réglages du diagramme de Bode. Un choix qui n'existe plus dans le schéma est remplacé par celui qu'on propose d'office,
 * sans être oublié : annuler l'effacement d'un composant le retrouve.
 */
public final class BodeSettings {

    /** Plage de départ, en hertz : l'audio, et une décade ou deux au-dessus. */
    private static final double DEFAULT_START_HZ = 10.0;
    private static final double DEFAULT_STOP_HZ = 1.0e6;
    /** Rapport minimal entre les deux bornes : quelques points, et un axe qui a deux bouts. */
    static final double MIN_RATIO = 1.1;
    /** Assez pour qu'un écran de 400 pixels n'ait pas de facettes sur trois décades. */
    private static final int POINTS_PER_DECADE = 100;

    private final SheetMemory sheet = new SheetMemory();
    private String input;
    private GridPoint probe;
    private double startHz = DEFAULT_START_HZ;
    private double stopHz = DEFAULT_STOP_HZ;

    /** @return la source d'entrée ; vide si le schéma n'en a aucune */
    public Optional<Stimulus> input(SchematicDesign design) {
        List<Stimulus> all = sheet.inputs(design);
        return Choices.named(all, input).or(() -> all.stream().findFirst());
    }

    /** @return la sonde de sortie ; vide s'il n'y en a aucune, ou si l'entrée est une boucle */
    public Optional<GridPoint> probe(SchematicDesign design) {
        Optional<Stimulus> source = input(design);
        if (source.isEmpty() || source.get().kind() == Stimulus.Kind.LOOP) {
            return Optional.empty();
        }
        return Optional.ofNullable(probe).filter(design.probes()::contains)
                .or(() -> sheet.probeAwayFrom(source.get(), design))
                .or(() -> design.probes().stream().findFirst());
    }

    /** @param selection composant sélectionné sur la feuille */
    public void nextInput(SchematicDesign design, Optional<Part> selection) {
        List<Stimulus> all = sheet.inputs(design);
        if (!all.isEmpty()) {
            input = Choices.next(all, input(design).orElseThrow(), Choices.selected(all, selection, design)).name();
        }
    }

    public void nextProbe(SchematicDesign design) {
        probe(design).ifPresent(current -> probe = Choices.next(design.probes(), current, Optional.empty()));
    }

    public double startHz() {
        return startHz;
    }

    public double stopHz() {
        return stopHz;
    }

    /** @return faux, sans rien changer, si la plage n'est pas calculable */
    public boolean setRange(double newStartHz, double newStopHz) {
        if (!(newStartHz >= FrequencyGrid.MIN_HZ && newStopHz <= FrequencyGrid.MAX_HZ
                && newStopHz >= newStartHz * MIN_RATIO)) {
            return false;
        }
        startHz = newStartHz;
        stopHz = newStopHz;
        return true;
    }

    /** @return ce qui manque au schéma ; vide si {@link #request} peut être calculé */
    public Optional<CurveRequest.Missing> missing(SchematicDesign design) {
        Optional<Stimulus> source = input(design);
        if (source.isEmpty()) {
            return Optional.of(CurveRequest.Missing.INPUT);
        }
        return source.get().kind() == Stimulus.Kind.LOOP || probe(design).isPresent() ? Optional.empty()
                : Optional.of(CurveRequest.Missing.PROBE);
    }

    /** @throws java.util.NoSuchElementException s'il manque quelque chose */
    public CurveRequest.Bode request(SchematicDesign design) {
        return new CurveRequest.Bode(input(design).orElseThrow().name(), probe(design),
                new FrequencyGrid(startHz, stopHz, POINTS_PER_DECADE));
    }
}
