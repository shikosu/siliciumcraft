package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.Stress;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Nouveaux composants du catalogue : montages simples, limites et refus du banc. Les tubes partent
 * froids ; {@link Bench} les fait chauffer comme le solveur des cartes doit le faire.
 */
class NewPartsTest {

    /** Petit montage fait de composants du catalogue, avec leurs limites. */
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

        /** Ajoute un composant du catalogue, avec les valeurs données (clé, valeur). */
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

        /** Simule ; le solveur chauffe lui-même les filaments. @return la dernière solution */
        Solution run(double durationS, double maxStepS) {
            if (solver == null) {
                solver = new AdaptiveSolver(circuit.nodeCount(), circuit.components(), maxStepS);
                stress = new StressMonitor(ratings, maxStepS);
            }
            double endS = solver.timeS() + durationS;
            while (endS - solver.timeS() > durationS * 1.0e-9) {
                double stepS = solver.step(endS - solver.timeS(), result);
                stress.record(solver.components(), result.solution(), stepS);
            }
            return result.solution();
        }
    }

    @Test
    @DisplayName("Ampli à une triode : muet à froid, polarisé à 0,8 mA une fois chaud")
    void triodeFromCold() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node anode = bench.node();
        Node cathode = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 250.0));
        bench.part("resistor", Map.of("ohms", 1.0e5), supply, anode);
        bench.part("triode", Map.of(), anode, Node.GROUND, cathode);
        bench.part("resistor", Map.of("ohms", 1.5e3), cathode, Node.GROUND);
        bench.part("capacitor_hv", Map.of("farads", 1.0e-5), cathode, Node.GROUND);

        assertEquals(250.0, bench.run(0.5, 0.05).voltage(anode), 0.1);
        assertEquals(170.1, bench.run(100.0, 0.05).voltage(anode), 0.5);
        assertTrue(bench.stress.destroyed().isEmpty());
        assertTrue(!bench.stress.isOverheating());
    }

    @Test
    @DisplayName("Redresseur à diode à vide, à froid puis chaud : la haute tension monte, rien ne grille")
    void rectifierFromCold() {
        Bench bench = new Bench();
        Node primary = bench.node();
        Node secondary = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(primary, Node.GROUND,
                new Waveform.Sine(0.0, 12.0 * Math.sqrt(2.0), 50.0)));
        bench.part("transformer", Map.of(), primary, Node.GROUND, secondary, Node.GROUND);
        bench.part("vacuum_diode", Map.of(), secondary, out);
        bench.part("capacitor_hv", Map.of(), out, Node.GROUND);
        // Charge idéale : sous 300 V, une 1/4 W de 100 kΩ grillerait (0,9 W).
        bench.add(new Resistor(out, Node.GROUND, 1.0e5));

        double coldV = bench.run(0.1, 0.001).voltage(out);
        assertTrue(coldV < 1.0, "à froid, V = " + coldV);
        double hotV = bench.run(20.0, 0.001).voltage(out);
        assertTrue(hotV > 295.0 && hotV < 312.0, "V = " + hotV);
        assertTrue(bench.stress.destroyed().isEmpty());
    }

    @Test
    @DisplayName("Régulateur zener : 5,1 V sur 1 kΩ depuis 12 V, sans échauffement excessif")
    void zenerRegulator() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 12.0));
        bench.part("resistor", Map.of("ohms", 470.0), supply, out);
        bench.part("zener", Map.of(), Node.GROUND, out);
        bench.part("resistor", Map.of("ohms", 1.0e3), out, Node.GROUND);
        assertEquals(5.1, bench.run(60.0, 0.05).voltage(out), 0.15);
        assertTrue(bench.stress.destroyed().isEmpty());
    }

    @Test
    @DisplayName("Régulateur du catalogue : 5 V sous 12 V, claqué au-dessus de 35 V")
    void regulator() {
        for (double inputV : new double[] {12.0, 40.0}) {
            Bench bench = new Bench();
            Node supply = bench.node();
            Node out = bench.node();
            bench.add(new VoltageSource(supply, Node.GROUND, inputV));
            int first = bench.part("regulator", Map.of(), supply, Node.GROUND, out);
            bench.part("resistor", Map.of("ohms", 1.0e3), out, Node.GROUND);
            assertEquals(5.0, bench.run(1.0, 0.01).voltage(out), 0.05);
            assertEquals(inputV > 35.0 ? OptionalInt.of(first) : OptionalInt.empty(), bench.stress.destroyed());
        }
    }

    @Test
    @DisplayName("AOP du catalogue : gain de 3 sous 12 V, grillé si l'alimentation est inversée")
    void opAmp() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node input = bench.node();
        Node feedback = bench.node();
        Node out = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 12.0));
        bench.add(new VoltageSource(input, Node.GROUND, 1.5));
        bench.part("op_amp", Map.of(), input, feedback, out, supply, Node.GROUND);
        bench.part("resistor", Map.of("ohms", 20.0e3), out, feedback);
        bench.part("resistor", Map.of("ohms", 10.0e3), feedback, Node.GROUND);
        assertEquals(4.5, bench.run(1.0, 0.01).voltage(out), 4.5e-3);
        assertTrue(bench.stress.destroyed().isEmpty());

        Bench reversed = new Bench();
        Node plus = reversed.node();
        reversed.add(new VoltageSource(plus, Node.GROUND, 9.0));
        int first = reversed.part("op_amp", Map.of(), Node.GROUND, Node.GROUND, reversed.node(), Node.GROUND, plus);
        reversed.run(30.0, 0.05);
        assertEquals(OptionalInt.of(first), reversed.stress.destroyed());
    }

    /** @return le montage VCC, résistance, LED, masse, après 30 s */
    private static Bench ledOn(double supplyV, double ohms) {
        Bench bench = new Bench();
        Node supply = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, supplyV));
        if (ohms > 0.0) {
            Node anode = bench.node();
            bench.part("resistor", Map.of("ohms", ohms), supply, anode);
            bench.part("led", Map.of(), anode, Node.GROUND);
        } else {
            bench.part("led", Map.of(), supply, Node.GROUND);
        }
        bench.run(30.0, 0.05);
        return bench;
    }

    @Test
    @DisplayName("LED : valeurs de LTspice nl6 (à 0,1 %) ; 5 et 12 V avec résistance, grillée sans")
    void led() {
        double[][] reference = {{2, 1.679}, {5, 1.84409}, {8, 1.95426}, {12, 2.08855}};
        for (double[] point : reference) {
            Bench bench = ledOn(point[0], 330.0);
            assertEquals(point[1], bench.result.solution().voltage(new Node(2)), point[1] * 1.0e-3,
                    point[0] + " V");
        }
        assertTrue(ledOn(5.0, 330.0).stress.destroyed().isEmpty());
        assertTrue(ledOn(12.0, 680.0).stress.destroyed().isEmpty());
        assertTrue(ledOn(5.0, 0.0).stress.destroyed().isPresent());
        assertTrue(ledOn(12.0, 0.0).stress.destroyed().isPresent());
    }

    @Test
    @DisplayName("LED dessinée : l'extracteur ajoute son nœud interne, pour l'aperçu comme pour la carte")
    void drawnLed() {
        SchematicDesign design = SchematicDesign.EMPTY.withParts(List.of(
                new Part("supply", -2, 0, Orientation.R0, "VCC", Map.of()),
                new Part("resistor", 0, 0, Orientation.R0, "R1", Map.of("ohms", 330.0)),
                new Part("led", 4, 0, Orientation.R0, "LED1", Map.of()),
                new Part("ground", 6, 0, Orientation.R0, "GND", Map.of())));
        assertEquals(List.of(), DesignValidator.validate(design));
        ExtractedCircuit circuit = CircuitExtractor.forPreview(design);
        assertEquals(4, circuit.circuit().nodeCount()); // masse, VCC, anode, nœud interne
        assertEquals(2, circuit.origins().stream().filter(part -> part.ref().equals("LED1")).count());
        assertEquals(2, CircuitExtractor.forBoard(design).origins().stream()
                .filter(part -> part.ref().equals("LED1")).count());
    }

    @Test
    @DisplayName("Transformateur : 250 V efficaces à vide, un peu moins chargé à 5 VA ; grillé en continu")
    void transformer() {
        double openV = secondaryPeakV(1.0e9);
        double loadedV = secondaryPeakV(12.5e3);
        assertEquals(250.0 * Math.sqrt(2.0), openV, 6.0);
        assertTrue(loadedV < openV - 10.0 && loadedV > 0.85 * openV, openV + " puis " + loadedV);

        Bench bench = new Bench();
        Node primary = bench.node();
        Node secondary = bench.node();
        bench.add(new VoltageSource(primary, Node.GROUND, 12.0));
        bench.part("transformer", Map.of(), primary, Node.GROUND, secondary, Node.GROUND);
        bench.part("resistor", Map.of("ohms", 1.0e6), secondary, Node.GROUND);
        bench.run(20.0, 0.05);
        assertTrue(bench.stress.destroyed().isPresent());
    }

    /** @return la crête du secondaire après 1 s, sur une charge de {@code loadOhm} */
    private static double secondaryPeakV(double loadOhm) {
        Bench bench = new Bench();
        Node primary = bench.node();
        Node secondary = bench.node();
        bench.add(new VoltageSource(primary, Node.GROUND,
                new Waveform.Sine(0.0, 12.0 * Math.sqrt(2.0), 50.0)));
        bench.part("transformer", Map.of(), primary, Node.GROUND, secondary, Node.GROUND);
        bench.add(new Resistor(secondary, Node.GROUND, loadOhm));
        bench.run(1.0, 0.001);
        double peakV = 0.0;
        for (int i = 0; i < 200; i++) {
            peakV = Math.max(peakV, bench.run(1.0e-4, 1.0e-4).voltage(secondary));
        }
        assertTrue(bench.stress.destroyed().isEmpty());
        return peakV;
    }

    @Test
    @DisplayName("Potentiomètre : diviseur réglable ; la moitié côté curseur brûle aussi")
    void potentiometer() {
        Bench bench = new Bench();
        Node supply = bench.node();
        Node wiper = bench.node();
        bench.add(new VoltageSource(supply, Node.GROUND, 12.0));
        bench.part("potentiometer", Map.of("position", 0.25), supply, Node.GROUND, wiper);
        assertEquals(9.0, bench.run(1.0, 0.05).voltage(wiper), 1.0e-6);
        assertTrue(bench.stress.destroyed().isEmpty());

        // Curseur presque à la masse, alimenté par la broche 2 : seule la seconde moitié conduit.
        Bench burnt = new Bench();
        Node high = burnt.node();
        burnt.add(new VoltageSource(high, Node.GROUND, 12.0));
        burnt.part("potentiometer", Map.of("ohms", 100.0, "position", 0.9), burnt.node(), Node.GROUND, high);
        burnt.run(30.0, 0.05);
        assertEquals(1, burnt.stress.destroyed().orElse(-1) - 1); // la seconde résistance
    }

    @Test
    @DisplayName("Chaque nouveau composant a des limites que sa surcharge dépasse")
    void everyNewPartCanBurn() {
        assertBurns("relay", new Stress(0.7, 0.0, 0.0, 0.0), new Stress(0.0, 1.5, 0.0, 0.0),
                new Stress(0.0, 0.0, 500.0, 0.0));
        assertBurns("transformer", new Stress(2.5, 0.0, 0.0, 0.0), new Stress(0.0, 0.0, 2000.0, 0.0));
        assertBurns("vacuum_diode", new Stress(0.0, 0.07, 0.0, 0.0), new Stress(0.0, 0.0, 1300.0, 0.0));
        assertBurns("triode", new Stress(2.5, 0.0, 0.0, 0.0), new Stress(0.0, 0.012, 0.0, 0.0),
                new Stress(0.0, 0.0, 310.0, 0.0), new Stress(0.0, 0.0, 0.0, 60.0));
        assertBurns("zener", new Stress(1.1, 0.0, 0.0, 0.0));
        assertBurns("led", new Stress(0.13, 0.0, 0.0, 0.0), new Stress(0.0, 0.03, 0.0, 0.0),
                new Stress(0.0, 0.0, 7.0, 0.0));
        assertBurns("potentiometer", new Stress(1.1, 0.0, 0.0, 0.0), new Stress(0.0, 0.15, 0.0, 0.0));
        assertBurns("capacitor_hv", new Stress(0.0, 0.0, 460.0, 0.0));
        assertBurns("regulator", new Stress(0.0, 0.0, 36.0, 0.0));
        assertBurns("op_amp", new Stress(3.2, 0.0, 0.0, 0.0), new Stress(0.0, 0.08, 0.0, 0.0),
                new Stress(0.0, 0.0, 41.0, 0.0), new Stress(0.0, 0.0, 0.0, 33.0));
        assertBurns("ota", new Stress(1.2, 0.0, 0.0, 0.0), new Stress(0.0, 3.0e-3, 0.0, 0.0),
                new Stress(0.0, 0.0, 37.0, 0.0), new Stress(0.0, 0.0, 0.0, 5.1));
        assertBurns("jfet_n", new Stress(0.63, 0.0, 0.0, 0.0), new Stress(0.0, 0.015, 0.0, 0.0),
                new Stress(0.0, 0.0, 26.0, 0.0), new Stress(0.0, 0.0, 0.0, 26.0));
        assertBurns("jfet_p", new Stress(0.71, 0.0, 0.0, 0.0), new Stress(0.0, 0.015, 0.0, 0.0),
                new Stress(0.0, 0.0, 41.0, 0.0), new Stress(0.0, 0.0, 0.0, 41.0));
        assertBurns("buzzer", new Stress(0.6, 0.0, 0.0, 0.0), new Stress(0.0, 0.0, 31.0, 0.0));
        // 250 V claquent le condensateur ordinaire, pas le haute tension.
        Stress high = new Stress(0.0, 0.0, 250.0, 0.0);
        assertTrue(ComponentCatalog.find("capacitor").orElseThrow().ratings().isDestroyedBy(high));
        assertTrue(!ComponentCatalog.find("capacitor_hv").orElseThrow().ratings().isDestroyedBy(high));
    }

    private static void assertBurns(String kindId, Stress... stresses) {
        Ratings ratings = ComponentCatalog.find(kindId).orElseThrow().ratings();
        for (Stress stress : stresses) {
            assertTrue(ratings.isDestroyedBy(stress), kindId + " " + stress);
        }
        assertTrue(!ratings.isDestroyedBy(Stress.NONE), kindId);
    }

    @Test
    @DisplayName("Banc : relais, tubes, puces et JFET refusés, transformateur non testable, avec le repère")
    void benchRefusals() {
        assertRefused("relay", InventionReport.Reason.TRANSISTORS_REQUIRED, 5);
        assertRefused("triode", InventionReport.Reason.TRANSISTORS_REQUIRED, 3);
        assertRefused("vacuum_diode", InventionReport.Reason.TRANSISTORS_REQUIRED, 2);
        assertRefused("regulator", InventionReport.Reason.TRANSISTORS_REQUIRED, 3);
        assertRefused("op_amp", InventionReport.Reason.TRANSISTORS_REQUIRED, 6); // un nœud interne
        assertRefused("ota", InventionReport.Reason.TRANSISTORS_REQUIRED, 6);
        assertRefused("jfet_n", InventionReport.Reason.TRANSISTORS_REQUIRED, 3);
        assertRefused("jfet_p", InventionReport.Reason.TRANSISTORS_REQUIRED, 3);
        assertRefused("transformer", InventionReport.Reason.UNSUPPORTED_COMPONENT, 4);
    }

    private static void assertRefused(String kindId, InventionReport.Reason reason, int pinCount) {
        Circuit circuit = new Circuit();
        Node input = circuit.addNode();
        Node output = circuit.addNode();
        Node supply = circuit.addNode();
        List<Node> pins = new ArrayList<>();
        for (int i = 0; i < pinCount; i++) {
            pins.add(i == 0 ? input : i == 1 ? output : circuit.addNode());
        }
        Part part = new Part(kindId, 0, 0, Orientation.R0, "X7", Map.of());
        List<Component> built = ComponentCatalog.find(kindId).orElseThrow().model().build(part, pins);
        built.forEach(circuit::add);
        InventionReport report = InventionBench.test(new GateUnderTest(circuit, List.of(input), output,
                supply, java.util.Collections.nCopies(built.size(), Ratings.NONE),
                java.util.Collections.nCopies(built.size(), "X7")), LogicFamily.CMOS_5V);
        assertEquals(new InventionReport.Rejected(reason, List.of("X7")), report, kindId);
    }
}
