package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Composants audio : condensateur polarisé, haut-parleur, jack, OTA, JFET ; rails ±12 V et ERC. */
class AudioPartsTest {

    /** Petit montage de composants du catalogue, avec leurs limites. */
    private static final class Bench {
        final Circuit circuit = new Circuit();
        final List<Ratings> ratings = new ArrayList<>();
        AdaptiveSolver solver;
        StressMonitor stress;
        final AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();

        Node node() {
            return circuit.addNode();
        }

        <T extends Component> T add(T component) {
            circuit.add(component);
            ratings.add(Ratings.NONE);
            return component;
        }

        /** @return l'indice du premier élément ajouté */
        int part(String kindId, Map<String, Double> values, Node... pins) {
            ComponentKind kind = ComponentCatalog.find(kindId).orElseThrow();
            Part part = new Part(kindId, 0, 0, Orientation.R0, "X1", values);
            List<Node> nodes = new ArrayList<>(List.of(pins));
            for (int i = 0; i < kind.model().internalNodes(); i++) {
                nodes.add(node());
            }
            int first = circuit.components().size();
            List<Component> built = kind.model().build(part, nodes);
            for (int i = 0; i < built.size(); i++) {
                circuit.add(built.get(i));
                ratings.add(kind.model().limitsOf(i, part, kind.ratings()));
            }
            return first;
        }

        /** Simule jusqu'à la destruction d'un composant, ou pendant la durée demandée. */
        Solution run(double durationS, double maxStepS) {
            if (solver == null) {
                solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), maxStepS);
                stress = new StressMonitor(ratings, maxStepS);
            }
            double endS = solver.timeS() + durationS;
            while (endS - solver.timeS() > durationS * 1.0e-9 && stress.destroyed().isEmpty()) {
                double stepS = solver.step(endS - solver.timeS(), result);
                stress.record(solver.components(), result.solution(), stepS);
            }
            return result.solution();
        }
    }

    // ---- Condensateur polarisé ------------------------------------------------------

    private static Capacitor built(double farads, double ratedV) {
        Bench bench = new Bench();
        int first = bench.part("capacitor_polarized", Map.of("farads", farads, "rated_volts", ratedV),
                bench.node(), Node.GROUND);
        return (Capacitor) bench.circuit.components().get(first);
    }

    @Test
    @DisplayName("Condensateur polarisé : ESR = tan δ / (2π·120 Hz·C), 21,2 Ω pour 10 µF 25 V")
    void seriesResistance() {
        assertEquals(21.22, built(1.0e-5, 25.0).seriesOhm(), 0.01);
        double[][] cases = {{1.0e-5, 6.3, 0.28}, {1.0e-5, 20.0, 0.16}, {1.0e-5, 450.0, 0.25},
                {4.7e-3, 25.0, 0.16 + 0.02 * 3.7}, {1.0e-3, 16.0, 0.20}};
        for (double[] c : cases) {
            double expected = c[2] / (2.0 * Math.PI * 120.0 * c[0]);
            assertEquals(expected, built(c[0], c[1]).seriesOhm(), 1.0e-9 * expected, c[0] + " F, " + c[1] + " V");
        }
    }

    @Test
    @DisplayName("Condensateur polarisé : charge RC à 0,5 %, fuite de 0,01·C·V comprise")
    void charges() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 10.0));
        bench.add(new Resistor(supply, out, 1.0e4));
        bench.part("capacitor_polarized", Map.of("farads", 1.0e-4), out, Node.GROUND);
        // Fuite de 1 µS, soit 1 MΩ en parallèle : générateur de Thévenin équivalent.
        double finalV = 10.0 * 1.0e6 / 1.01e6;
        double tauS = 1.0e4 * 1.0e6 / 1.01e6 * 1.0e-4;
        for (double t : new double[] {1.0, 2.0, 3.0}) {
            double expected = finalV * (1.0 - Math.exp(-t));
            double actual = bench.run(t * tauS - (bench.solver == null ? 0.0 : bench.solver.timeS()), tauS / 100.0)
                    .voltage(out);
            assertEquals(expected, actual, 5.0e-3 * expected, t + " τ");
        }
    }

    @Test
    @DisplayName("Condensateur polarisé : fuite 0,01·C·V, 10 µA pour 100 µF sous 10 V")
    void leaks() {
        Bench bench = new Bench();
        Node supply = bench.node();
        VoltageSource source = bench.add(new VoltageSource(supply, Node.GROUND, 10.0));
        bench.part("capacitor_polarized", Map.of("farads", 1.0e-4), supply, Node.GROUND);
        // S'y ajoutent le courant de saturation de la jonction inverse (0,1 µA) et G_min (1 nS).
        assertEquals(1.0e-5 + 1.0e-7 + 1.0e-8, -bench.run(10.0, 0.05).current(source), 2.0e-9);
    }

    @Test
    @DisplayName("Condensateur polarisé : claque dès la tension nominale dépassée, tient juste en dessous")
    void overVoltage() {
        for (double volts : new double[] {15.9, 16.1}) {
            Bench bench = new Bench();
            Node supply = bench.node();
            bench.add(new VoltageSource(supply, Node.GROUND, volts));
            int first = bench.part("capacitor_polarized", Map.of("rated_volts", 16.0), supply, Node.GROUND);
            bench.run(0.1, 1.0e-3);
            assertEquals(volts > 16.0 ? OptionalInt.of(first) : OptionalInt.empty(), bench.stress.destroyed());
            if (volts > 16.0) {
                assertTrue(bench.solver.timeS() < 0.01, "claquage tardif : " + bench.solver.timeS());
            }
        }
    }

    @Test
    @DisplayName("Condensateur polarisé à l'envers sur un rail ±12 V : éclate en quelques secondes")
    void reversedOnRail() {
        for (double setpointV : new double[] {12.0, -12.0}) {
            Bench bench = new Bench();
            Node rail = bench.node();
            bench.add(BoardSupply.AUDIO_12V.railSource(rail, setpointV < 0.0, 12.0, 12.0, 0.0));
            Node positive = setpointV > 0.0 ? Node.GROUND : rail;
            Node negative = setpointV > 0.0 ? rail : Node.GROUND;
            int first = bench.part("capacitor_polarized", Map.of(), positive, negative);
            bench.run(30.0, 0.05);
            assertEquals(OptionalInt.of(first + 2), bench.stress.destroyed(), "la jonction inverse");
            double atS = bench.solver.timeS();
            assertTrue(atS > 2.0 && atS < 8.0, "éclaté à " + atS + " s");
        }
    }

    @Test
    @DisplayName("Condensateur polarisé à l'envers derrière 100 Ω sous 5 V : tient, bloqué vers 1,4 V")
    void reversedBehindResistor() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 5.0));
        bench.add(new Resistor(supply, out, 100.0));
        bench.part("capacitor_polarized", Map.of(), Node.GROUND, out);
        double volts = bench.run(60.0, 0.05).voltage(out);
        assertTrue(volts > 1.3 && volts < 1.5, "V = " + volts);
        assertTrue(bench.stress.destroyed().isEmpty());
        assertFalse(bench.stress.isOverheating());
    }

    // ---- Haut-parleur ---------------------------------------------------------------

    @Test
    @DisplayName("Haut-parleur : 8 Ω ; tient 1,9 W continus, grille au-delà de 2 W")
    void speaker() {
        for (double powerW : new double[] {0.9, 1.9, 2.1}) {
            Bench bench = new Bench();
            Node supply = bench.node();
            VoltageSource source = bench.add(new VoltageSource(supply, Node.GROUND, Math.sqrt(powerW * 8.0)));
            int first = bench.part("speaker", Map.of(), supply, Node.GROUND);
            Solution solution = bench.run(120.0, 0.05);
            assertEquals(8.0, solution.voltage(supply) / -solution.current(source), 1.0e-9);
            assertEquals(powerW > 2.0 ? OptionalInt.of(first) : OptionalInt.empty(), bench.stress.destroyed(),
                    powerW + " W");
        }
    }

    // ---- Jack -----------------------------------------------------------------------

    /**
     * Schéma décrit par ses équipotentielles : une étiquette sur chaque broche. « 0 » est la masse, « VCC » et
     * « VEE » les rails, « &gt;A » l'entrée A, tout autre nom une sortie.
     */
    private static final class Netlist {
        private final List<Part> parts = new ArrayList<>();
        private int column;

        Netlist add(String kind, String ref, Map<String, Double> values, String... nets) {
            Part part = new Part(kind, column, 0, Orientation.R0, ref, values);
            column += 12;
            parts.add(part);
            List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
            assertEquals(pins.size(), nets.length, ref);
            for (int i = 0; i < nets.length; i++) {
                parts.add(label(nets[i], part.positionOf(pins.get(i))));
            }
            return this;
        }

        SchematicDesign design(String technology) {
            return new SchematicDesign("test", technology, parts, List.of(), List.of());
        }
    }

    private static Part label(String net, GridPoint at) {
        String kind = switch (net) {
            case "0" -> "ground";
            case "VCC" -> "supply";
            case "VEE" -> "supply_negative";
            default -> net.startsWith(">") ? "input" : "output";
        };
        String ref = net.equals("0") ? "GND" : net.replace(">", "");
        return new Part(kind, at.x(), at.y(), Orientation.R0, ref, Map.of());
    }

    private static Node outputNode(ExtractedCircuit extracted, SchematicDesign design, String name) {
        Part port = design.parts().stream().filter(p -> p.kind().equals("output") && p.ref().equals(name))
                .findFirst().orElseThrow();
        return extracted.nodeAt(new GridPoint(port.x(), port.y())).orElseThrow();
    }

    /** @return la tension d'un nœud de l'aperçu à cet instant, en volts */
    private static double previewV(SchematicDesign design, String net, double timeS) {
        ExtractedCircuit extracted = CircuitExtractor.forPreview(design);
        return at(extracted.circuit(), outputNode(extracted, design, net), timeS);
    }

    private static double at(Circuit circuit, Node node, double timeS) {
        AdaptiveSolver solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), timeS / 100.0);
        AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
        while (timeS - solver.timeS() > timeS * 1.0e-9) {
            solver.step(timeS - solver.timeS(), result);
        }
        return result.solution().voltage(node);
    }

    @Test
    @DisplayName("Jack de sortie : 100 kΩ entre la pointe et le corps")
    void outputJack() {
        Bench bench = new Bench();
        Node tip = bench.node();
        VoltageSource source = bench.add(new VoltageSource(tip, Node.GROUND, 5.0));
        bench.part("jack", Map.of(), tip, Node.GROUND);
        assertEquals(1.0e5, 5.0 / -bench.run(0.01, 1.0e-3).current(source), 1.0);
    }

    @Test
    @DisplayName("Jack d'entrée : générateur derrière 1 kΩ dans l'aperçu, 0 V sur une carte")
    void inputJack() {
        SchematicDesign constant = new Netlist()
                .add("jack", "J1", Map.of("jack_input", 1.0, "offset", 2.0, "amplitude", 0.0), "T", "0")
                .add("resistor", "R1", Map.of("ohms", 1.0e3), "T", "0").design("AUDIO");
        assertEquals(1.0, previewV(constant, "T", 1.0e-3), 1.0e-6);

        SchematicDesign sine = new Netlist()
                .add("jack", "J1", Map.of("jack_input", 1.0, "offset", 1.0, "amplitude", 4.0, "frequency", 500.0),
                        "T", "0")
                .add("resistor", "R1", Map.of("ohms", 1.0e3), "T", "0").design("AUDIO");
        assertEquals((1.0 + 4.0) / 2.0, previewV(sine, "T", 0.5e-3), 2.5e-2); // quart de période

        for (SchematicDesign design : List.of(constant, sine)) {
            BoardCircuit board = CircuitExtractor.forBoard(design);
            assertEquals(List.of("T"), BoardPort.of(design).stream().map(BoardPort::name).toList());
            assertEquals(0.0, at(board.circuit(), board.outputs().get("T"), 0.5e-3), 1.0e-9);
        }
    }

    // ---- OTA et JFET ----------------------------------------------------------------

    /** OTA du catalogue sous ±12 V, sortie sur 10 kΩ, commande reliée à {@code biasFromV} par une résistance. */
    private static OptionalInt otaDestroyedAt(double inputV, double biasFromV, double biasOhm) {
        Bench bench = new Bench();
        Node positive = bench.node();
        Node negative = bench.node();
        Node input = bench.node();
        Node command = bench.node();
        Node bias = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(positive, Node.GROUND, 12.0));
        bench.add(new VoltageSource(negative, Node.GROUND, -12.0));
        bench.add(new VoltageSource(input, Node.GROUND, inputV));
        bench.add(new VoltageSource(command, Node.GROUND, biasFromV));
        bench.add(new Resistor(command, bias, biasOhm));
        bench.add(new Resistor(out, Node.GROUND, 1.0e4));
        int first = bench.part("ota", Map.of(), input, Node.GROUND, bias, out, positive, negative);
        bench.run(60.0, 0.05);
        OptionalInt destroyed = bench.stress.destroyed();
        return destroyed.isPresent() ? OptionalInt.of(destroyed.getAsInt() - first) : destroyed;
    }

    @Test
    @DisplayName("OTA : tient 1 mA de commande et 4,9 V entre ses entrées ; grille à 5 mA, à 5,1 V ou sur le rail")
    void ota() {
        assertEquals(OptionalInt.empty(), otaDestroyedAt(0.05, 12.0, 2.2e4));
        assertEquals(OptionalInt.empty(), otaDestroyedAt(4.9, 0.0, 2.2e4));
        assertEquals(OptionalInt.of(0), otaDestroyedAt(5.1, 0.0, 2.2e4));
        assertEquals(OptionalInt.of(0), otaDestroyedAt(0.05, 0.0, 2.1e3));
        assertEquals(OptionalInt.of(0), otaDestroyedAt(0.05, 12.0, 1.0e-3)); // commande câblée au rail
    }

    /** JFET du catalogue, source à la masse. Les tensions sont celles d'un canal N, inversées pour un canal P. */
    private static OptionalInt jfetDestroyedAt(String kindId, double gateFromV, double gateOhm, double drainV) {
        double sign = kindId.equals("jfet_p") ? -1.0 : 1.0;
        Bench bench = new Bench();
        Node command = bench.node();
        Node gate = bench.node();
        Node drain = bench.node();
        bench.add(new VoltageSource(command, Node.GROUND, sign * gateFromV));
        bench.add(new Resistor(command, gate, gateOhm));
        bench.add(new VoltageSource(drain, Node.GROUND, sign * drainV));
        int first = bench.part(kindId, Map.of(), gate, drain, Node.GROUND);
        bench.run(60.0, 0.05);
        OptionalInt destroyed = bench.stress.destroyed();
        return destroyed.isPresent() ? OptionalInt.of(destroyed.getAsInt() - first) : destroyed;
    }

    @Test
    @DisplayName("JFET : tient 12 V, grille en l'air ou tirée au rail par 10 kΩ ; grille par la grille ou en tension")
    void jfet() {
        for (String kind : List.of("jfet_n", "jfet_p")) {
            assertEquals(OptionalInt.empty(), jfetDestroyedAt(kind, 0.0, 1.0e3, 12.0), kind);
            assertEquals(OptionalInt.empty(), jfetDestroyedAt(kind, 12.0, 1.0e4, 0.0), kind);
            assertEquals(OptionalInt.of(0), jfetDestroyedAt(kind, 12.0, 100.0, 0.0), kind + " : courant de grille");
            assertEquals(OptionalInt.of(0), jfetDestroyedAt(kind, 0.0, 1.0e3, 45.0), kind + " : drain");
            assertEquals(OptionalInt.of(0), jfetDestroyedAt(kind, -45.0, 1.0e3, 0.0), kind + " : grille");
        }
    }

    // ---- Rails et ERC ---------------------------------------------------------------

    @Test
    @DisplayName("Aperçu : VCC à +12 V, VEE à −12 V")
    void previewRails() {
        SchematicDesign design = new Netlist()
                .add("resistor", "R1", Map.of(), "VCC", "P")
                .add("resistor", "R2", Map.of("ohms", 1.0e9), "P", "0")
                .add("resistor", "R3", Map.of(), "VEE", "N")
                .add("resistor", "R4", Map.of("ohms", 1.0e9), "N", "0").design("AUDIO");
        assertEquals(12.0, previewV(design, "P", 1.0e-3), 1.0e-3);
        assertEquals(-12.0, previewV(design, "N", 1.0e-3), 1.0e-3);
    }

    @Test
    @DisplayName("VEE hors technologie audio : NO_NEGATIVE_RAIL, enregistrable mais pas fabricable")
    void negativeRailNeedsAudio() {
        Netlist netlist = new Netlist().add("resistor", "R1", Map.of(), "VEE", "0");
        for (String technology : List.of("CMOS", "TTL", "RTL", "RELAY", "TUBE")) {
            SchematicDesign design = netlist.design(technology);
            assertTrue(DesignValidator.validate(design).isEmpty(), technology);
            assertTrue(ErcChecker.check(design).stream()
                    .anyMatch(i -> i.code() == ErcIssue.Code.NO_NEGATIVE_RAIL), technology);
            assertEquals(ErcIssue.Code.NO_NEGATIVE_RAIL, assertThrows(ErcException.class,
                    () -> CircuitExtractor.forBoard(design)).issue().code(), technology);
        }
        SchematicDesign audio = netlist.design("AUDIO");
        assertFalse(ErcChecker.check(audio).stream().anyMatch(i -> i.code() == ErcIssue.Code.NO_NEGATIVE_RAIL));
        assertEquals(1, CircuitExtractor.forBoard(audio).rails().size());
    }

    /** Deux étiquettes reliées par un fil, à côté d'un montage qui a sa masse. */
    private static SchematicDesign wired(String first, String second) {
        List<Part> parts = new ArrayList<>(new Netlist()
                .add("resistor", "R1", Map.of(), "Y", "0").design("AUDIO").parts());
        parts.add(label(first, new GridPoint(0, 20)));
        parts.add(label(second, new GridPoint(6, 20)));
        return new SchematicDesign("test", "AUDIO", parts, List.of(new WireSegment(0, 20, 6, 20)), List.of());
    }

    @Test
    @DisplayName("VCC ou VEE à la masse, VCC relié à VEE : SHORTED_PORTS, à l'éditeur et sur la carte")
    void shortedRails() {
        for (String[] pair : new String[][] {{"VCC", "0"}, {"VEE", "0"}, {"VCC", "VEE"}, {"0", "VCC"},
                {"VEE", "VCC"}}) {
            SchematicDesign design = wired(pair[0], pair[1]);
            String name = pair[0] + " - " + pair[1];
            assertTrue(ErcChecker.check(design).stream()
                    .anyMatch(i -> i.code() == ErcIssue.Code.SHORTED_PORTS), name);
            assertEquals(ErcIssue.Code.SHORTED_PORTS, assertThrows(ErcException.class,
                    () -> CircuitExtractor.forBoard(design), name).issue().code(), name);
        }
        SchematicDesign fine = new Netlist().add("resistor", "R1", Map.of(), "VCC", "VEE")
                .add("resistor", "R2", Map.of(), "VCC", "0").design("AUDIO");
        assertFalse(ErcChecker.check(fine).stream().anyMatch(i -> i.code() == ErcIssue.Code.SHORTED_PORTS));
    }
}
