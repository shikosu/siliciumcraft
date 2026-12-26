package eu.teovidal.siliciumcraft.sim.board;

import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Partage le budget d'un tick entre toutes les cartes. Chacune a droit à la même part de ce qui
 * reste : une carte au repos laisse la sienne aux suivantes, et une carte qui oscille ne peut pas
 * affamer les autres. La première servie change à chaque tick.
 *
 * <p>La part d'une carte au repos ne profite qu'à celles qui passent après elle. Un groupe dont les
 * coûts sont très inégaux (relais qui battent) utilise donc {@link #tickLeanestFirst}, qui les sert
 * toutes avant les gourmandes.
 */
public final class BoardScheduler {

    private int turn;
    /** Travail de chaque carte au dernier tick de {@link #tickLeanestFirst}. */
    private Map<Board, Integer> lastSpent = new IdentityHashMap<>();

    /**
     * Fait avancer toutes les cartes d'un tick.
     *
     * @param budget budget total, en événements
     * @return le travail de chaque carte, dans l'ordre de la liste
     */
    public BoardStep[] tick(List<? extends Board> boards, int budget) {
        return run(boards, rotated(boards.size()), budget);
    }

    /**
     * Comme {@link #tick}, mais les cartes qui ont le moins travaillé au tick précédent passent d'abord :
     * ce qu'elles laissent revient à celles qui en ont besoin. Chacune garde au moins sa part égale.
     */
    public BoardStep[] tickLeanestFirst(List<? extends Board> boards, int budget) {
        // Tri stable : à travail égal, la rotation décide.
        int[] order = IntStream.of(rotated(boards.size())).boxed()
                .sorted(Comparator.comparingInt(index -> lastSpent.getOrDefault(boards.get(index), 0)))
                .mapToInt(Integer::intValue).toArray();
        BoardStep[] steps = run(boards, order, budget);
        Map<Board, Integer> spent = new IdentityHashMap<>(); // neuf : les cartes disparues sont oubliées
        for (int i = 0; i < steps.length; i++) {
            spent.put(boards.get(i), steps[i].spent());
        }
        lastSpent = spent;
        return steps;
    }

    private int[] rotated(int count) {
        int first = turn;
        turn = count == 0 ? 0 : (turn + 1) % count;
        return IntStream.range(0, count).map(served -> Math.floorMod(first + served, count)).toArray();
    }

    private static BoardStep[] run(List<? extends Board> boards, int[] order, int budget) {
        int count = order.length;
        BoardStep[] steps = new BoardStep[count];
        int remaining = budget;
        for (int served = 0; served < count; served++) {
            int index = order[served];
            try {
                steps[index] = boards.get(index).tick(Math.max(1, remaining / (count - served)));
            } catch (RuntimeException failure) { // une carte en panne n'arrête pas les autres
                steps[index] = BoardStep.failed(failure);
            }
            remaining -= steps[index].spent();
        }
        return steps;
    }
}
