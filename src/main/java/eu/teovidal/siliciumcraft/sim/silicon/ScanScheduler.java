package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.ArrayDeque;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * File des balayages en cours, servis à tour de rôle sur un budget de cases commun.
 *
 * @param <T> celui qui a demandé le balayage
 */
public final class ScanScheduler<T> {

    /** Part maximale d'un balayage avant de passer au suivant, en cases. */
    private static final int SLICE = 64;

    private record Job<T>(T owner, RoomScanner scanner, RoomScanner.Probe probe) {
    }

    private final ArrayDeque<Job<T>> queue = new ArrayDeque<>();

    public void add(T owner, RoomScanner.Pos start, RoomScanner.Probe probe) {
        queue.add(new Job<>(owner, new RoomScanner(start), probe));
    }

    public void removeIf(Predicate<T> owner) {
        queue.removeIf(job -> owner.test(job.owner()));
    }

    public int size() {
        return queue.size();
    }

    /**
     * Lit au plus {@code budget} cases au total ; {@code done} reçoit chaque balayage terminé.
     *
     * @return le nombre de cases lues
     */
    public int tick(int budget, BiConsumer<T, RoomScanner> done) {
        int left = budget;
        while (left > 0 && !queue.isEmpty()) {
            Job<T> job = queue.poll();
            left -= job.scanner().advance(job.probe(), Math.min(SLICE, left));
            if (job.scanner().result() == RoomScanner.Result.SCANNING) {
                queue.add(job);
            } else {
                done.accept(job.owner(), job.scanner());
            }
        }
        return budget - left;
    }
}
