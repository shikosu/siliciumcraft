package eu.teovidal.siliciumcraft.network;

import java.util.Optional;

import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.challenge.LeaderboardRequests;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception, côté serveur, des paquets du banc de défis. */
public final class ChallengePayloadHandlers {

    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    private static final double REACH_MARGIN = 4.0;

    private ChallengePayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void submit(SubmitChallengePayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            submit(player, payload);
        }
    }

    /** @return faux si le paquet est ignoré : banc hors de portée, défi ou emplacement inconnu */
    public static boolean submit(ServerPlayer player, SubmitChallengePayload payload) {
        Optional<Challenge> challenge = ChallengeCatalog.find(payload.challenge());
        if (challenge.isEmpty() || !mayUse(player, payload.pos()) || payload.slot() < 0
                || payload.slot() >= player.getInventory().getContainerSize()) {
            return false;
        }
        ChallengeService.submit(player, challenge.get(), payload.slot());
        return true;
    }

    static void leaderboard(RequestLeaderboardPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            leaderboard(player, payload);
        }
    }

    /** @return faux si le paquet est ignoré : banc hors de portée ou défi inconnu */
    public static boolean leaderboard(ServerPlayer player, RequestLeaderboardPayload payload) {
        Optional<Challenge> challenge = ChallengeCatalog.find(payload.challenge());
        if (challenge.isEmpty() || !mayUse(player, payload.pos())) {
            return false;
        }
        LeaderboardRequests.ask(player, challenge.get());
        return true;
    }

    private static boolean mayUse(ServerPlayer player, BlockPos pos) {
        // Le chunk d'abord : lire un bloc d'un chunk absent le ferait charger.
        return player.isAlive() && !player.isSpectator() && player.canInteractWithBlock(pos, REACH_MARGIN)
                && player.serverLevel().isLoaded(pos)
                && player.serverLevel().getBlockState(pos).is(ModBlocks.CHALLENGE_BENCH);
    }
}
