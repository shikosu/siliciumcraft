package eu.teovidal.siliciumcraft.datagen;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.client.tutorial.Director;
import eu.teovidal.siliciumcraft.client.tutorial.Tutorial;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialButton;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialTopic;
import eu.teovidal.siliciumcraft.client.tutorial.Tutorials;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.registration.PonderLocalization;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

/**
 * Textes des tutoriels. Ils sont écrits dans les scripts : on déroule chaque script à vide (sans monde) et on note
 * ce qu'il dit, sous les clés que Ponder relira.
 */
final class TutorialTexts {

    private static final String PREFIX = SiliciumCraft.MODID + ".ponder.";
    /** Au-delà, une bulle couvre la scène, en caractères. */
    private static final int MAX_LENGTH = 150;

    private TutorialTexts() {
        // Classe utilitaire : pas d'instance.
    }

    static void addTo(boolean french, BiConsumer<String, String> add) {
        add.accept(TutorialButton.TOOLTIP_KEY, french ? "Voir le tutoriel" : "Watch the tutorial");
        for (TutorialTopic topic : TutorialTopic.values()) {
            String key = PREFIX + "tag." + topic.id().getPath();
            add.accept(key, topic.title(french));
            add.accept(key + ".description", topic.description(french));
        }
        for (Tutorial tutorial : Tutorials.all()) {
            PonderScene scene = new PonderScene(null, new PonderLocalization(), SiliciumCraft.MODID,
                    TutorialTopic.ENERGY.id(), List.of(), List.of());
            Director.TextSink sink = (key, english, translation) -> {
                String text = french ? translation : english;
                if (text.length() > MAX_LENGTH) {
                    throw new IllegalStateException(tutorial.id() + " : texte trop long : " + text);
                }
                add.accept(PREFIX + tutorial.id() + "." + key, text);
            };
            new Director(tutorial, scene.builder(), scene.getSceneBuildingUtil(), sink).play();
        }
        requireOnePerBlock();
    }

    /** Un bloc sans tutoriel arrête la génération : on ne peut pas en oublier un nouveau. */
    private static void requireOnePerBlock() {
        Set<Item> taught = new HashSet<>();
        for (Tutorial tutorial : Tutorials.all()) {
            tutorial.subjects().stream().map(ItemLike::asItem).forEach(taught::add);
        }
        List<Block> missing = ModBlocks.all().stream().filter(block -> !taught.contains(block.asItem())).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Blocs sans tutoriel : " + missing);
        }
    }
}
