package eu.teovidal.siliciumcraft.sim.logic;

import java.util.List;

/**
 * État d'un {@link EventSimulator}, à sauvegarder puis à reprendre. Les dates sont relatives à
 * celle de la photo. Les valeurs des fils n'y sont pas : elles se déduisent des sources.
 *
 * @param sources        valeur de chaque sortie de porte, puis de chaque port d'entrée
 * @param targets        dernière valeur calculée de chaque porte (mémoire des verrous et bascules)
 * @param previousClocks horloge vue par chaque bascule à sa dernière évaluation
 * @param changes        changements prévus, dans l'ordre où ils doivent arriver
 */
public record SimulatorState(List<Signal> sources, List<Signal> targets, List<Signal> previousClocks,
                             List<Change> changes) {

    /**
     * Changement prévu d'une source.
     *
     * @param delayPs délai restant, en picosecondes
     * @param source  indice de la source : les portes, puis les ports d'entrée
     * @param value   nouvelle valeur
     */
    public record Change(long delayPs, int source, Signal value) {
    }

    public SimulatorState {
        sources = List.copyOf(sources);
        targets = List.copyOf(targets);
        previousClocks = List.copyOf(previousClocks);
        changes = List.copyOf(changes);
    }
}
