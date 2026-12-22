package eu.teovidal.siliciumcraft.sim.board;

import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;

/** État d'une carte en service : ce qu'elle garde en mémoire quand son chunk est déchargé. */
public sealed interface BoardState {

    /** Contenu des bascules et signaux en route d'une carte logique. */
    record Logic(SimulatorState simulator) implements BoardState {
    }
}
