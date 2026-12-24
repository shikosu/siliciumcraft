package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.List;

/**
 * Ce que la façade montre du son d'un rack.
 *
 * @param slots un état par emplacement
 * @param level niveau de sortie, volume compris : la crête, qui redescend doucement ; 1 à la pleine échelle
 */
public record RackStatus(List<SlotStatus> slots, double level) {
}
