package eu.teovidal.siliciumcraft.sim.curves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Schéma décrit par ses équipotentielles, sans un fil : une étiquette sur chaque broche. « 0 » est la masse, « VCC » et
 * « VEE » les rails, « &gt;A » l'entrée A, tout autre nom une étiquette de sortie.
 */
final class Bench {

    private final String technology;
    private final List<Part> parts = new ArrayList<>();
    private final List<GridPoint> probes = new ArrayList<>();
    private int column;

    Bench(String technology) {
        this.technology = technology;
    }

    Bench add(String kind, String ref, Map<String, Double> values, String... nets) {
        Part part = new Part(kind, column, 0, Orientation.R0, ref, values);
        column += 12;
        parts.add(part);
        List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
        assertEquals(pins.size(), nets.length, ref);
        for (int i = 0; i < nets.length; i++) {
            GridPoint at = part.positionOf(pins.get(i));
            String label = switch (nets[i]) {
                case "0" -> "ground";
                case "VCC" -> "supply";
                case "VEE" -> "supply_negative";
                default -> nets[i].startsWith(">") ? "input" : "output";
            };
            parts.add(new Part(label, at.x(), at.y(), Orientation.R0, nets[i].replace(">", ""), Map.of()));
        }
        return this;
    }

    Bench resistor(String ref, double ohms, String a, String b) {
        return add("resistor", ref, Map.of("ohms", ohms), a, b);
    }

    Bench volts(String ref, double volts, String plus, String minus) {
        return add("dc_source", ref, Map.of("volts", volts), plus, minus);
    }

    /** Pose une sonde sur chaque équipotentielle nommée, ou sur le composant de ce repère. */
    Bench probe(String... names) {
        Arrays.stream(names).map(this::at).forEach(probes::add);
        return this;
    }

    GridPoint at(String name) {
        Part found = parts.stream().filter(part -> part.ref().equals(name)).findFirst().orElseThrow();
        return new GridPoint(found.x(), found.y());
    }

    SchematicDesign design() {
        return new SchematicDesign("test", technology, parts, List.of(), probes);
    }

    static Optional<Part> part(SchematicDesign design, String ref) {
        return design.parts().stream().filter(part -> part.ref().equals(ref) && ComponentCatalog.find(part.kind())
                .orElseThrow().role() != Role.OUTPUT).findFirst();
    }

    /** Calcule sur le fil du test, à partir du circuit neuf. */
    static CurveResult run(SchematicDesign design, CurveRequest request) {
        return new CurveCalculation(design, request, circuit -> circuit.circuit().components()).run();
    }

    static CurveResult.Bode bode(SchematicDesign design, BodeSettings settings) {
        return assertInstanceOf(CurveResult.Bode.class, run(design, settings.request(design)));
    }

    static CurveResult.Sweep sweep(SchematicDesign design, SweepSettings settings) {
        return assertInstanceOf(CurveResult.Sweep.class, run(design, settings.request(design)));
    }

    /** @return l'ordonnée du point d'une courbe le plus proche de cette valeur de la grandeur balayée */
    static double at(CurveResult.Trace trace, double variable) {
        int best = 0;
        for (int i = 1; i < trace.variable().length; i++) {
            if (Math.abs(trace.variable()[i] - variable) < Math.abs(trace.variable()[best] - variable)) {
                best = i;
            }
        }
        return trace.y()[best];
    }
}
