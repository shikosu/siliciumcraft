package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;

/**
 * Ordinateur, vu par le terminal accolé. L'ordinateur est calculé sur un autre fil : ce qu'on lui envoie
 * attend le prochain calcul, et ce qu'on lit est le dernier état publié.
 */
public interface SerialHost {

    /** Envoie des octets tapés au clavier ; ceux qui ne tiennent pas dans la file sont perdus. */
    void type(byte[] keys);

    void control(Computer.Control control);

    /** @return son débogueur ; vide s'il n'en a pas */
    default Optional<HostDebugger> debugger() {
        return Optional.empty();
    }

    /** @return ce que fait l'ordinateur ; {@link #monitor} garde son dernier état même sans courant */
    ChassisStatus status();

    /** @return le dernier état publié ; vide si l'ordinateur ne peut pas fonctionner (carte absente…) */
    Optional<Monitor> monitor();

    /** @return durée simulée / durée demandée pendant la dernière seconde, de 0 à 1 */
    double speed();

    /** @return puissance moyenne, en watts */
    double powerW();
}
