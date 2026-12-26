package eu.teovidal.siliciumcraft.sim.schematic;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Broche d'un type de composant.
 *
 * @param name     nom court (« G », « D », « + »…)
 * @param position position autour de l'origine du composant, avant orientation
 */
public record Pin(String name, GridPoint position) {

    Pin(String name, int x, int y) {
        this(name, new GridPoint(x, y));
    }
}
