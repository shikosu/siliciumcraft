package eu.teovidal.siliciumcraft.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Choisit les machines que l'on entend. Cent tapis identiques n'apportent rien de plus que deux, et la carte son
 * de Minecraft n'a que quelques centaines de voix pour tout le jeu.
 *
 * @param perKind voix au plus pour un même son
 * @param total   voix au plus en tout
 */
public record VoiceBudget(int perKind, int total) {

    /**
     * @param kindOf   ce qui rend deux sources semblables
     * @param distance distance au joueur, dans n'importe quelle unité
     * @return les sources retenues, de la plus proche à la plus lointaine
     */
    public <T, K> List<T> choose(List<T> sources, Function<T, K> kindOf, ToDoubleFunction<T> distance) {
        List<T> nearest = new ArrayList<>(sources);
        nearest.sort(Comparator.comparingDouble(distance));
        Map<K, Integer> used = new HashMap<>();
        List<T> chosen = new ArrayList<>();
        for (T source : nearest) {
            if (chosen.size() == total) {
                break;
            }
            if (used.merge(kindOf.apply(source), 1, Integer::sum) <= perKind) {
                chosen.add(source);
            }
        }
        return chosen;
    }
}
