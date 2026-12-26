package eu.teovidal.siliciumcraft.challenge;

import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome.NotStarted;
import eu.teovidal.siliciumcraft.network.ChallengeResultPayload;
import eu.teovidal.siliciumcraft.network.LeaderboardPayload;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.progression.PlayerTaskQueue;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeBench;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeVerdict;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Essais du banc de défis. Le serveur relit le plan dans l'inventaire du joueur et refait tout le calcul sur un fil à
 * part, un joueur après l'autre ; la réponse et le classement reviennent sur le fil du serveur.
 *
 * <p>Toutes les méthodes s'appellent depuis le fil du serveur.
 */
public final class ChallengeService {

    /** Essais en attente, en plus de celui qui tourne. */
    private static final int QUEUE_CAPACITY = 16;

    /** Séparée de celle du banc d'invention : un défi ne fait pas attendre une invention. */
    public static final PlayerTaskQueue QUEUE = new PlayerTaskQueue("SiliciumCraft-defis", QUEUE_CAPACITY);

    private ChallengeService() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return vrai si cet objet est un plan du genre demandé par ce défi */
    public static boolean accepts(Challenge challenge, ItemStack stack) {
        return stack.is(challenge.isLogic() ? ModItems.LOGIC_PLAN : ModItems.SCHEMATIC_PLAN);
    }

    /** Présente le plan rangé à cet emplacement de l'inventaire. */
    public static void submit(ServerPlayer player, Challenge challenge, int slot) {
        ItemStack stack = player.getInventory().getItem(slot);
        if (!accepts(challenge, stack)) {
            refuse(player, challenge, NotStarted.Reason.NO_PLAN);
            return;
        }
        // Le plan est immuable : le fil de calcul en garde une photo, quoi que devienne l'objet.
        switch (QUEUE.submit(player, trial(player, challenge, stack),
                (current, verdict) -> finish(current, challenge, verdict))) {
            case STARTED -> { }
            case BUSY -> refuse(player, challenge, NotStarted.Reason.BUSY);
            case FULL -> refuse(player, challenge, NotStarted.Reason.QUEUE_FULL);
        }
    }

    private static Supplier<ChallengeVerdict> trial(ServerPlayer player, Challenge challenge, ItemStack stack) {
        if (challenge.isLogic()) {
            LogicDesign design = stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY);
            long seed = player.serverLevel().getRandom().nextLong();
            return () -> ChallengeBench.run(challenge, design, seed);
        }
        SchematicDesign design = stack.getOrDefault(ModDataComponents.SCHEMATIC, SchematicDesign.EMPTY);
        return () -> ChallengeBench.run(challenge, design);
    }

    private static void finish(ServerPlayer player, Challenge challenge, ChallengeVerdict verdict) {
        answer(player, challenge, switch (verdict) {
            case null -> new ChallengeOutcome.Crashed();
            case ChallengeVerdict.Failed failed -> new ChallengeOutcome.Failed(failed.failure());
            case ChallengeVerdict.Passed passed -> reward(player, challenge, passed);
        });
        if (verdict instanceof ChallengeVerdict.Passed) {
            PacketDistributor.sendToPlayer(player,
                    new LeaderboardPayload(ChallengeRegistry.get(player.server).view(challenge, player)));
        }
    }

    /** Range une réussite dans le carnet du joueur et au classement. L'expérience ne se gagne qu'une fois par défi. */
    private static ChallengeOutcome reward(ServerPlayer player, Challenge challenge, ChallengeVerdict.Passed passed) {
        PlayerChallenges progress = player.getData(ModAttachments.CHALLENGES);
        Measures before = progress.best(challenge);
        int experience = progress.hasPassed(challenge) ? 0 : challenge.experience();
        progress = progress.with(challenge, passed.measures());
        player.setData(ModAttachments.CHALLENGES, progress);
        if (experience > 0) {
            player.setData(ModAttachments.CHALLENGE_EXPERIENCE_OWED,
                    player.getData(ModAttachments.CHALLENGE_EXPERIENCE_OWED) + experience);
            payExperience(player);
        }

        Milestone.CHALLENGE_PASSED.reachedBy(player);
        if (passed.measures().beats(challenge.reference())) {
            Milestone.REFERENCE_BEATEN.reachedBy(player);
        }
        if (progress.hasPassedAll()) {
            Milestone.ALL_CHALLENGES.reachedBy(player);
        }
        boolean copied = ChallengeRegistry.get(player.server)
                .submit(challenge, player, passed.measures(), passed.signature()).copied();
        return new ChallengeOutcome.Passed(passed.measures(), before, copied, experience);
    }

    /**
     * Verse au joueur l'expérience qui lui est due, s'il est en vie. L'essai dure quelques secondes : s'il est mort
     * entre-temps, elle tomberait avec son corps, et ce défi n'en donne qu'une fois.
     */
    private static void payExperience(Player player) {
        int owed = player.getExistingData(ModAttachments.CHALLENGE_EXPERIENCE_OWED).orElse(0);
        if (owed > 0 && player.isAlive()) {
            player.removeData(ModAttachments.CHALLENGE_EXPERIENCE_OWED);
            player.giveExperiencePoints(owed);
        }
    }

    /** Un joueur mort qui se déconnecte revient mort : il passe toujours par ici. */
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        payExperience(event.getEntity());
    }

    private static void refuse(ServerPlayer player, Challenge challenge, NotStarted.Reason reason) {
        answer(player, challenge, new NotStarted(reason));
    }

    private static void answer(ServerPlayer player, Challenge challenge, ChallengeOutcome outcome) {
        PacketDistributor.sendToPlayer(player, new ChallengeResultPayload(challenge.id(), outcome,
                player.getData(ModAttachments.CHALLENGES)));
    }
}
