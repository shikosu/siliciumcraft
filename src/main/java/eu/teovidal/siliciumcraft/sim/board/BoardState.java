package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.cpu.ComputerState;
import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;

/** État d'une carte en service : ce qu'elle garde en mémoire quand son chunk est déchargé. */
public sealed interface BoardState {

    /**
     * Mémoire d'une carte logique.
     *
     * @param simulator contenu des bascules et signaux en route
     * @param quartz    phase de chaque quartz, dans l'ordre du plan
     */
    record Logic(SimulatorState simulator, List<Phase> quartz) implements BoardState {

        public Logic {
            quartz = List.copyOf(quartz);
        }
    }

    /**
     * Phase d'un quartz.
     *
     * @param high    niveau actuel
     * @param delayPs délai avant le prochain front, en picosecondes
     */
    record Phase(boolean high, long delayPs) {
    }

    /**
     * Mémoire d'une carte analogique.
     *
     * @param values état de chaque composant à mémoire (tension d'un condensateur en V, courant d'une
     *               bobine en A), dans l'ordre du circuit
     * @param heats  échauffement de chaque composant qui a des limites, dans l'ordre du circuit
     * @param memory états mécaniques et thermiques ({@code EvolvingComponent.memory()}) mis bout à bout,
     *               dans l'ordre du circuit ; vide : état initial
     */
    record Analog(List<Double> values, List<Double> heats, List<Double> memory) implements BoardState {

        public Analog {
            values = List.copyOf(values);
            heats = List.copyOf(heats);
            memory = List.copyOf(memory);
        }

        /** Sans état mécanique ni thermique. */
        public Analog(List<Double> values, List<Double> heats) {
            this(values, heats, List.of());
        }
    }

    /** Mémoire d'un ordinateur. */
    record Computer(ComputerState computer) implements BoardState {
    }
}
