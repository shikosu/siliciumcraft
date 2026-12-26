package eu.teovidal.siliciumcraft.sim.curves;

/**
 * Plage d'une grandeur, en unité SI. Elle peut descendre : {@code from} est la première valeur parcourue.
 *
 * @param from première valeur
 * @param to   dernière valeur
 */
public record Range(double from, double to) {
}
