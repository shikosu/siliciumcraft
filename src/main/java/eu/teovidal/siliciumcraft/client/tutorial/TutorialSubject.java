package eu.teovidal.siliciumcraft.client.tutorial;

import net.minecraft.world.level.ItemLike;

/** Écran d'un bloc qui a un tutoriel : il reçoit un bouton « ? » qui l'ouvre. */
@FunctionalInterface
public interface TutorialSubject {

    /** @return le bloc dont le bouton montre le tutoriel */
    ItemLike tutorialSubject();
}
