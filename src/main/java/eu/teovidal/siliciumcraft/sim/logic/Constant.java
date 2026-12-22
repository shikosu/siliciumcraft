package eu.teovidal.siliciumcraft.sim.logic;

import java.util.Objects;

/**
 * Constante de l'éditeur : impose 0 ou 1 en permanence sur un fil.
 *
 * @param wire  fil piloté
 * @param value {@link Signal#LOW} ou {@link Signal#HIGH}
 */
public record Constant(Wire wire, Signal value) {

    public Constant {
        Objects.requireNonNull(wire, "wire");
        if (!value.isDefined()) {
            throw new IllegalArgumentException("Une constante vaut 0 ou 1, pas " + value);
        }
    }
}
