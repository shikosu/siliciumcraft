package eu.teovidal.siliciumcraft.sim.logicsheet;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Broche d'un élément logique.
 *
 * @param name     nom affiché (« D », « Q »…) ; pour un sous-circuit, le nom de son port
 * @param position position autour de l'origine de l'élément, avant orientation
 * @param width    nombre de bits
 */
public record LogicPin(String name, GridPoint position, int width) {

    LogicPin(String name, int x, int y, int width) {
        this(name, new GridPoint(x, y), width);
    }
}
