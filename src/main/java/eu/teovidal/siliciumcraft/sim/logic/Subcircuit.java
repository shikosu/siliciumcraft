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
 * @param scale       ce que gagnent ses portes à être gravées ; {@link GateScale#NONE} pour des transistors
 *                    discrets
 */
public record Subcircuit(String name, String circuitName, Map<String, Wire> connections, GateScale scale) {

    public Subcircuit {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(circuitName, "circuitName");
        Objects.requireNonNull(scale, "scale");
        connections = Map.copyOf(connections);
    }

    public Subcircuit(String name, String circuitName, Map<String, Wire> connections) {
        this(name, circuitName, connections, GateScale.NONE);
    }
}
