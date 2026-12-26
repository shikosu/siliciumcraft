package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.client.tutorial.element.DrawingElement.Drawing;
import eu.teovidal.siliciumcraft.client.tutorial.element.DrawingElement.Figure;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Circuits dessinés dans les tutoriels, avec les vrais symboles des éditeurs.
 *
 * <p>Les tests les passent dans les vrais moteurs : ce que le tutoriel montre fonctionne si le joueur le recopie.
 */
public final class TutorialCircuits {

    private TutorialCircuits() {
        // Classe utilitaire : pas d'instance.
    }

    /** Inverseur CMOS : un PMOS vers l'alimentation, un NMOS vers la masse. */
    public static final class Inverter {

        public static final List<Part> PARTS = List.of(
                part("supply", 1, -2, "VCC1"), part("pmos", 0, 0, "M1"), part("nmos", 0, 6, "M2"),
                part("ground", 1, 8, "GND1"), part("input", -2, 3, "A"), part("output", 1, 3, "Y"));
        public static final Map<String, List<WireSegment>> NETS = Map.of(
                "A", List.of(wire(-2, 0, -2, 3), wire(-2, 3, -2, 6)),
                "Y", List.of(wire(1, 2, 1, 3), wire(1, 3, 1, 4)));

        private Inverter() {
        }

        public static SchematicDesign design() {
            return SchematicDesign.EMPTY.withName("NOT").withParts(PARTS)
                    .withWires(NETS.values().stream().flatMap(List::stream).toList());
        }

        static Drawing drawing() {
            return new Drawing(PARTS.stream().map(part -> new Figure(
                    ComponentCatalog.find(part.kind()).orElseThrow().symbol().apply(part),
                    part.x(), part.y(), part.orientation())).toList(), NETS);
        }

        private static Part part(String kind, int x, int y, String ref) {
            return new Part(kind, x, y, Orientation.R0, ref, Map.of());
        }
    }

    /** Demi-additionneur : S = A ⊕ B est la somme, C = A · B la retenue. */
    public static final class HalfAdder {

        public static final Map<String, List<WireSegment>> NETS = Map.of(
                "A", List.of(wire(-7, -1, -3, -1), wire(-5, -1, -5, 4), wire(-5, 4, -3, 4)),
                "B", List.of(wire(-7, 1, -3, 1), wire(-6, 1, -6, 6), wire(-6, 6, -3, 6)),
                "S", List.of(wire(3, 0, 5, 0)),
                "C", List.of(wire(3, 5, 5, 5)));
        private static final GateModel XOR = gate(1, GateType.XOR);
        private static final GateModel AND = gate(2, GateType.AND);

        private HalfAdder() {
        }

        /** @return la feuille, avec des portes de démonstration de 1 ns */
        public static LogicDesign design() {
            LogicDesign empty = LogicDesign.EMPTY.withGateModels(List.of(XOR, AND));
            return empty.withSheet(empty.sheet()
                    .withParts(List.of(
                            part(new LogicElement.Gate(XOR.id()), 0, 0, "U1"),
                            part(new LogicElement.Gate(AND.id()), 0, 5, "U2"),
                            part(new LogicElement.Input(1), -7, -1, "A"),
                            part(new LogicElement.Input(1), -7, 1, "B"),
                            part(new LogicElement.Output(1), 5, 0, "S"),
                            part(new LogicElement.Output(1), 5, 5, "C")))
                    .withWires(NETS.values().stream().flatMap(List::stream).toList()));
        }

        static Drawing drawing() {
            LogicDesign design = design();
            return new Drawing(design.sheet().parts().stream().map(part -> new Figure(
                    LogicSymbols.symbol(part, design), part.x(), part.y(), part.orientation())).toList(), NETS);
        }

        private static LogicPart part(LogicElement element, int x, int y, String ref) {
            return new LogicPart(element, x, y, Orientation.R0, ref);
        }

        private static GateModel gate(long id, GateType type) {
            return new GateModel(new UUID(0, id), type.name(), type, 2,
                    GateSpecs.combinational(1_000, 1.0e-12, 0, 8), Bom.EMPTY);
        }
    }

    /** Capteur de lumière : LDR vers VCC, 10 kΩ vers la masse, et le milieu numérisé sur 8 bits. */
    public static final class LightSensor {

        public static final List<Part> PARTS = List.of(
                part("supply", -4, 0, "VCC1", Map.of()), part(SensorParts.LDR, 0, 0, "LDR1", Map.of()),
                new Part("resistor", 3, 2, Orientation.R90, "R1", Map.of()),
                part("ground", 3, 4, "GND1", Map.of()),
                part("output", 5, 0, "Y", Map.of(ComponentCatalog.ADC.key(), 1.0)));
        public static final Map<String, List<WireSegment>> NETS = Map.of(
                "VCC", List.of(wire(-4, 0, -2, 0)),
                "Y", List.of(wire(2, 0, 3, 0), wire(3, 0, 5, 0)));

        private LightSensor() {
        }

        public static SchematicDesign design() {
            return SchematicDesign.EMPTY.withName("LUX").withParts(PARTS)
                    .withWires(NETS.values().stream().flatMap(List::stream).toList());
        }

        static Drawing drawing() {
            return new Drawing(PARTS.stream().map(part -> new Figure(
                    ComponentCatalog.find(part.kind()).orElseThrow().symbol().apply(part),
                    part.x(), part.y(), part.orientation())).toList(), NETS);
        }

        private static Part part(String kind, int x, int y, String ref, Map<String, Double> values) {
            return new Part(kind, x, y, Orientation.R0, ref, values);
        }
    }

    private static WireSegment wire(int x1, int y1, int x2, int y2) {
        return new WireSegment(x1, y1, x2, y2);
    }
}
