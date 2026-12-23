package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.List;
import java.util.Optional;

/**
 * Tout ce qu'il faut pour reprendre un programme exactement où il en était.
 *
 * @param pc            compteur de programme
 * @param registers     les 32 registres
 * @param stop          cause de l'arrêt ; vide si le programme tourne
 * @param stopValue     adresse ou instruction fautive
 * @param paused        arrêté par le joueur
 * @param cyclesQ8      cycles écoulés depuis la remise à zéro, en 256<sup>es</sup>
 * @param creditQ8      cycles accordés et pas encore utilisés ; négatif si la dernière instruction a débordé
 * @param remainder     fraction de cycle pas encore accordée, en 256<sup>es</sup> de picoseconde
 * @param ram           pages de la mémoire vive ({@link Ram#pages}), à ne pas modifier
 * @param devices       périphériques
 */
public record ComputerState(int pc, List<Integer> registers, Optional<CpuTrap.Cause> stop, int stopValue,
                            boolean paused, long cyclesQ8, long creditQ8, long remainder, List<int[]> ram,
                            Peripherals.State devices) {

    public ComputerState {
        registers = List.copyOf(registers);
        ram = List.copyOf(ram);
        if (registers.size() != Rv32Core.REGISTER_COUNT || cyclesQ8 < 0) {
            throw new IllegalArgumentException("État de processeur impossible");
        }
    }
}
