package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.HashMap;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Composant posé sur un schéma. Ce sont des données brutes : {@code kind} peut être inconnu (schéma
 * fait avec une version plus récente du mod), et c'est {@link DesignValidator} qui le signale.
 *
 * @param kind        identifiant du type, voir {@link ComponentCatalog}
 * @param x           abscisse de l'origine, en pas de grille
 * @param y           ordonnée de l'origine, en pas de grille (vers le bas)
 * @param orientation rotation et miroir
 * @param ref         repère unique (« R1 ») ; pour une broche d'entrée ou de sortie, son nom (« A »)
 * @param values      paramètres réglés ; ceux qui manquent prennent leur valeur par défaut
 */
public record Part(String kind, int x, int y, Orientation orientation, String ref,
                   Map<String, Double> values) {

    public Part {
        values = Map.copyOf(values);
    }

    /** @return la position d'une broche sur la feuille, en tenant compte de l'orientation */
    public GridPoint positionOf(Pin pin) {
        return orientation.apply(pin.position()).plus(x, y);
    }

    /** @return la valeur d'un paramètre, en unité SI */
    public double value(ParamSpec param) {
        return values.getOrDefault(param.key(), param.defaultValue());
    }

    public Part movedBy(int dx, int dy) {
        return new Part(kind, x + dx, y + dy, orientation, ref, values);
    }

    public Part withOrientation(Orientation newOrientation) {
        return new Part(kind, x, y, newOrientation, ref, values);
    }

    public Part withRef(String newRef) {
        return new Part(kind, x, y, orientation, newRef, values);
    }

    public Part withValue(ParamSpec param, double value) {
        Map<String, Double> changed = new HashMap<>(values);
        changed.put(param.key(), value);
        return new Part(kind, x, y, orientation, ref, changed);
    }

    /** @return le composant sans ce réglage : il reprend sa valeur par défaut */
    public Part withoutValue(ParamSpec param) {
        Map<String, Double> changed = new HashMap<>(values);
        changed.remove(param.key());
        return new Part(kind, x, y, orientation, ref, changed);
    }
}
