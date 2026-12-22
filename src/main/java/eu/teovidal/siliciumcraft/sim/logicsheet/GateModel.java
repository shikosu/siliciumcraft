package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;

/**
 * Porte inventée, utilisable dans un schéma logique. Deux NAND de performances différentes sont
 * deux modèles.
 *
 * @param id         identifiant de l'invention : le serveur vérifie que le joueur la possède
 * @param name       nom donné par le joueur
 * @param type       fonction logique
 * @param inputCount nombre d'entrées
 * @param specs      caractéristiques mesurées au banc
 * @param bom        composants du circuit inventé ; vide pour les portes d'avant la nomenclature
 */
public record GateModel(UUID id, String name, GateType type, int inputCount, GateSpecs specs,
                        Bom bom) {

    /** @return {@code true} si c'est la même porte ; seul le nom affiché peut différer */
    public boolean isSameGate(GateModel other) {
        return id.equals(other.id) && type == other.type && inputCount == other.inputCount
                && specs.equals(other.specs) && bom.equals(other.bom);
    }
}
