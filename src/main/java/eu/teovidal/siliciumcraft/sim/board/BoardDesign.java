package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/** Tout ce qui définit une carte : un plan et son brochage. */
public sealed interface BoardDesign {

    /** Nom donné au plan par le joueur ; peut être vide. */
    String name();

    Pinout pinout();

    List<BoardPort> ports();

    /**
     * @return les composants à souder
     * @throws ErcException si une porte du plan date d'avant les nomenclatures
     */
    PartsList parts();

    /** @return l'alimentation de la carte */
    default BoardSupply supply() {
        return BoardSupply.LOGIC_5V;
    }

    /** @return ce plan, sans ces composants */
    default BoardDesign without(List<Part> burnt) {
        return this;
    }

    /** @return l'empreinte du plan et du brochage ; assez longue à calculer, à conserver */
    String fingerprint();

    /** Carte logique. */
    record Logic(LogicDesign design, Pinout pinout) implements BoardDesign {

        @Override
        public String name() {
            return design.sheet().name();
        }

        @Override
        public List<BoardPort> ports() {
            return BoardPort.of(design);
        }

        @Override
        public PartsList parts() {
            return PartsList.of(design);
        }

        @Override
        public String fingerprint() {
            return Fingerprint.of(design, pinout);
        }
    }

    /** Carte analogique. */
    record Analog(SchematicDesign design, Pinout pinout) implements BoardDesign {

        @Override
        public String name() {
            return design.name();
        }

        @Override
        public List<BoardPort> ports() {
            return BoardPort.of(design);
        }

        @Override
        public PartsList parts() {
            return PartsList.of(design);
        }

        @Override
        public String fingerprint() {
            return Fingerprint.of(design, pinout);
        }

        @Override
        public BoardSupply supply() {
            return Technology.of(design).supply();
        }

        /** Un composant grillé n'est plus sur la carte. Les broches, elles, ne grillent pas. */
        @Override
        public Analog without(List<Part> burnt) {
            return new Analog(design.withParts(design.parts().stream()
                    .filter(part -> !burnt.contains(part)).toList()), pinout);
        }
    }
}
