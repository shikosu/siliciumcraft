package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.Locale;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/** Rayons de l'index des tutoriels, dans l'ordre où le joueur les découvre. */
public enum TutorialTopic {

    ENERGY(ModBlocks.HAND_CRANK_DYNAMO,
            "Electrical power", "Producing, carrying and protecting electricity",
            "Énergie électrique", "Produire, transporter et protéger le courant"),
    DESIGN(ModBlocks.ELECTRONIC_WORKBENCH,
            "Circuit design", "Drawing circuits and inventing logic gates",
            "Conception de circuits", "Dessiner des circuits et inventer des portes logiques"),
    COMPONENTS(ModBlocks.COIL_WINDER,
            "Electronic parts", "Making wire, coils, relays, tubes and transistors",
            "Composants", "Fabriquer fils, bobines, relais, tubes et transistors"),
    BOARDS(ModBlocks.PCB,
            "Circuit boards", "From the plan to a board that works in the world",
            "Cartes électroniques", "Du plan à la carte en service dans le monde"),
    INDUSTRY(ModBlocks.ROBOTIC_ARM,
            "Industry", "Conveyors and robots that make things on their own",
            "Industrie", "Convoyeurs et robots qui fabriquent à la chaîne"),
    SILICON(ModBlocks.CRYSTAL_PULLER,
            "Silicon chips", "From quartz to a tested chip",
            "Puces de silicium", "Du quartz à la puce testée"),
    COMPUTER(ModBlocks.CHASSIS,
            "Computer", "Assembling and programming a RISC-V computer",
            "Ordinateur", "Monter et programmer un ordinateur RISC-V");

    private final ItemLike icon;
    private final String english;
    private final String englishDescription;
    private final String french;
    private final String frenchDescription;

    TutorialTopic(ItemLike icon, String english, String englishDescription, String french,
                  String frenchDescription) {
        this.icon = icon;
        this.english = english;
        this.englishDescription = englishDescription;
        this.french = french;
        this.frenchDescription = frenchDescription;
    }

    /** @return l'identifiant du « tag » Ponder, nom que ce moteur donne à un rayon */
    public ResourceLocation id() {
        return ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, name().toLowerCase(Locale.ROOT));
    }

    public ItemLike icon() {
        return icon;
    }

    public String title(boolean inFrench) {
        return inFrench ? french : english;
    }

    public String description(boolean inFrench) {
        return inFrench ? frenchDescription : englishDescription;
    }
}
