package eu.teovidal.siliciumcraft.design;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;

/**
 * Ce qu'est une puce, à côté de son plan logique. Se déduit du plan ; gardé pour ne pas recalculer
 * l'empreinte à chaque infobulle.
 *
 * @param key         identité de la puce
 * @param transistors nombre de transistors
 * @param pins        broches du boîtier
 */
public record SiliconChip(ChipKey key, int transistors, int pins) {
}
