package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

/**
 * Partage le budget d'un tick entre toutes les cartes. Chacune a droit à la même part de ce qui
 * reste : une carte au repos laisse la sienne aux suivantes, et une carte qui oscille ne peut pas
 * affamer les autres. La première servie change à chaque tick.
 */
public final class BoardScheduler {

    private int turn;

    /**
     * Fait avancer toutes les cartes d'un tick.
     *
     * @param budget budget total, en événements
     * @return le travail de chaque carte, dans l'ordre de la liste
     */
    public BoardStep[] tick(List<? extends Board> boards, int budget) {
        int count = boards.size();
        BoardStep[] steps = new BoardStep[count];
        int remaining = budget;
        for (int served = 0; served < count; served++) {
            int index = Math.floorMod(turn + served, count);
            try {
                steps[index] = boards.get(index).tick(Math.max(1, remaining / (count - served)));
            } catch (RuntimeException failure) { // une carte en panne n'arrête pas les autres
                steps[index] = BoardStep.failed(failure);
            }
            remaining -= steps[index].spent();
        }
        turn = count == 0 ? 0 : (turn + 1) % count;
        return steps;
    }
}
