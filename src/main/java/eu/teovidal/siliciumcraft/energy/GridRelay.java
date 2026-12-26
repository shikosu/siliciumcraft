package eu.teovidal.siliciumcraft.energy;

import net.minecraft.core.Direction;

/**
 * Appareil qui passe le courant à un appareil accolé de même nature, sans câble entre eux : les afficheurs assemblés en
 * panneau. Tous ceux qui se relaient ainsi forment un seul point du circuit : un panneau, quelle que soit sa taille,
 * ne compte que pour une jonction.
 */
public interface GridRelay {

    /**
     * @param side      côté où se trouve le voisin
     * @param neighbour appareil accolé
     * @return vrai si le courant passe de l'un à l'autre par ce contact ; la réponse du voisin doit être la même
     */
    boolean relaysTo(Direction side, GridRelay neighbour);
}
