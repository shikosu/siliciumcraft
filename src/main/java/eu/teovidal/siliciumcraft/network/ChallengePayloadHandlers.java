package eu.teovidal.siliciumcraft.network;

import java.util.Optional;

import eu.teovidal.siliciumcraft.challenge.ChallengeRegistry;
import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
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
            leaderboard(player, payload).ifPresent(answer -> PacketDistributor.sendToPlayer(player, answer));
        }
    }

    /** @return le classement demandé ; vide si le paquet est ignoré */
    public static Optional<LeaderboardPayload> leaderboard(ServerPlayer player, RequestLeaderboardPayload payload) {
        return ChallengeCatalog.find(payload.challenge()).filter(challenge -> mayUse(player, payload.pos()))
                .map(challenge -> new LeaderboardPayload(
                        ChallengeRegistry.get(player.server).view(challenge, player)));
    }

    private static boolean mayUse(ServerPlayer player, BlockPos pos) {
        // Le chunk d'abord : lire un bloc d'un chunk absent le ferait charger.
        return player.isAlive() && !player.isSpectator() && player.canInteractWithBlock(pos, REACH_MARGIN)
                && player.serverLevel().isLoaded(pos)
                && player.serverLevel().getBlockState(pos).is(ModBlocks.CHALLENGE_BENCH);
    }
}
