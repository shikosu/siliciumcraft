package eu.teovidal.siliciumcraft.sim.computer;

import java.util.Objects;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;

/**
 * Puce montée sur une carte.
 *
 * @param key   identité de la puce
 * @param macro description d'une mémoire ou du processeur de référence ; vide pour une puce logique du joueur
 */
public record CardChip(ChipKey key, Optional<MacroSpec> macro) {

    public CardChip {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(macro, "macro");
    }
}
