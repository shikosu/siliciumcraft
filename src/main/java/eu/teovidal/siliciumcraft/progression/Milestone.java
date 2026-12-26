package eu.teovidal.siliciumcraft.progression;

import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModTriggers;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;

/**
 * Moments de la progression qu'aucun item ne prouve : une lampe s'allume, une porte est validée…
 * Ils font avancer les progrès du joueur (voir {@link MilestoneTrigger}).
 */
public enum Milestone implements StringRepresentable {
    LAMP_LIT,
    RELAY_CLICKED,
    TUBES_WARM,
    GATE_INVENTED,
    /** La porte dont on fait toutes les autres. */
    NAND_INVENTED,
    /** Un verrou ou une bascule. */
    MEMORY_INVENTED,
    PART_BURNT,
    BOARD_RUNNING,
    /** Un châssis exécute un programme. */
    COMPUTER_RUNNING,
    /** Les inventions du joueur lui ouvrent le plan du processeur de référence. */
    REFERENCE_CPU,
    CPU_CERTIFIED,
    /** Un châssis exécute un programme avec un processeur dessiné par un joueur. */
    OWN_CPU_RUNNING,
    /** Le banc audio accepte un module. */
    MODULE_INVENTED,
    /** Un rack alimenté joue un module relié à sa sortie, sur un haut-parleur au moins. */
    RACK_PLAYING,
    /** Ce rack joue, et le bus ouvre une porte de façade reliée par un cordon. */
    SEQUENCER_PLAYING,
    /** Le banc de défis accepte un plan. */
    CHALLENGE_PASSED,
    /** Un plan mesure mieux que celui de référence, sur une grandeur au moins. */
    REFERENCE_BEATEN,
    ALL_CHALLENGES;

    public static final Codec<Milestone> CODEC = StringRepresentable.fromEnum(Milestone::values);

    /** Un bloc n'a pas de propriétaire : sont récompensés les joueurs assez proches pour l'avoir vu, en blocs. */
    private static final double WITNESS_RADIUS = 32.0;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Ce joueur a franchi cette étape. Sans effet s'il l'avait déjà fait. */
    public void reachedBy(ServerPlayer player) {
        ModTriggers.MILESTONE.get().trigger(player, this);
    }

    /**
     * Retrouve les étapes des portes que ce joueur a déjà inventées : une mise à jour du mod peut en ajouter dans un
     * monde commencé. Celles apprises d'une fiche ne comptent pas.
     */
    public static void recallInventions(ServerPlayer player) {
        String name = player.getGameProfile().getName();
        player.getData(ModAttachments.INVENTIONS).list().stream()
                .filter(invention -> invention.inventor().equals(name))
                .forEach(invention -> gateInvented(player, invention.result().type()));
    }

    /** Ce joueur a inventé une porte de ce type, déjà rangée dans ses inventions. */
    public static void gateInvented(ServerPlayer player, GateType type) {
        GATE_INVENTED.reachedBy(player);
        if (type == GateType.NAND) {
            NAND_INVENTED.reachedBy(player);
        }
        if (type.isMemory()) {
            MEMORY_INVENTED.reachedBy(player);
        }
        if (MacroPlans.opensReferenceCpu(player)) {
            REFERENCE_CPU.reachedBy(player);
        }
    }

    /** Un bloc a franchi cette étape. Sans effet côté client. */
    public void reachedAt(Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            // Copie : un progrès peut avoir pour récompense une fonction qui touche à la liste des joueurs.
            for (ServerPlayer player : List.copyOf(serverLevel.players())) {
                if (!player.isSpectator() && player.position().closerThan(pos.getCenter(), WITNESS_RADIUS)) {
                    reachedBy(player);
                }
            }
        }
    }
}
