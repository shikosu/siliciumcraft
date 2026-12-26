package eu.teovidal.siliciumcraft.sim.curves;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.function.Function;
import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.DcSweep;
import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.Probe;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.RestPointException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.SmallSignalAnalysis;
import eu.teovidal.siliciumcraft.sim.analog.SweepAxis;
import eu.teovidal.siliciumcraft.sim.analog.SweepVariable;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.AudioParts;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.SimModel;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Un tracé demandé par le joueur, du schéma au résultat. Le constructeur prépare le circuit sur le fil de l'écran ;
 * {@link #run} fait le calcul, sur un autre fil, et s'arrête dès que ce fil est interrompu.
 */
public final class CurveCalculation {

    /** Points d'une courbe : un pour 1 à 2 pixels. */
    private static final int SWEEP_POINTS = 301;

    private final SchematicDesign design;
    private final ExtractedCircuit extracted;
    private final int nodeCount;
    private final List<Component> components;
    private final Supplier<CurveResult> work;
    private volatile double progress;

    /**
     * @param design  schéma sans défaut
     * @param request tracé demandé sur ce schéma
     * @param state   donne aux composants du circuit extrait l'état que montre la simulation, voir
     *                {@link eu.teovidal.siliciumcraft.sim.schematic.PreviewSession#inPresentState}
     */
    public CurveCalculation(SchematicDesign design, CurveRequest request,
                            Function<ExtractedCircuit, List<Component>> state) {
        this.design = design;
        Optional<Part> metered = request instanceof CurveRequest.Sweep sweep
                && sweep.y() instanceof Reading.Through through ? Reading.partOf(through, design)
                .filter(part -> !holdsItsOwnMeter(part)) : Optional.empty();
        this.extracted = metered.map(part -> CircuitExtractor.forPreview(design, part, Reading.pinOf(part)))
                .orElseGet(() -> CircuitExtractor.forPreview(design));
        this.nodeCount = extracted.circuit().nodeCount();
        this.components = frozen(state.apply(extracted));
        this.work = switch (request) {
            case CurveRequest.Bode bode -> () -> bode(bode);
            case CurveRequest.Sweep sweep -> () -> sweep(sweep);
        };
    }

    /** @return l'avancement, de 0 à 1 ; 0 pendant la recherche du point de repos, dont on ne sait pas la durée */
    public double progress() {
        return progress;
    }

    /** @throws CancellationException si le fil est interrompu */
    public CurveResult run() {
        try {
            return work.get();
        } catch (RestPointException failure) {
            return new CurveResult.Refused(failure.kind() == RestPointException.Kind.OSCILLATES ? Reason.OSCILLATES
                    : Reason.UNSTABLE, failure.hertz().orElse(Double.NaN), Optional.empty());
        } catch (SingularMatrixException failure) {
            return refused(extracted.explain(failure));
        } catch (NonConvergenceException failure) {
            return refused(extracted.explain(failure));
        }
    }

    private static CurveResult refused(ErcIssue issue) {
        return new CurveResult.Refused(Reason.DEFECT, Double.NaN, Optional.of(issue));
    }

    private static void stopIfInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }

    // ---- Circuit ---------------------------------------------------------------------------

    /**
     * Fige les sources à leur valeur de repos : la moyenne d'un sinus, le début d'un créneau. L'alimentation, elle, est
     * établie : la haute tension d'une carte à tubes monte en 2 ms, et vaudrait encore 0 V à t = 0.
     */
    private List<Component> frozen(List<Component> present) {
        List<Component> frozen = new ArrayList<>(present);
        double supplyV = Technology.of(design).supply().nominalV();
        for (int i = 0; i < frozen.size(); i++) {
            if (frozen.get(i) instanceof VoltageSource source) {
                double volts = roleOf(extracted.origins().get(i)) == Role.SUPPLY ? supplyV
                        : source.waveform() instanceof Waveform.Sine sine ? sine.offsetV()
                        : source.waveform().voltsAt(0.0);
                frozen.set(i, new VoltageSource(source.plus(), source.minus(), volts));
            }
        }
        return frozen;
    }

    private static Role roleOf(Part part) {
        return ComponentCatalog.find(part.kind()).orElseThrow().role();
    }

    /** @return vrai si ce composant est une source de tension : le solveur connaît déjà son courant */
    private static boolean holdsItsOwnMeter(Part part) {
        return roleOf(part) != Role.CIRCUIT && !part.kind().equals("current_source");
    }

    /** @return l'indice du premier élément de ce type issu de ce composant */
    private int indexOf(Part part, Class<? extends Component> type) {
        for (int i = 0; i < components.size(); i++) {
            if (type.isInstance(components.get(i)) && extracted.origins().get(i).equals(part)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Pas de " + type.getSimpleName() + " dans " + part.ref());
    }

    private static Stimulus stimulus(List<Stimulus> all, String name) {
        return Choices.named(all, name).orElseThrow(() -> new IllegalArgumentException("Absent du schéma : " + name));
    }

    /**
     * Ce que lit un axe.
     *
     * @param sign −1 pour compter un courant débité, +1 sinon
     */
    private record Measured(Probe probe, double sign, String unit) {
    }

    /** @return la mesure ; vide si la sonde ne touche aucun composant */
    private Optional<Measured> measured(Reading reading) {
        return switch (reading) {
            case Reading.Variable ignored -> throw new IllegalArgumentException("La grandeur balayée ne se mesure pas");
            case Reading.AtProbe(GridPoint at) -> probed(at);
            case Reading.Through through -> {
                Part part = Reading.partOf(through, design).orElseThrow();
                Role role = roleOf(part);
                // L'ampèremètre ajouté par l'extracteur est le dernier composant.
                int source = holdsItsOwnMeter(part) ? indexOf(part, VoltageSource.class) : components.size() - 1;
                boolean delivers = role != Role.CIRCUIT && role != Role.AMMETER
                        || part.kind().equals("jack") && AudioParts.isInput(part); // il tient lieu du module voisin
                yield Optional.of(new Measured(new Probe.Current(source), delivers ? -1.0 : 1.0, "A"));
            }
        };
    }

    private Optional<Measured> probed(GridPoint at) {
        Optional<Part> ammeter = extracted.ammeterAt(at).flatMap(source -> design.parts().stream()
                .filter(part -> roleOf(part) == Role.AMMETER && part.x() == at.x() && part.y() == at.y()).findFirst());
        return ammeter.isPresent()
                ? Optional.of(new Measured(new Probe.Current(indexOf(ammeter.get(), VoltageSource.class)), 1.0, "A"))
                : extracted.nodeAt(at).map(node -> new Measured(new Probe.Voltage(node), 1.0, "V"));
    }

    // ---- Bode ------------------------------------------------------------------------------

    private CurveResult bode(CurveRequest.Bode request) {
        Stimulus input = stimulus(Stimulus.inputs(design), request.input());
        boolean loop = input.kind() == Stimulus.Kind.LOOP;
        boolean current = input.kind() == Stimulus.Kind.CURRENT;
        int source = indexOf(input.part(), current ? CurrentSource.class : VoltageSource.class);
        Probe output = null;
        String ratioUnit = "";
        if (!loop) {
            Optional<Measured> measured = probed(request.probe().orElseThrow());
            if (measured.isEmpty()) {
                return new CurveResult.Refused(Reason.LOOSE_PROBE);
            }
            output = measured.get().probe;
            boolean volts = measured.get().unit.equals("V");
            ratioUnit = current && volts ? "Ω" : !current && !volts ? "S" : "";
        }
        OperatingPoint rest = OperatingPoint.of(nodeCount, components, CurveCalculation::stopIfInterrupted);
        Probe reference = null;
        boolean reversed = false;
        if (loop) {
            // Le signal part du côté qui attaque, « + » d'habitude, et y revient par l'autre côté après un tour complet.
            VoltageSource cut = (VoltageSource) components.get(source);
            reversed = isReversed(rest, source, cut);
            output = new Probe.Voltage(reversed ? cut.minus() : cut.plus());
            reference = new Probe.Voltage(reversed ? cut.plus() : cut.minus());
        }
        double expected = request.grid().hertz().length;
        int[] solved = {0};
        SmallSignalAnalysis analysis = new SmallSignalAnalysis(rest, source, () -> {
            stopIfInterrupted();
            progress = Math.min(1.0, ++solved[0] / expected);
        });
        BodeCurve curve = analysis.sweep(request.grid(), output, reference);
        // Un filtre raide finit sous le plancher de calcul : le reste de sa courbe est bon.
        if (Arrays.stream(curve.gainDb()).noneMatch(db -> db > BodeCurve.FLOOR_DB)) {
            return new CurveResult.Refused(Reason.NO_SIGNAL);
        }
        return new CurveResult.Bode(curve, analysis.measure(curve, output, reference, loop), ratioUnit, loop, reversed,
                rest.severalStates());
    }

    /**
     * Dans quel sens tourne la boucle ? On l'ouvre à l'ampèremètre, ce que permet un circuit réduit à ses tangentes :
     * rien n'y sature. Attaqué d'un côté, le circuit amplifie vers l'autre ; attaqué de l'autre, il ne fait au mieux
     * que laisser passer.
     *
     * @return vrai si la boucle n'amplifie que de « + » vers « − ». Si elle n'amplifie nulle part, ou des deux côtés,
     *         rien n'est prouvé : le branchement du joueur est gardé
     */
    private boolean isReversed(OperatingPoint rest, int source, VoltageSource cut) {
        return highestGain(rest, source, cut.minus(), cut.plus()) < 1.0
                && highestGain(rest, source, cut.plus(), cut.minus()) > 1.0;
    }

    /** @return le plus grand gain de {@code from} vers {@code to}, l'ampèremètre enlevé, une fréquence par décade */
    private static double highestGain(OperatingPoint rest, int source, Node from, Node to) {
        List<Component> opened = new ArrayList<>(rest.components());
        opened.set(source, new VoltageSource(from, Node.GROUND, 0.0));
        SmallSignalAnalysis analysis = new SmallSignalAnalysis(new OperatingPoint(rest.nodeCount(), opened,
                rest.solution(), rest.modes(), false), source, CurveCalculation::stopIfInterrupted);
        double highest = 0.0;
        for (double hertz : new FrequencyGrid(FrequencyGrid.MIN_HZ, FrequencyGrid.MAX_HZ, 1).hertz()) {
            try {
                highest = Math.max(highest, analysis.transfer(hertz, new Probe.Voltage(to), null).magnitude());
            } catch (SingularMatrixException floating) {
                return 0.0; // plus rien ne tient l'autre côté : aucun signal n'y arrive
            }
        }
        return highest;
    }

    // ---- Balayage --------------------------------------------------------------------------

    private CurveResult sweep(CurveRequest.Sweep request) {
        Optional<Measured> y = measured(request.y());
        boolean plain = request.x() instanceof Reading.Variable;
        Optional<Measured> x = plain ? Optional.empty() : measured(request.x());
        if (y.isEmpty() || !plain && x.isEmpty()) {
            return new CurveResult.Refused(Reason.LOOSE_PROBE);
        }
        List<Stimulus> all = Stimulus.variables(design);
        Stimulus swept = stimulus(all, request.variable());
        SweepVariable family = null;
        List<Double> familyValues = List.of();
        if (request.family().isPresent()) {
            CurveRequest.Family wanted = request.family().get();
            Stimulus stimulus = stimulus(all, wanted.variable());
            family = variable(stimulus);
            familyValues = Arrays.stream(new SweepAxis(wanted.range().from(), wanted.range().to(), wanted.count(),
                    stimulus.logarithmic()).values()).boxed().toList();
        }
        List<Probe> probes = new ArrayList<>(List.of(y.get().probe));
        x.ifPresent(measured -> probes.add(measured.probe));
        DcSweep.Result result = DcSweep.run(nodeCount, components, new DcSweep.Request(variable(swept),
                new SweepAxis(request.range().from(), request.range().to(), SWEEP_POINTS, swept.logarithmic()),
                request.roundTrip(), family, familyValues, probes), CurveCalculation::stopIfInterrupted,
                share -> progress = share);

        List<CurveResult.Trace> traces = new ArrayList<>();
        for (int i = 0; i < result.curves().size(); i++) {
            DcSweep.Curve curve = result.curves().get(i);
            for (double[][] way : List.of(curve.forward(), curve.back())) {
                if (way.length > 0) {
                    traces.add(new CurveResult.Trace(i, curve.familyValue(), way == curve.back(), curve.x(),
                            plain ? curve.x() : signed(way[1], x.get().sign), signed(way[0], y.get().sign)));
                }
            }
        }
        return new CurveResult.Sweep(traces, plain ? swept.kind().unit() : x.get().unit, y.get().unit,
                result.missing(), result.truncated());
    }

    private static double[] signed(double[] values, double sign) {
        return Arrays.stream(values).map(value -> sign * value).toArray();
    }

    private SweepVariable variable(Stimulus stimulus) {
        Part part = stimulus.part();
        return switch (stimulus.kind()) {
            case VOLTAGE -> SweepVariable.source(indexOf(part, VoltageSource.class));
            case CURRENT -> SweepVariable.source(indexOf(part, CurrentSource.class));
            case RESISTANCE -> SweepVariable.resistance(indexOf(part, Resistor.class));
            case POSITION -> position(part, indexOf(part, Resistor.class));
            case LOOP -> throw new IllegalArgumentException("Une boucle ne se balaie pas");
        };
    }

    /** Un curseur change les deux résistances : le modèle du catalogue les recalcule, sur les mêmes nœuds. */
    private static SweepVariable position(Part part, int index) {
        SimModel model = ComponentCatalog.find(part.kind()).orElseThrow().model();
        return (all, position) -> {
            Resistor first = (Resistor) all.get(index);
            Resistor second = (Resistor) all.get(index + 1);
            List<Node> pins = List.of(first.a(), second.b(), first.b());
            List<Component> turned = model.build(part.withValue(ComponentCatalog.POSITION, position), pins);
            all.set(index, turned.get(0));
            all.set(index + 1, turned.get(1));
        };
    }
}
