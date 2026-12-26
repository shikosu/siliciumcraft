package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

/**
 * Cahier des charges d'un circuit logique.
 *
 * @param ports     ports imposés, entrées d'abord ; l'horloge d'un circuit séquentiel s'appelle {@link #CLOCK}
 * @param behaviour comportement attendu
 */
public record LogicSpec(List<ChallengePort> ports, Behaviour behaviour) implements ChallengeSpec {

    public static final String CLOCK = "CLK";

    public LogicSpec {
        ports = List.copyOf(ports);
    }

    /** Ce que le circuit doit calculer. */
    public sealed interface Behaviour {
    }

    /**
     * Circuit sans mémoire : une fonction des entrées. Le banc essaie <b>toutes</b> les combinaisons
     * demandées ; comme le circuit n'a ni mémoire ni boucle, c'est une preuve.
     */
    public record Combinational(Function function) implements Behaviour {
    }

    /**
     * Circuit synchrone sur {@link #CLOCK}.
     *
     * @param judge  juge neuf pour une graine donnée : la même graine donne le même essai
     * @param cycles nombre de cycles de l'essai
     */
    public record Sequential(LongFunction<Judge> judge, int cycles) implements Behaviour {
    }

    /** Fonction combinatoire. */
    @FunctionalInterface
    public interface Function {

        /**
         * @param inputs valeur de chaque entrée, dans l'ordre des ports
         * @return valeur de chaque sortie, ou {@code null} si le défi ne dit rien de cette combinaison
         */
        int[] apply(int[] inputs);
    }

    /**
     * Arbitre d'un circuit séquentiel : il joue les entrées, et sait ce que le circuit devrait en faire. Les
     * deux méthodes s'appellent chacune une fois par cycle ; {@link #nextInputs} a un cycle d'avance, car les
     * entrées d'un front sont appliquées juste après le front précédent.
     */
    public interface Judge {

        /**
         * @return valeur de chaque entrée sauf l'horloge, dans l'ordre des ports. Au premier appel, elles
         *         remettent le circuit à zéro.
         */
        int[] nextInputs();

        /**
         * @param inputs  entrées présentes au front
         * @param outputs sorties lues à la fin du cycle qui suit ce front, dans l'ordre des ports ;
         *                négatives si elles ne sont pas définies, donc différentes de toute valeur attendue
         * @return les sorties attendues si celles-ci sont fausses ({@link ChallengePort#FREE} pour celles qui
         *         sont libres) ; vide si tout va bien
         */
        Optional<int[]> judge(int[] inputs, int[] outputs);
    }
}
