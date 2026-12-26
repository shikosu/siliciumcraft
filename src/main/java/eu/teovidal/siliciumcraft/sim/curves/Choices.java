package eu.teovidal.siliciumcraft.sim.curves;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;

/** Règles communes aux boutons de choix : ce qu'un clic propose, et ce qu'on propose sans clic. */
final class Choices {

    private Choices() {
    }

    /**
     * Choix suivant d'un bouton. Le composant sélectionné sur la feuille passe devant : avec trente résistances, le
     * joueur ne fait pas défiler la liste.
     *
     * @param all      choix possibles, non vides
     * @param current  choix actuel ; absent de la liste, on part du premier
     * @param selected choix que désigne la sélection, s'il y en a un
     */
    static <T> T next(List<T> all, T current, Optional<T> selected) {
        if (selected.isPresent() && !selected.get().equals(current)) {
            return selected.get();
        }
        return all.get((all.indexOf(current) + 1) % all.size());
    }

    /** @return dans cette liste, la grandeur que commande le composant sélectionné */
    static Optional<Stimulus> selected(List<Stimulus> all, Optional<Part> selection, SchematicDesign design) {
        return selection.flatMap(part -> Stimulus.of(part, Technology.of(design).supply()))
                .flatMap(wanted -> named(all, wanted.name()));
    }

    static Optional<Stimulus> named(List<Stimulus> all, String name) {
        return all.stream().filter(each -> each.name().equals(name)).findFirst();
    }

    /** @return la première sonde qui n'est pas posée sur la source elle-même : la mesurer ne montrerait qu'elle */
    static Optional<GridPoint> probeAwayFrom(Stimulus source, SchematicDesign design) {
        if (source.kind() != Stimulus.Kind.VOLTAGE) {
            return design.probes().stream().findFirst();
        }
        NetMap nets = CircuitExtractor.netsOf(design);
        return design.probes().stream().filter(probe -> nets.netAt(probe).isPresent()
                && !nets.netAt(probe).equals(nets.netAt(source.outlet()))).findFirst();
    }
}
