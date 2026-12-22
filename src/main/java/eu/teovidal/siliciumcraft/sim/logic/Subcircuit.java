package eu.teovidal.siliciumcraft.sim.logic;

import java.util.Map;
import java.util.Objects;

/**
 * Sous-circuit placé dans un circuit : une boîte à broches qui désigne un autre
 * circuit <b>par son nom</b> (comme une instanciation de composant en VHDL, où
 * {@code connections} joue le rôle du {@code port map}).
 *
 * @param name        nom de l'instance, unique dans le circuit parent (par ex. {@code fa0})
 * @param circuitName nom du circuit instancié (par ex. {@code full_adder})
 * @param connections nom du port du sous-circuit → fil du circuit parent
 */
public record Subcircuit(String name, String circuitName, Map<String, Wire> connections) {

    public Subcircuit {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(circuitName, "circuitName");
        connections = Map.copyOf(connections);
    }
}
