package eu.teovidal.siliciumcraft.sim.logic;

import java.util.Objects;

/**
 * Broche d'un circuit logique : un nom visible de l'extérieur, relié à un fil
 * interne. Le sens (entrée ou sortie) est donné par la liste qui contient le port.
 *
 * @param name nom du port, unique dans son circuit
 * @param wire fil interne relié au port
 */
public record Port(String name, Wire wire) {

    public Port {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(wire, "wire");
    }
}
