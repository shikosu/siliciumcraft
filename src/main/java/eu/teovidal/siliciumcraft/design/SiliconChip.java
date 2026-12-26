package eu.teovidal.siliciumcraft.design;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;

/**
 * Ce qu'est une puce, à côté de son plan logique. Se déduit du plan ; gardé pour ne pas recalculer
 * l'empreinte à chaque infobulle.
 *
 * @param key         identité de la puce
 * @param transistors nombre de transistors
 * @param pins        broches du boîtier
 * @param box         le boîtier
 */
public record SiliconChip(ChipKey key, int transistors, int pins, ChipPackage box) {

    /** Puce dans le plus simple des boîtiers qui lui conviennent. */
    public SiliconChip(ChipKey key, int transistors, int pins) {
        this(key, transistors, pins, ChipPackage.simplest(pins));
    }
}
