package eu.teovidal.siliciumcraft.progression;

import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.registry.ModTriggers;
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
    /** Un verrou ou une bascule. */
    MEMORY_INVENTED,
    PART_BURNT,
    BOARD_RUNNING,
    /** Un châssis exécute un programme. */
    COMPUTER_RUNNING,
    CPU_CERTIFIED,
    /** Un châssis exécute un programme avec un processeur dessiné par un joueur. */
    OWN_CPU_RUNNING;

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
