package eu.teovidal.siliciumcraft.sim.logic;

import java.util.Objects;

/**
 * Fil d'un circuit logique (1 bit), l'équivalent d'un {@code signal} en VHDL.
 * Un bus de N bits est représenté par N fils.
 *
 * @param index indice du fil dans son circuit (0, 1, 2…)
 * @param name  nom du fil, unique dans son circuit
 */
public record Wire(int index, String name) {

    public Wire {
        if (index < 0) {
            throw new IllegalArgumentException("Indice de fil négatif : " + index);
        }
        Objects.requireNonNull(name, "name");
    }
}
