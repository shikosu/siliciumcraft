package eu.teovidal.siliciumcraft.quest;

import java.nio.charset.StandardCharsets;

import com.google.common.hash.Hashing;

/**
 * Identifiants du livre de quêtes : 16 chiffres hexadécimaux, tirés du nom de l'objet.
 *
 * <p>La progression d'un joueur est rangée dans son monde sous ces identifiants. Tant qu'un nom ne change pas, le
 * livre peut être complété et déplacé sans que personne ne perde ses quêtes faites.
 */
public final class QuestIds {

    private QuestIds() {
        // Classe utilitaire : pas d'instance.
    }

    public static String chapter(String name) {
        return of("chapter:" + name);
    }

    /** @param name « chapitre.quête » */
    public static String quest(String name) {
        return of("quest:" + name);
    }

    public static String task(String quest, int index) {
        return of("task:" + quest + ":" + index);
    }

    public static String reward(String quest) {
        return of("reward:" + quest);
    }

    /** Le lecteur de quêtes lit un {@code long} signé : le bit de signe reste à 0. */
    public static String of(String name) {
        long hash = Hashing.sha256().hashString(name, StandardCharsets.UTF_8).asLong();
        return "%016X".formatted(hash & Long.MAX_VALUE);
    }
}
