package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Schéma électronique dessiné par le joueur : ce qui est enregistré dans l'item « plan ».
 *
 * @param name   nom donné par le joueur
 * @param family nom de la famille logique visée (voir {@link LogicFamily#byName}), qui fixe VCC
 * @param parts  composants
 * @param wires  fils ; les connexions sont déduites de leur position (voir
 *               {@link eu.teovidal.siliciumcraft.sim.sheet.NetMap})
 * @param probes points mesurés à l'oscilloscope ; sur un ampèremètre, on mesure son courant
 */
public record SchematicDesign(String name, String family, List<Part> parts, List<WireSegment> wires,
                              List<GridPoint> probes) {

    public static final SchematicDesign EMPTY =
            new SchematicDesign("", LogicFamily.CMOS_5V.name(), List.of(), List.of(), List.of());

    public SchematicDesign {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
        probes = List.copyOf(probes);
    }

    public SchematicDesign withName(String newName) {
        return new SchematicDesign(newName, family, parts, wires, probes);
    }

    public SchematicDesign withFamily(String newFamily) {
        return new SchematicDesign(name, newFamily, parts, wires, probes);
    }

    public SchematicDesign withParts(List<Part> newParts) {
        return new SchematicDesign(name, family, newParts, wires, probes);
    }

    public SchematicDesign withWires(List<WireSegment> newWires) {
        return new SchematicDesign(name, family, parts, newWires, probes);
    }

    public SchematicDesign withProbes(List<GridPoint> newProbes) {
        return new SchematicDesign(name, family, parts, wires, newProbes);
    }
}
