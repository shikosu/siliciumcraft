package eu.teovidal.siliciumcraft.sim.challenge.reference;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Dessine un schéma électronique à partir de sa liste de connexions, comme sur une plaque à bandes : les pièces sont
 * en ligne, chaque net est une bande horizontale dessous, et un fil vertical descend de chaque broche à sa bande.
 *
 * <pre>
 *     ┌─R1─┐   ┌─C1─┐
 *     │    │   │    │
 *   ──●────┼───┼────┼──── IN
 *          ●───●────┼──── OUT
 * </pre>
 *
 * Les nets {@code VCC}, {@code VEE} et {@code GND} sont des symboles posés sur les broches ; {@code IN} et
 * {@code OUT} portent une étiquette de port.
 */
public final class AnalogPen {

    private static final int PART_PITCH = 10;
    private static final int FIRST_ROW = 6;
    private static final int ROW_PITCH = 2;
    /** Détour d'une broche qui en a une autre juste au-dessous. */
    private static final int DETOUR = 2;

    private final Technology technology;
    private final List<Part> parts = new ArrayList<>();
    private final List<WireSegment> wires = new ArrayList<>();
    /** Abscisses des fils qui descendent vers chaque net, dans l'ordre d'apparition des nets. */
    private final Map<String, List<Integer>> drops = new LinkedHashMap<>();
    private int x;

    public AnalogPen(Technology technology) {
        this.technology = technology;
    }

    /** Pose un composant ; un net par broche, dans l'ordre du catalogue. */
    public AnalogPen part(String kind, String ref, Map<String, Double> values, String... nets) {
        Part part = new Part(kind, x, 0, Orientation.R0, ref, values);
        List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
        parts.add(part);
        for (int i = 0; i < pins.size(); i++) {
            GridPoint at = part.positionOf(pins.get(i));
            switch (nets[i]) {
                case "GND" -> symbol("ground", "GND", at);
                case "VCC" -> symbol("supply", "VCC", at);
                case "VEE" -> symbol("supply_negative", "VEE", at);
                default -> drop(at, pins.stream().map(part::positionOf)
                        .anyMatch(other -> other.x() == at.x() && other.y() > at.y()), nets[i]);
            }
        }
        x += PART_PITCH;
        return this;
    }

    private void symbol(String kind, String ref, GridPoint at) {
        parts.add(new Part(kind, at.x(), at.y(), Orientation.R0, ref, Map.of()));
    }

    private void drop(GridPoint pin, boolean blocked, String net) {
        int column = pin.x();
        if (blocked) {
            column += pin.x() < x ? -DETOUR : DETOUR;
            wires.add(new WireSegment(pin.x(), pin.y(), column, pin.y()));
        }
        drops.computeIfAbsent(net, name -> new ArrayList<>()).add(column);
        wires.add(new WireSegment(column, pin.y(), column, row(net)));
    }

    private int row(String net) {
        return FIRST_ROW + ROW_PITCH * new ArrayList<>(drops.keySet()).indexOf(net);
    }

    public AnalogPen resistor(String ref, double ohms, String a, String b) {
        return part("resistor", ref, Map.of("ohms", ohms), a, b);
    }

    public AnalogPen capacitor(String ref, double farads, String a, String b) {
        return part("capacitor", ref, Map.of("farads", farads), a, b);
    }

    public AnalogPen zener(String ref, double volts, String anode, String cathode) {
        return part("zener", ref, Map.of("zener_volts", volts), anode, cathode);
    }

    public AnalogPen npn(String ref, String collector, String base, String emitter) {
        return part("npn", ref, Map.of(), base, collector, emitter);
    }

    /** AOP alimenté par les rails de la carte. */
    public AnalogPen opAmp(String kind, String ref, String plus, String minus, String output) {
        return part(kind, ref, Map.of(), plus, minus, output, "VCC",
                technology.supply().hasNegativeRail() ? "VEE" : "GND");
    }

    public SchematicDesign design() {
        List<Part> allParts = new ArrayList<>(parts);
        List<WireSegment> allWires = new ArrayList<>(wires);
        drops.forEach((net, columns) -> {
            int left = columns.stream().mapToInt(Integer::intValue).min().orElseThrow();
            int right = columns.stream().mapToInt(Integer::intValue).max().orElseThrow();
            if (left < right) {
                allWires.add(new WireSegment(left, row(net), right, row(net)));
            }
            if (net.equals("IN") || net.equals("OUT")) {
                allParts.add(new Part(net.equals("IN") ? "input" : "output", left, row(net), Orientation.R0, net,
                        Map.of()));
            }
        });
        return new SchematicDesign("", technology.name(), allParts, allWires, List.of());
    }
}
