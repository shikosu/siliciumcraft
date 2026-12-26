package eu.teovidal.siliciumcraft.client;

import eu.teovidal.siliciumcraft.client.screen.ChallengeScreen;
import eu.teovidal.siliciumcraft.client.screen.ChallengeWording;
import eu.teovidal.siliciumcraft.network.ChallengeResultPayload;
import eu.teovidal.siliciumcraft.network.LeaderboardPayload;
import eu.teovidal.siliciumcraft.network.OpenChallengesPayload;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import net.minecraft.client.Minecraft;

/** Paquets du banc de défis, côté client. */
public final class ChallengeClientHandlers {

    private ChallengeClientHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    public static void open(OpenChallengesPayload payload) {
        Minecraft.getInstance().setScreen(new ChallengeScreen(payload.pos(), payload.progress()));
    }

    public static void leaderboard(LeaderboardPayload payload) {
        if (Minecraft.getInstance().screen instanceof ChallengeScreen screen) {
            screen.update(payload.view());
        }
    }

    /** Un essai peut durer plusieurs secondes : si le joueur a fermé l'écran entre-temps, il l'apprend dans le chat. */
    public static void result(ChallengeResultPayload payload) {
        ChallengeNotebook.record(payload.challenge(), payload.outcome());
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ChallengeScreen screen) {
            screen.finish(payload);
        } else if (minecraft.player != null) {
            ChallengeCatalog.find(payload.challenge()).ifPresent(challenge -> minecraft.player.displayClientMessage(
                    ChallengeWording.notice(challenge, payload.outcome()), false));
        }
    }
}
