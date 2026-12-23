package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;

/**
 * Composant dont une grandeur lente, mécanique ou thermique, évolue en dehors du système
 * électrique : l'armature d'un relais, la température d'un filament. Pendant un pas, cette grandeur
 * est figée du point de vue de la matrice ; le composant la fait avancer autour des deux étapes de
 * {@link AdaptiveSolver}.
 *
 * <p>Comme les autres composants, il reste immuable : chaque méthode renvoie un nouveau record. Pour
 * un pas de durée h, avec d la part de la première étape, l'ordre prévu est :
 *
 * <pre>
 *   begin() → drift(d·h) → étape 1 → drift(h − d·h) → étape 2 → advance(…) → finish(début, h)
 * </pre>
 *
 * <p><b>État actuel :</b> {@link AdaptiveSolver} n'appelle pas encore ces méthodes, et les trois
 * composants ne bougent pas : ils gardent l'état donné à la construction.
 */
public sealed interface EvolvingComponent extends Component permits Relay, Triode, VacuumDiode {

    /** @return le composant au début d'un pas : ce qui a changé au pas précédent prend effet */
    EvolvingComponent begin();

    /** @return le composant après {@code durationS} secondes d'évolution */
    EvolvingComponent drift(double durationS);

    /** @return le délai avant le prochain évènement, en secondes ; +inf au repos */
    double nextEventS();

    /**
     * @param start le composant au début du pas
     * @param stepS durée du pas, en secondes
     * @return la durée avec laquelle refaire le pas, ou {@code stepS} s'il n'y a rien à refaire
     */
    double redoS(EvolvingComponent start, double stepS);

    /** @return le composant à la fin d'un pas accepté, commencé à {@code start} */
    EvolvingComponent finish(EvolvingComponent start, double stepS);

    /** @return la variation pendant le pas, pour savoir si le circuit dort ; +inf en plein mouvement */
    double change(EvolvingComponent start);

    /** @return le composant alimenté sous cette tension de filament, en volts (sans effet sur un relais) */
    EvolvingComponent powered(double heaterV);

    /** @return l'état à sauvegarder, de longueur fixe pour un type donné */
    List<Double> memory();

    /**
     * @param values état rendu par {@link #memory}
     * @return le composant dans cet état
     * @throws IllegalArgumentException si ces valeurs ne sont pas un état de ce composant
     */
    EvolvingComponent withMemory(List<Double> values);
}
