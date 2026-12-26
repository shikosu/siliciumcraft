package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.world.level.ItemLike;

/**
 * Un tutoriel animé.
 *
 * @param id       identifiant : nom du décor et préfixe des clés de traduction
 * @param topic    rayon de l'index où ses sujets sont rangés
 * @param english  titre anglais
 * @param french   titre français
 * @param stage    décor de départ
 * @param subjects blocs ou items qui ouvrent ce tutoriel
 * @param script   mise en scène
 */
public record Tutorial(String id, TutorialTopic topic, String english, String french, Stage stage,
                       List<? extends ItemLike> subjects, Consumer<Director> script) {
}
