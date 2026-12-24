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
 * Fait avancer un groupe de cartes sur un fil à part : les cartes analogiques, dont un seul pas de calcul
 * peut durer plus longtemps qu'un tick, et les ordinateurs, dont les programmes prendraient au jeu une
 * bonne part de son temps.
 *
 * <pre>
 *   tick n   : lire les entrées ──► lancer le calcul
 *   tick n+1 : calcul fini ? publier, puis recommencer.   Pas fini ? les cartes ralentissent.
 * </pre>
 *
 * Pendant un calcul, le fil du serveur ne touche pas aux cartes en vol.
 */
final class BackgroundBoards {

    /** Une carte et le bloc qui la porte. */
    record Job(BoardHostBlockEntity host, Board board) {
    }

    private final String threadName;
    private final BoardScheduler scheduler = new BoardScheduler();
    @Nullable
    private ExecutorService executor;
    private List<Job> flying = List.of();
    @Nullable
    private CompletableFuture<BoardStep[]> pending;

    /** Coûts très inégaux d'une carte à l'autre : les moins gourmandes passent d'abord. */
    private final boolean leanestFirst;

    /**
     * @param name         nom du groupe, qui sera celui du fil
     * @param leanestFirst voir {@link BoardScheduler#tickLeanestFirst}
     */
    BackgroundBoards(String name, boolean leanestFirst) {
        threadName = SiliciumCraft.MODID + "-" + name;
        this.leanestFirst = leanestFirst;
    }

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

    /**
     * Lance le calcul d'un tick. À n'appeler que si {@link #collect} a rendu vrai.
     *
     * @param budget travail partagé par tout le groupe, dans l'unité de ses cartes
     */
    void launch(List<Job> jobs, int budget) {
        if (jobs.isEmpty()) {
            return;
        }
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, threadName);
                thread.setDaemon(true);
                return thread;
            });
        }
        jobs.forEach(job -> job.host().readInputs());
        flying = List.copyOf(jobs);
        List<Board> boards = new ArrayList<>();
        jobs.forEach(job -> boards.add(job.board()));
        pending = CompletableFuture.supplyAsync(() -> leanestFirst ? scheduler.tickLeanestFirst(boards, budget)
                        : scheduler.tick(boards, budget), executor)
                .exceptionally(bug -> { // une erreur de calcul ne doit pas arrêter le serveur
                    SiliciumCraft.LOGGER.error("Échec du calcul sur le fil {}", threadName, bug);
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
