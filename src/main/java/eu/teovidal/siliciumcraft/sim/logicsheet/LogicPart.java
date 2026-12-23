package eu.teovidal.siliciumcraft.sim.logicsheet;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Élément posé sur une feuille logique.
 *
 * @param element     nature de l'élément
 * @param x           abscisse de l'origine, en pas de grille
 * @param y           ordonnée de l'origine, en pas de grille (vers le bas)
 * @param orientation rotation et miroir
 * @param ref         repère unique ; pour une entrée ou une sortie, son nom (« A »)
 */
public record LogicPart(LogicElement element, int x, int y, Orientation orientation, String ref) {

    /** @return la position d'une broche sur la feuille, en tenant compte de l'orientation */
    public GridPoint positionOf(LogicPin pin) {
        return orientation.apply(pin.position()).plus(x, y);
    }

    public GridPoint origin() {
        return new GridPoint(x, y);
    }

    /** @return une entrée d'un bit au même endroit si c'est une horloge ; sinon l'élément lui-même */
    public LogicPart withClockAsInput() {
        return element instanceof LogicElement.Clock
                ? new LogicPart(new LogicElement.Input(1), x, y, orientation, ref) : this;
    }
}
