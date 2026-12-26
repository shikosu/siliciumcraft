package eu.teovidal.siliciumcraft.cleanroom;

import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;

/**
 * Pièce vue par un filtre.
 *
 * @param result         {@code ENCLOSED} pour une salle, {@code SCANNING} tant qu'on ne sait pas, sinon la raison
 * @param particlesPerM3 particules d'au moins 0,5 µm par m³
 * @param volumeM3       volume en m³
 * @param leaks          traversées qui fuient
 */
public record RoomStatus(RoomScanner.Result result, double particlesPerM3, int volumeM3, int leaks) {
}
