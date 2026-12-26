package eu.teovidal.siliciumcraft.datagen.quest;

import net.minecraft.world.level.ItemLike;

/** Ce qui valide une quête. Aucune tâche ne prend quoi que ce soit au joueur. */
sealed interface Task {

    /** Avoir eu cet objet sur soi, en ce nombre. */
    record Own(ItemLike item, int count) implements Task {
    }

    /** Avoir obtenu ce progrès du mod : une lampe allumée, une porte inventée… */
    record Achieve(String advancement) implements Task {
    }

    /** Une page à lire : le joueur la coche lui-même. */
    record Read() implements Task {
    }
}
