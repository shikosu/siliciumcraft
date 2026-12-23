package eu.teovidal.siliciumcraft.sim.board;

import java.util.Set;

/**
 * Façon de monter un composant. Un composant <b>de surface</b> est posé sur sa pâte par une placeuse ; un
 * composant <b>traversant</b> passe ses pattes dans des trous, et se soude par-dessous.
 */
public final class Mounting {

    /** Trop lourds ou trop fragiles pour une placeuse ({@code docs/14-INDUSTRIE.md}). */
    private static final Set<String> THROUGH_HOLE = Set.of("relay", "transformer", "vacuum_diode", "triode");

    private Mounting() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param kindId type du composant dans une nomenclature */
    public static boolean isThroughHole(String kindId) {
        return THROUGH_HOLE.contains(kindId);
    }

    /** @return vrai si un composant de cette nomenclature est traversant ; le boîtier des puces n'y figure pas */
    public static boolean needsThroughHole(PartsList parts) {
        return parts.discrete().counts().keySet().stream().anyMatch(Mounting::isThroughHole);
    }
}
