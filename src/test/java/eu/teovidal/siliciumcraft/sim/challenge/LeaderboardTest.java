package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Mesures arrondies, rangs, copies et limites de taille. */
class LeaderboardTest {

    private static final UUID ADA = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID CLEO = new UUID(0, 3);

    private final Leaderboard board = new Leaderboard();

    private static Measures measures(double parts, double delayS) {
        return new Measures(Map.of(Metric.PARTS, parts, Metric.DELAY, delayS));
    }

    @Test
    @DisplayName("Mesures : trois chiffres significatifs, un plancher, et des composants exacts")
    void rounding() {
        assertEquals(4.49e-8, Metric.DELAY.round(4.4876e-8));
        assertEquals(1_246.0, Metric.PARTS.round(1_246));
        assertEquals(1.0e-4, Metric.ERROR.round(3.0e-7));
        assertEquals(1.0e-4, Metric.ERROR.round(0.0));
        assertEquals(Metric.ENERGY.round(1.28e-9), Metric.ENERGY.round(Metric.ENERGY.round(1.28e-9)));
        assertTrue(Metric.FREQUENCY.isBetter(2.0, 1.0));
        assertTrue(Metric.DELAY.isBetter(1.0, 2.0));
        assertFalse(Metric.DELAY.isBetter(1.0, 1.0));
    }

    @Test
    @DisplayName("Chaque grandeur a son record : un joueur peut en battre une sans l'autre")
    void bestOfEach() {
        Measures small = measures(40, 9.0e-8);
        Measures fast = measures(90, 3.0e-8);
        assertTrue(fast.beats(small) && small.beats(fast));
        assertFalse(small.beats(small));
        assertEquals(measures(40, 3.0e-8), small.best(fast));

        assertEquals(Set.of(Metric.PARTS, Metric.DELAY), board.submit(ADA, "Ada", small, "a", 1).improved());
        assertEquals(Set.of(Metric.DELAY), board.submit(ADA, "Ada", fast, "b", 2).improved());
        assertEquals(List.of(new Leaderboard.Row(1, "Ada", 40, 1, true)), board.top(Metric.PARTS, 5, ADA));
        assertEquals(List.of(new Leaderboard.Row(1, "Ada", 3.0e-8, 2, true)), board.top(Metric.DELAY, 5, ADA));
    }

    @Test
    @DisplayName("Égalité : même rang, le plus ancien d'abord, et le suivant est troisième")
    void ties() {
        board.submit(BOB, "Bob", measures(50, 1.0e-8), "b", 20);
        board.submit(ADA, "Ada", measures(50, 2.0e-8), "a", 10);
        board.submit(CLEO, "Cleo", measures(60, 1.5e-8), "c", 5);
        assertEquals(List.of(new Leaderboard.Row(1, "Ada", 50, 10, false), new Leaderboard.Row(1, "Bob", 50, 20, true),
                new Leaderboard.Row(3, "Cleo", 60, 5, false)), board.top(Metric.PARTS, 5, BOB));
        assertEquals(OptionalInt.of(1), board.rank(Metric.PARTS, BOB));
        assertEquals(OptionalInt.of(3), board.rank(Metric.PARTS, CLEO));
        assertEquals(OptionalInt.of(2), board.rank(Metric.DELAY, CLEO));

        // Refaire la même valeur ne rajeunit pas un record.
        assertEquals(Set.of(), board.submit(ADA, "Ada", measures(50, 2.0e-8), "a2", 99).improved());
        assertEquals(10, board.top(Metric.PARTS, 1, ADA).getFirst().dateMs());
    }

    @Test
    @DisplayName("Égalité à la limite du tableau : le joueur y est toujours, et lui seul est marqué")
    void ownRowAmongTies() {
        int shown = 5;
        for (int i = 0; i < shown + 2; i++) {
            board.submit(new UUID(1, i), "J" + i, measures(50, 1.0e-8), "s" + i, i);
        }
        board.submit(CLEO, "Cleo", measures(60, 1.0e-8), "c", 99);

        // Le sixième à égalité remplace le cinquième ; le premier est déjà là.
        assertEquals(List.of("J0", "J1", "J2", "J3", "J5"), names(shown, new UUID(1, 5)));
        assertEquals(List.of("J0", "J1", "J2", "J3", "J4"), names(shown, new UUID(1, 0)));
        for (int i : new int[] {0, 4, 6}) {
            List<Leaderboard.Row> own = board.top(Metric.PARTS, shown, new UUID(1, i)).stream()
                    .filter(Leaderboard.Row::own).toList();
            assertEquals(List.of(new Leaderboard.Row(1, "J" + i, 50, i, true)), own);
        }

        // Huitième, ou pas classé : le tableau reste celui de tout le monde, sans ligne marquée.
        for (UUID other : List.of(CLEO, BOB)) {
            assertEquals(List.of("J0", "J1", "J2", "J3", "J4"), names(shown, other));
            assertTrue(board.top(Metric.PARTS, shown, other).stream().noneMatch(Leaderboard.Row::own));
        }
    }

    private List<String> names(int count, UUID viewer) {
        return board.top(Metric.PARTS, count, viewer).stream().map(Leaderboard.Row::name).toList();
    }

    @Test
    @DisplayName("Un circuit copié n'entre pas au classement ; son auteur, lui, peut le représenter")
    void copies() {
        assertFalse(board.submit(ADA, "Ada", measures(50, 1.0e-8), "plan", 1).copied());
        assertTrue(board.submit(BOB, "Bob", measures(50, 1.0e-8), "plan", 2).copied());
        assertEquals(OptionalInt.empty(), board.rank(Metric.PARTS, BOB));
        assertFalse(board.submit(ADA, "Ada", measures(50, 1.0e-8), "plan", 3).copied());

        // Même quand son auteur a fait mieux depuis, l'ancien plan reste le sien.
        board.submit(ADA, "Ada", measures(40, 0.9e-8), "better", 4);
        assertTrue(board.submit(BOB, "Bob", measures(50, 1.0e-8), "plan", 5).copied());
    }

    @Test
    @DisplayName("Taille bornée : le moins bon part, les circuits classés restent connus")
    void bounded() {
        for (int i = 0; i < Leaderboard.MAX_PLAYERS; i++) {
            board.submit(new UUID(1, i), "J" + i, new Measures(Map.of(Metric.PARTS, 100.0 + i)), "s" + i, i);
        }
        assertEquals(Set.of(), board.submit(ADA, "Ada", new Measures(Map.of(Metric.PARTS, 9_999.0)), "bad", 1_000)
                .improved());
        assertEquals(Leaderboard.MAX_PLAYERS, board.values(Metric.PARTS).size());
        assertEquals(Set.of(Metric.PARTS), board.submit(BOB, "Bob",
                new Measures(Map.of(Metric.PARTS, 10.0)), "good", 1_001).improved());
        assertEquals(Leaderboard.MAX_PLAYERS, board.values(Metric.PARTS).size());
        assertEquals(OptionalInt.empty(), board.rank(Metric.PARTS, new UUID(1, Leaderboard.MAX_PLAYERS - 1)));

        for (int i = 0; i < 2 * Leaderboard.MAX_SIGNATURES; i++) { // cent essais sans intérêt
            board.submit(ADA, "Ada", new Measures(Map.of(Metric.PARTS, 9_999.0)), "x" + i, 2_000 + i);
        }
        assertEquals(Leaderboard.MAX_SIGNATURES, board.known().size());
        assertTrue(board.submit(CLEO, "Cleo", new Measures(Map.of(Metric.PARTS, 10.0)), "good", 9_999).copied());
    }

    @Test
    @DisplayName("Répartition : des tranches logarithmiques qui contiennent toutes les valeurs")
    void distribution() {
        Distribution spread = Distribution.of(List.of(10.0, 11.0, 100.0, 1_000.0), List.of(500.0), 3);
        assertEquals(List.of(2, 1, 1), Arrays.stream(spread.counts()).boxed().toList());
        assertEquals(2, spread.binOf(500.0));
        assertEquals(2, spread.tallest());

        Distribution single = Distribution.of(List.of(50.0), List.of(), 4);
        assertTrue(single.lowest() < 50.0 && single.highest() > 50.0);
        assertEquals(1, single.tallest());
        assertEquals(0, Distribution.of(List.of(), List.of(), 4).tallest());
    }
}
