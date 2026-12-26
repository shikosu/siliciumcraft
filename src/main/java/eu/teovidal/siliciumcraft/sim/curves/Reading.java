package eu.teovidal.siliciumcraft.sim.curves;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/** Ce qu'un balayage porte sur un de ses axes. */
public sealed interface Reading {

    /** La grandeur balayée elle-même : l'abscisse habituelle. */
    record Variable() implements Reading {
    }

    /**
     * Une sonde de l'oscilloscope : une tension, ou un courant si elle est posée sur un ampèremètre.
     *
     * @param at place de la sonde : son rang change quand le joueur en retire une autre
     */
    record AtProbe(GridPoint at) implements Reading {
    }

    /**
     * Courant d'un composant, sans ampèremètre à dessiner. Il est compté comme sur une fiche : <b>débité</b> par une
     * source, et <b>entrant</b> par la broche {@link #pinOf} pour tout le reste.
     *
     * @param name repère du composant ; « VCC » pour l'alimentation
     */
    record Through(String name) implements Reading {
    }

    /** Nom de l'alimentation, dont les exemplaires ne font qu'une source. */
    String SUPPLY = "VCC";

    /** @return le courant de ce composant, s'il peut se mesurer */
    static Optional<Through> through(Part part, SchematicDesign design) {
        return ComponentCatalog.find(part.kind()).flatMap(kind -> switch (kind.role()) {
            case CIRCUIT, GENERATOR, AMMETER, INPUT -> Optional.of(new Through(part.ref()));
            // Le rail d'une carte audio est un convertisseur : son courant n'est pas une inconnue du solveur.
            case SUPPLY -> Technology.of(design).supply().hasNegativeRail() ? Optional.empty()
                    : Optional.of(new Through(SUPPLY));
            case GROUND, SUPPLY_NEGATIVE, OUTPUT -> Optional.empty();
        });
    }

    /** @return le composant dont on mesure ce courant, s'il est toujours dans le schéma */
    static Optional<Part> partOf(Through through, SchematicDesign design) {
        return design.parts().stream()
                .filter(part -> through(part, design).filter(through::equals).isPresent()).findFirst();
    }

    /** @return le rang de la broche où l'on mesure : collecteur, drain, sortie d'un circuit intégré, sinon la première */
    static int pinOf(Part part) {
        return switch (part.kind()) {
            case "npn", "pnp", "nmos", "pmos", "jfet_n", "jfet_p" -> 1;
            case "regulator", "op_amp", "op_amp_audio" -> 2;
            case "ota" -> 3;
            default -> 0;
        };
    }
}
