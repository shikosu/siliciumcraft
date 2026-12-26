package eu.teovidal.siliciumcraft.sim.schematic;

/**
 * Ce que les capteurs d'une carte mesurent autour d'elle. Le jeu le lit dans le monde et le transmet à la
 * carte, comme il lui transmet VCC : la simulation ne connaît pas Minecraft.
 *
 * @param lux     éclairement, en lux
 * @param celsius température, en degrés Celsius
 */
public record Ambient(double lux, double celsius) {
}
