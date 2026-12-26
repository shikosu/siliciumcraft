package eu.teovidal.siliciumcraft.challenge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.network.LeaderboardPayload;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Demandes de classement des joueurs. Préparer une réponse demande de relire tout un classement : chacun n'en reçoit
 * qu'une tous les {@value #TICKS_BETWEEN_ANSWERS} ticks. Une demande arrivée trop tôt attend son tour, et une autre la
 * remplace : un joueur qui parcourt la liste des défis reçoit le classement de celui où il s'arrête.
 *
 * <p>Toutes les méthodes s'appellent depuis le fil du serveur.
 */
public final class LeaderboardRequests {

    /** Un quart de seconde : à peine visible à l'écran. */
    public static final int TICKS_BETWEEN_ANSWERS = 5;

    /**
     * @param nextTick tick à partir duquel ce joueur a droit à une réponse
     * @param waiting  défi demandé entre-temps ; {@code null} si rien n'attend
     */
    private record Turn(int nextTick, @Nullable Challenge waiting) {
    }

    /** Joueurs servis depuis peu ; chacun en sort de lui-même. */
    private static final Map<UUID, Turn> TURNS = new HashMap<>();

    private LeaderboardRequests() {
        // Classe utilitaire : pas d'instance.
    }

    public static void ask(ServerPlayer player, Challenge challenge) {
        Turn turn = TURNS.get(player.getUUID());
        if (turn == null) {
            TURNS.put(player.getUUID(), answer(player, challenge));
        } else {
            TURNS.put(player.getUUID(), new Turn(turn.nextTick(), challenge));
        }
    }

    private static Turn answer(ServerPlayer player, Challenge challenge) {
        PacketDistributor.sendToPlayer(player,
                new LeaderboardPayload(ChallengeRegistry.get(player.server).view(challenge, player)));
        return new Turn(player.server.getTickCount() + TICKS_BETWEEN_ANSWERS, null);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        for (var turns = TURNS.entrySet().iterator(); turns.hasNext(); ) {
            Map.Entry<UUID, Turn> entry = turns.next();
            Turn turn = entry.getValue();
            if (server.getTickCount() < turn.nextTick()) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (turn.waiting() == null || player == null) { // rien n'attend, ou le joueur est parti
                turns.remove();
            } else {
                entry.setValue(answer(player, turn.waiting()));
            }
        }
    }

    /** En solo, un autre monde repart du tick 0. */
    public static void onServerStopping(ServerStoppingEvent event) {
        TURNS.clear();
    }
}
