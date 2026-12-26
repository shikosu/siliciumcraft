package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonObject;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Ce qu'une famille de montages ajoute à {@link CarteUsines} : ses cartes, ses objets, ses réglages, et la preuve que
 * chaque montage marche. Ses fiches sont dans {@code tools/carte/rangees/<nom>.json}, ses plans dans {@code plans/}.
 *
 * <p>Les positions d'un plan se lisent {@code origine.offset(x, y, z)}. Les méthodes sont appelées pour tous les
 * montages de la carte : chaque famille ne répond que pour les siens.
 */
interface FamilleDeMontages {

    /** @return le nom du fichier de rangées, sans extension */
    String nom();

    /** @return ce que montrent ses rangées, pour le panneau d'accueil */
    String titre();

    /** @return la carte nommée {@code "design"} dans un plan, ou vide si elle n'est pas de cette famille */
    default Optional<BoardDesign> carte(String nom) {
        return Optional.empty();
    }

    /** @return l'objet écrit {@code "@nom"} dans un plan, ou vide s'il n'est pas de cette famille */
    default Optional<ItemStack> objet(String nom) {
        return Optional.empty();
    }

    /** Réglages d'un bloc déjà posé et rempli, d'après les clés que la famille ajoute au plan. */
    default void regler(ServerLevel level, BlockPos at, JsonObject block) {
    }

    /** Vérification, à chaque tick à partir du 81e : les gestes que ferait le joueur. */
    default void jouer(ServerLevel level, String plan, BlockPos origine, int tick) {
    }

    /** Vérification : vrai pour un montage d'une autre famille. S'ajoute aux {@code expect} du plan. */
    default boolean reussi(ServerLevel level, String plan, BlockPos origine, int tick) {
        return true;
    }

    /** @return ce qu'il faut lire dans le journal en cas d'échec, ou un texte vide */
    default String etat(ServerLevel level, String plan, BlockPos origine) {
        return "";
    }
}
