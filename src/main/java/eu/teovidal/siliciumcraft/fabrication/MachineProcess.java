package eu.teovidal.siliciumcraft.fabrication;

/**
 * Ce que fait une machine de fabrication. Une fonction sans mémoire, appelée à chaque tick de travail :
 * tout ce qui dure (contenu, avancement) est dans la machine.
 */
@FunctionalInterface
public interface MachineProcess {

    /** @return ce que la machine peut faire avec son contenu actuel */
    Attempt attempt(MachineView machine);
}
