package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.List;
import java.util.Optional;

/**
 * Ce que le terminal affiche de l'état du processeur.
 *
 * @param pc          compteur de programme : l'instruction suivante, ou celle qui a causé l'arrêt
 * @param registers   les 32 registres
 * @param stop        cause de l'arrêt ; vide si le programme tourne
 * @param stopValue   adresse ou instruction fautive
 * @param paused      arrêté par le joueur
 * @param frequencyHz fréquence de l'horloge, en hertz
 */
public record Monitor(int pc, List<Integer> registers, Optional<CpuTrap.Cause> stop, int stopValue,
                      boolean paused, double frequencyHz) {

    public Monitor {
        registers = List.copyOf(registers);
    }
}
