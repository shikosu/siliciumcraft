package eu.teovidal.siliciumcraft.sim.logic;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Défaut de conception qui n'empêche pas la simulation, mais que l'éditeur doit
 * montrer au joueur.
 *
 * <p>L'interface est {@code sealed} : un {@code switch} à motifs peut traiter tous
 * les cas, par exemple pour traduire le message ou surligner les portes en cause.
 */
public sealed interface DesignWarning {

    /** @return description en français */
    String message();

    /**
     * Boucle de portes sans élément mémoire : la sortie dépend d'elle-même. Elle
     * oscille (oscillateur en anneau) ou se comporte comme une mémoire non déclarée.
     *
     * @param gates portes de la boucle, dans le sens du signal ; la dernière pilote la première
     */
    record CombinationalLoop(List<Gate> gates) implements DesignWarning {

        public CombinationalLoop {
            gates = List.copyOf(gates);
        }

        @Override
        public String message() {
            return "Boucle combinatoire : " + gates.stream().map(Gate::name)
                    .collect(Collectors.joining(" → ")) + " → " + gates.get(0).name();
        }
    }

    /**
     * Sortie qui pilote plus d'entrées que sa sortance ne le permet : les niveaux de
     * tension ne seraient plus garantis.
     *
     * @param gate porte surchargée
     * @param load nombre d'entrées de portes reliées à sa sortie
     */
    record FanOutExceeded(Gate gate, int load) implements DesignWarning {

        @Override
        public String message() {
            return "Sortance dépassée : « " + gate.name() + " » pilote " + load
                    + " entrées pour " + gate.specs().fanOut() + " au maximum";
        }
    }
}
