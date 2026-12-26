package eu.teovidal.siliciumcraft.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * Ce que le client retient du banc de défis entre deux ouvertures : le joueur lit un échec, va corriger son plan, puis
 * retrouve le même défi et le même message. Oublié à la déconnexion.
 */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
public final class ChallengeNotebook {

    private static final Map<String, ChallengeOutcome> OUTCOMES = new HashMap<>();
    private static String chosen = "";

    private ChallengeNotebook() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le dernier défi regardé, ou le premier de la liste */
    public static Challenge chosen() {
        return ChallengeCatalog.find(chosen).orElseGet(() -> ChallengeCatalog.all().iterator().next());
    }

    public static void choose(Challenge challenge) {
        chosen = challenge.id();
    }

    /** @return la réponse du dernier essai à ce défi */
    public static Optional<ChallengeOutcome> outcome(Challenge challenge) {
        return Optional.ofNullable(OUTCOMES.get(challenge.id()));
    }

    static void record(String challenge, ChallengeOutcome outcome) {
        OUTCOMES.put(challenge, outcome);
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        OUTCOMES.clear();
        chosen = "";
    }
}
