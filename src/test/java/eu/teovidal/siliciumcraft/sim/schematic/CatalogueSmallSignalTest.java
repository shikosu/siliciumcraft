package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Complex;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.DcSweep;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.Probe;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.RestPointException;
import eu.teovidal.siliciumcraft.sim.analog.SmallSignalAnalysis;
import eu.teovidal.siliciumcraft.sim.analog.SweepAxis;
import eu.teovidal.siliciumcraft.sim.analog.SweepVariable;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Chaque composant de la palette passe dans l'analyse en petits signaux, comparée à deux calculs indépendants : la
 * pente du régime continu, et une petite sinusoïde simulée pas à pas. Un composant ajouté au catalogue est donc vérifié
 * d'office.
 *
 * <p>Montage : chaque broche est reliée à sa propre source par une résistance ; on excite chaque source tour à tour, et
 * on lit toutes les broches.
 */
class CatalogueSmallSignalTest {

    /** Tension de la source de chaque broche, dans l'ordre du catalogue ; par défaut 1 V sur la première, 0 V ailleurs. */
    private static final Map<String, double[]> BIAS_V = Map.ofEntries(
            Map.entry("relay", new double[] {1, 0, 5, 0, 0}),
            Map.entry("diode", new double[] {5, 0}), Map.entry("led", new double[] {5, 0}),
            Map.entry("zener", new double[] {0, 12}),
            Map.entry("nmos", new double[] {4, 12, 0}), Map.entry("pmos", new double[] {8, 0, 12}),
            Map.entry("jfet_n", new double[] {0, 12, 0}), Map.entry("jfet_p", new double[] {12, 0, 12}),
            Map.entry("npn", new double[] {3, 12, 0}), Map.entry("pnp", new double[] {9, 0, 12}),
            Map.entry("vacuum_diode", new double[] {50, 0}), Map.entry("triode", new double[] {250, 0, 0}),
            Map.entry("regulator", new double[] {20, 0, 0}),
            Map.entry("op_amp", new double[] {1, 0, 0, 12, -12}),
            Map.entry("op_amp_audio", new double[] {1, 0, 0, 12, -12}),
            Map.entry("ota", new double[] {0.01, 0, -10, 0, 12, -12}));

    private static final double PIN_OHM = 1.0e3;
    private static final double REGULATOR_PIN_OHM = 100.0;

    /** Petite variation du régime continu, en volts. */
    private static final double DELTA_V = 2.0e-4;
    /** Assez bas pour que tout condensateur soit ouvert et toute bobine en court-circuit, en hertz. */
    private static final double STILL_HZ = 1.0e-9;
    /** Un gain est comparé à 0,01 % de la pleine échelle (1) près. */
    private static final double SLOPE_TOLERANCE = 1.0e-4;

    private static final double SINE_HZ = 1.0e3;
    private static final double SINE_V = 2.0e-3;
    private static final int PERIODS = 20;
    private static final int STEPS_PER_PERIOD = 200;
    private static final double SINE_TOLERANCE = 5.0e-3;

    private record Bench(Circuit circuit, List<Node> pins, List<Integer> sources) {
    }

    static Stream<String> kinds() {
        return ComponentCatalog.all().stream()
                .filter(kind -> switch (kind.role()) {
                    case CIRCUIT, GENERATOR, AMMETER -> true;
                    case GROUND, SUPPLY, SUPPLY_NEGATIVE, INPUT, OUTPUT -> false;
                })
                .map(ComponentKind::id);
    }

    private static Bench bench(String id) {
        ComponentKind kind = ComponentCatalog.find(id).orElseThrow();
        Circuit circuit = new Circuit();
        List<Node> pins = new ArrayList<>();
        kind.pins().forEach(pin -> pins.add(circuit.addNode()));
        List<Integer> sources = new ArrayList<>();
        double[] biasV = BIAS_V.getOrDefault(id, new double[] {1.0});
        double ohms = id.equals("regulator") ? REGULATOR_PIN_OHM : PIN_OHM;
        for (int i = 0; i < pins.size(); i++) {
            Node supply = circuit.addNode();
            sources.add(circuit.components().size());
            circuit.add(new VoltageSource(supply, Node.GROUND, i < biasV.length ? biasV[i] : 0.0));
            circuit.add(new Resistor(supply, pins.get(i), ohms));
        }
        if (id.startsWith("op_amp")) {
            circuit.add(new Resistor(pins.get(2), pins.get(1), PIN_OHM)); // contre-réaction : il reste dans son domaine
        }
        List<Node> nodes = new ArrayList<>(pins);
        for (int i = 0; i < kind.model().internalNodes(); i++) {
            nodes.add(circuit.addNode());
        }
        for (Component component : kind.model().build(kind.create("X1"), nodes)) {
            boolean tube = component instanceof Triode || component instanceof VacuumDiode;
            circuit.add(tube ? ((EvolvingComponent) component).withMemory(List.of(1.0)) : component); // tube chaud
        }
        return new Bench(circuit, pins, sources);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("kinds")
    void matchesTheSlopeOfTheDcSolver(String id) {
        Bench bench = bench(id);
        OperatingPoint rest = OperatingPoint.of(bench.circuit);
        List<Probe> probes = bench.pins.stream().map(pin -> (Probe) new Probe.Voltage(pin)).toList();
        for (int source : bench.sources) {
            double biasV = ((VoltageSource) bench.circuit.components().get(source)).waveform().voltsAt(0.0);
            DcSweep.Result sweep = DcSweep.run(bench.circuit, new DcSweep.Request(SweepVariable.source(source),
                    new SweepAxis(biasV - DELTA_V, biasV + DELTA_V, 3), probes.toArray(Probe[]::new)));
            assertEquals(0, sweep.missing());
            double[][] values = sweep.curves().getFirst().forward();
            SmallSignalAnalysis analysis = new SmallSignalAnalysis(rest, source);
            for (int i = 0; i < probes.size(); i++) {
                double slope = (values[i][2] - values[i][0]) / (2.0 * DELTA_V);
                Complex gain = analysis.transfer(STILL_HZ, probes.get(i), null);
                assertEquals(slope, gain.re(), SLOPE_TOLERANCE, "source " + source + ", broche " + i);
                assertEquals(0.0, gain.im(), SLOPE_TOLERANCE, "source " + source + ", broche " + i);
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("kinds")
    void matchesASmallSineInTheTransientSolver(String id) {
        if (id.equals("sine_source") || id.equals("pulse_source")) {
            return; // leur propre signal couvrirait l'essai
        }
        Bench bench = bench(id);
        OperatingPoint rest = OperatingPoint.of(bench.circuit);
        for (int source : bench.sources) {
            assertMatchesTransient(rest, source, bench.pins, SINE_HZ, SINE_TOLERANCE);
        }
    }

    @Test
    @DisplayName("Filtre à OTA d'exemple, 28 nœuds : gain de chaque nœud à 0,001 près du transitoire, autour de sa coupure")
    void wholeFilterMatchesTheTransientSolver() {
        Circuit circuit = CircuitExtractor.forPreview(ModuleExample.VCF.design()).circuit();
        OperatingPoint rest = OperatingPoint.of(circuit);
        List<Node> nodes = IntStream.range(1, circuit.nodeCount()).mapToObj(Node::new).toList();
        int input = IntStream.range(0, rest.components().size())
                .filter(i -> rest.components().get(i) instanceof VoltageSource source
                        && source.waveform() instanceof Waveform.Sine)
                .findFirst().orElseThrow();
        for (double hertz : new double[] {200.0, 1.0e3, 3.0e3}) {
            assertMatchesTransient(rest, input, nodes, hertz, 1.0e-3);
        }
    }

    @Test
    @DisplayName("Oscillateurs d'exemple : aucun point de repos, donc aucune courbe")
    void oscillatorsAreRefused() {
        for (ModuleExample example : List.of(ModuleExample.RELAXATION, ModuleExample.VCO)) {
            Circuit circuit = CircuitExtractor.forPreview(example.design()).circuit();
            RestPointException refused = assertThrows(RestPointException.class, () -> OperatingPoint.of(circuit));
            assertEquals(RestPointException.Kind.OSCILLATES, refused.kind());
        }
    }

    /** Simule une petite sinusoïde sur une source, les autres figées, et compare chaque nœud à l'analyse. */
    private static void assertMatchesTransient(OperatingPoint rest, int source, List<Node> nodes, double hertz,
                                               double tolerance) {
        List<Component> components = new ArrayList<>(rest.components());
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i) instanceof VoltageSource(Node plus, Node minus, Waveform waveform)) {
                double volts = waveform.voltsAt(0.0);
                components.set(i, new VoltageSource(plus, minus, i == source
                        ? new Waveform.Sine(volts, SINE_V, hertz) : new Waveform.Constant(volts)));
            }
        }
        double stepS = 1.0 / (hertz * STEPS_PER_PERIOD);
        AdaptiveSolver solver = new AdaptiveSolver(rest.nodeCount(), components, stepS, 0.01);
        solver.setHeaterVoltage(6.3);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        List<Complex> simulated = new ArrayList<>(Collections.nCopies(nodes.size(), Complex.ZERO));
        for (int k = 1; k <= PERIODS * STEPS_PER_PERIOD; k++) {
            double endS = k * stepS;
            while (endS - solver.timeS() > stepS * 1.0e-9) {
                solver.step(endS - solver.timeS(), result);
            }
            if (k > (PERIODS - 1) * STEPS_PER_PERIOD) { // corrélation sur la dernière période
                double angle = 2.0 * Math.PI * hertz * endS;
                Complex weight = new Complex(Math.sin(angle), Math.cos(angle)).times(2.0 / (STEPS_PER_PERIOD * SINE_V));
                for (int i = 0; i < nodes.size(); i++) {
                    simulated.set(i, simulated.get(i).plus(weight.times(result.solution().voltage(nodes.get(i)))));
                }
            }
        }
        SmallSignalAnalysis analysis = new SmallSignalAnalysis(rest, source);
        for (int i = 0; i < nodes.size(); i++) {
            Complex expected = analysis.transfer(hertz, new Probe.Voltage(nodes.get(i)), null);
            assertTrue(expected.minus(simulated.get(i)).magnitude() < tolerance, "source " + source + ", " + nodes.get(i)
                    + " à " + hertz + " Hz : " + expected + " attendu, " + simulated.get(i) + " simulé");
        }
    }
}
