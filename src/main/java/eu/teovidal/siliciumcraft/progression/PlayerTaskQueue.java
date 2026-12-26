package eu.teovidal.siliciumcraft.progression;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Calculs longs demandés par les joueurs : ils tournent un par un sur un fil à part, et leur
 * résultat revient sur le fil du serveur. Un seul calcul en cours ou en attente par joueur.
 *
 * <p>Toutes les méthodes s'appellent depuis le fil du serveur. Le calcul ne doit recevoir que des
 * données de {@code sim} ou des records immuables : jamais le monde ni le joueur.
 */
public final class PlayerTaskQueue {

    public enum Submission {
        STARTED,
        /** Ce joueur a déjà un calcul en cours. */
        BUSY,
        /** La file est pleine. */
        FULL
    }

    private final String threadName;
    /** Calculs en attente, en plus de celui qui tourne. */
    private final int capacity;
    private final Map<UUID, FutureTask<Void>> pending = new HashMap<>();

    /** Créé au premier calcul, détruit à l'arrêt du serveur. */
    @Nullable
    private ThreadPoolExecutor executor;

    public PlayerTaskQueue(String threadName, int capacity) {
        this.threadName = threadName;
        this.capacity = capacity;
    }

    public boolean isBusy(ServerPlayer player) {
        return pending.containsKey(player.getUUID());
    }

    /**
     * @param work sur le fil de calcul
     * @param done sur le fil du serveur, si le joueur est encore là ; reçoit {@code null} si le
     *             calcul a échoué
     */
    public <R> Submission submit(ServerPlayer player, Supplier<R> work, BiConsumer<ServerPlayer, R> done) {
        if (isBusy(player)) {
            return Submission.BUSY;
        }
        MinecraftServer server = player.server;
        UUID playerId = player.getUUID();
        @SuppressWarnings("unchecked")
        FutureTask<Void>[] self = new FutureTask[1];
        self[0] = new FutureTask<>(() -> {
            R result = null;
            try {
                result = work.get();
            } catch (CancellationException stopped) {
                return; // le serveur ferme : personne n'attend plus la réponse
            } catch (Throwable bug) { // même une Error : sinon le joueur resterait « occupé »
                SiliciumCraft.LOGGER.error("Échec d'un calcul du fil {}", threadName, bug);
            }
            R outcome = result;
            server.execute(() -> {
                // Serveur arrêté : execute() lancerait ce code sur le fil de calcul, on abandonne.
                if (!server.isSameThread()) {
                    return;
                }
                ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                // Plus de calcul attendu : le joueur s'est déconnecté entre-temps.
                if (pending.remove(playerId, self[0]) && current != null) {
                    done.accept(current, outcome);
                }
            });
        }, null);
        if (executor == null) {
            executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(capacity), runnable -> {
                        Thread thread = new Thread(runnable, threadName);
                        thread.setDaemon(true); // un calcul en cours ne retarde pas la fermeture du jeu
                        return thread;
                    });
        }
        try {
            executor.execute(self[0]);
        } catch (RejectedExecutionException full) {
            return Submission.FULL;
        }
        pending.put(playerId, self[0]);
        return Submission.STARTED;
    }

    /** Joueur parti : son calcul est retiré de la file, ou interrompu pour laisser la place au suivant. */
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        FutureTask<Void> task = pending.remove(event.getEntity().getUUID());
        if (task != null && executor != null) {
            executor.remove(task);
            task.cancel(true);
        }
    }

    public void onServerStopping(ServerStoppingEvent event) {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        pending.clear();
    }
}
