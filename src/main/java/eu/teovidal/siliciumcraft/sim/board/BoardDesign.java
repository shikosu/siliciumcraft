package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;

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
    Bom bom();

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
        public Bom bom() {
            return Bom.of(design);
        }

        @Override
        public String fingerprint() {
            return Fingerprint.of(design, pinout);
        }
    }
}
