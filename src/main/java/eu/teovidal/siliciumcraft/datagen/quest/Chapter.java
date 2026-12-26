package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import net.minecraft.world.level.ItemLike;

/**
 * Un chapitre du livre.
 *
 * @param name  nom interne, préfixe de ses quêtes et nom de son fichier
 * @param group groupe où il est rangé dans la liste de gauche
 */
record Chapter(String name, Group group, ItemLike icon, Words title, Words subtitle, List<Quest> quests) {

    /** Les groupes, dans l'ordre de la liste. */
    enum Group {
        /** La carte d'ensemble, en tête et hors de tout groupe. */
        NONE("", ""),
        ERAS("The Six Eras", "Les six ères"),
        /** Les branches facultatives. */
        SIDE("On the Side", "À côté"),
        SERIES("Mass Production", "Produire en série");

        private final Words title;

        Group(String english, String french) {
            this.title = new Words(english, french);
        }

        Words title() {
            return title;
        }
    }
}
