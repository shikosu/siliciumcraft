package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.Comparator;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Une feuille de schéma logique. Un fil est un bus dès que ses broches ont plusieurs bits.
 *
 * @param name  nom, unique dans le plan
 * @param parts éléments
 * @param wires fils
 */
public record LogicSheet(String name, List<LogicPart> parts, List<WireSegment> wires) {

    public LogicSheet {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
    }

    public LogicSheet withName(String newName) {
        return new LogicSheet(newName, parts, wires);
    }

    public LogicSheet withParts(List<LogicPart> newParts) {
        return new LogicSheet(name, newParts, wires);
    }

    public LogicSheet withWires(List<WireSegment> newWires) {
        return new LogicSheet(name, parts, newWires);
    }

    /** @return les entrées, dans l'ordre des broches du sous-circuit */
    List<LogicPart> inputs() {
        return ports(LogicElement.Input.class);
    }

    /** @return les sorties, dans l'ordre des broches du sous-circuit */
    List<LogicPart> outputs() {
        return ports(LogicElement.Output.class);
    }

    /** De haut en bas, puis de gauche à droite : l'ordre du dessin. */
    private List<LogicPart> ports(Class<? extends LogicElement> kind) {
        return parts.stream().filter(part -> kind.isInstance(part.element()))
                .sorted(Comparator.comparingInt(LogicPart::y)
                        .thenComparingInt(LogicPart::x))
                .toList();
    }
}
