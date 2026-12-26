package eu.teovidal.siliciumcraft.challenge;

import java.util.List;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;

/**
 * Ce qu'un joueur voit du classement d'un défi : des noms, des dates et des nombres. Ni plan ni empreinte : une
 * empreinte permettrait de vérifier une copie sans la présenter.
 *
 * @param challenge identifiant du défi
 * @param boards    un classement par grandeur, dans l'ordre du défi
 */
public record LeaderboardView(String challenge, List<Board> boards) {

    /** Lignes envoyées au client. */
    public static final int TOP = 5;

    /**
     * @param top    premières lignes ; celle du joueur est marquée
     * @param rank   rang du joueur, 0 s'il n'est pas classé
     * @param values toutes les valeurs classées, de la meilleure à la moins bonne, pour l'histogramme
     */
    public record Board(Metric metric, List<Leaderboard.Row> top, int rank, List<Double> values) {
        public Board {
            top = List.copyOf(top);
            values = List.copyOf(values);
        }
    }

    public LeaderboardView {
        boards = List.copyOf(boards);
    }

    static LeaderboardView of(Challenge challenge, Leaderboard board, UUID player) {
        return new LeaderboardView(challenge.id(), challenge.metrics().stream()
                .map(metric -> new Board(metric, board.top(metric, TOP, player), board.rank(metric, player).orElse(0),
                        board.values(metric)))
                .toList());
    }
}
