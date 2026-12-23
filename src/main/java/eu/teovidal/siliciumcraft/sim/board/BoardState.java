package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;

/** État d'une carte en service : ce qu'elle garde en mémoire quand son chunk est déchargé. */
public sealed interface BoardState {

    /** Contenu des bascules et signaux en route d'une carte logique. */
    record Logic(SimulatorState simulator) implements BoardState {
    }

    /**
     * Mémoire d'une carte analogique.
     *
     * @param values tension de chaque condensateur (V) et courant de chaque bobine (A), dans l'ordre du
     *               circuit
     * @param heats  échauffement de chaque composant qui a des limites, dans l'ordre du circuit
     */
    record Analog(List<Double> values, List<Double> heats) implements BoardState {

        public Analog {
            values = List.copyOf(values);
            heats = List.copyOf(heats);
        }
    }
}
