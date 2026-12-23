package eu.teovidal.siliciumcraft.board;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.BoardHostBlockEntity;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardScheduler;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;

/**
 * Fait avancer les cartes analogiques sur un fil à part. Un seul pas de calcul difficile peut durer
 * plus longtemps qu'un tick : sur le fil du serveur, il figerait tout le monde.
 *
 * <pre>
 *   tick n   : lire les entrées ──► lancer le calcul
 *   tick n+1 : calcul fini ? publier, puis recommencer.   Pas fini ? les cartes ralentissent.
 * </pre>
 *
 * Pendant un calcul, le fil du serveur ne touche pas aux cartes en vol.
 */
final class AnalogWorker {

    /** La moitié d'un tick, en microsecondes, pour toutes les cartes analogiques réunies. */
    private static final int BUDGET_US = 25_000;

    /** Une carte et le bloc qui la porte. */
    record Job(BoardHostBlockEntity host, Board board) {
    }

    private final BoardScheduler scheduler = new BoardScheduler();
    @Nullable
    private ExecutorService executor;
    private List<Job> flying = List.of();
    @Nullable
    private CompletableFuture<BoardStep[]> pending;

    /**
     * Publie le calcul précédent s'il est fini.
     *
     * @return vrai si un nouveau calcul peut être lancé
     */
    boolean collect() {
        if (pending == null) {
            return true;
        }
        if (!pending.isDone()) {
            return false;
        }
        List<Job> done = flying;
        BoardStep[] steps = pending.join();
        flying = List.of();
        pending = null;
        for (int i = 0; i < steps.length; i++) {
            done.get(i).host().publish(done.get(i).board(), steps[i]);
        }
        return true;
    }

    /** Lance le calcul d'un tick. À n'appeler que si {@link #collect} a rendu vrai. */
    void launch(List<Job> jobs) {
        if (jobs.isEmpty()) {
            return;
        }
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, SiliciumCraft.MODID + "-analog-boards");
                thread.setDaemon(true);
                return thread;
            });
        }
        jobs.forEach(job -> job.host().readInputs());
        flying = List.copyOf(jobs);
        List<Board> boards = new ArrayList<>();
        jobs.forEach(job -> boards.add(job.board()));
        pending = CompletableFuture.supplyAsync(() -> scheduler.tick(boards, BUDGET_US), executor)
                .exceptionally(bug -> { // une erreur de calcul ne doit pas arrêter le serveur
                    SiliciumCraft.LOGGER.error("Échec du calcul des cartes analogiques", bug);
                    return new BoardStep[0];
                });
    }

    void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        flying = List.of();
        pending = null;
    }
}
