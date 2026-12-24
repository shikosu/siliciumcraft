package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.Arrays;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;

/**
 * Technologie visée par un schéma. Le nom est celui enregistré dans
 * {@link SchematicDesign#family()} : il choisit l'alimentation de la carte.
 */
public enum Technology {

    CMOS, TTL, RTL, RELAY, TUBE, AUDIO;

    /** @return l'alimentation d'une carte de cette technologie */
    public BoardSupply supply() {
        return switch (this) {
            case CMOS, TTL, RTL -> BoardSupply.LOGIC_5V;
            case RELAY -> BoardSupply.RELAY_12V;
            case TUBE -> BoardSupply.TUBE_250V;
            case AUDIO -> BoardSupply.AUDIO_12V;
        };
    }

    /** @return la famille des portes que le banc peut en tirer ; vide pour les relais, les tubes et l'audio */
    public Optional<LogicFamily> gates() {
        return LogicFamily.byName(name());
    }

    /** @return la technologie de ce schéma ; CMOS si son nom est inconnu (le validateur le refuse) */
    public static Technology of(SchematicDesign design) {
        return byName(design.family()).orElse(CMOS);
    }

    /** @return la technologie de ce nom, tel qu'il est enregistré */
    public static Optional<Technology> byName(String name) {
        return Arrays.stream(values()).filter(technology -> technology.name().equals(name)).findFirst();
    }
}
