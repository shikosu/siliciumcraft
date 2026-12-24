package eu.teovidal.siliciumcraft.datagen;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.datagen.quest.QuestBookProvider;
import eu.teovidal.siliciumcraft.datagen.quest.Words;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.common.data.AdvancementProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/**
 * Point d'entrée de la génération de données.
 *
 * <p>Notion NeoForge, <b>datagen</b> : recettes, butins, tags et traductions sont des
 * fichiers JSON. Au lieu de les écrire à la main, on les décrit en Java (identifiants
 * vérifiés par le compilateur) et {@code ./gradlew runData} les écrit dans
 * {@code src/generated/resources}. Ces fichiers sont versionnés et embarqués dans le jar ;
 * ce code, lui, ne s'exécute jamais en jeu.
 */
public final class ModDataGenerators {

    private ModDataGenerators() {
        // Classe utilitaire : pas d'instance.
    }

    /** Déclenché seulement par {@code runData}. */
    public static void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        // Registres du jeu, disponibles plus tard : CompletableFuture est l'équivalent de Task<T> en C#.
        CompletableFuture<HolderLookup.Provider> registries = event.getLookupProvider();

        generator.addProvider(event.includeServer(), new ModRecipeProvider(output, registries));
        generator.addProvider(event.includeServer(), new LootTableProvider(output, Set.of(),
                List.of(new LootTableProvider.SubProviderEntry(ModBlockLootProvider::new, LootContextParamSets.BLOCK)),
                registries));
        generator.addProvider(event.includeServer(), new AdvancementProvider(output, registries,
                event.getExistingFileHelper(), List.of(new ModAdvancements())));
        generator.addProvider(event.includeServer(), new QuestBookProvider(output, ModAdvancements.steps().stream()
                .collect(Collectors.toMap(ModAdvancements.Step::name,
                        step -> new Words(step.english(), step.french())))));
        ModBlockTagsProvider blockTags = generator.addProvider(event.includeServer(),
                new ModBlockTagsProvider(output, registries, event.getExistingFileHelper()));
        generator.addProvider(event.includeServer(), new ModItemTagsProvider(output, registries,
                blockTags.contentsGetter(), event.getExistingFileHelper()));
        generator.addProvider(event.includeClient(), new TutorialProvider(output));
        generator.addProvider(event.includeClient(), new ModSoundProvider(output, event.getExistingFileHelper()));
        generator.addProvider(event.includeClient(), new ModLanguageProvider(output, ModLanguageProvider.ENGLISH));
        generator.addProvider(event.includeClient(), new ModLanguageProvider(output, ModLanguageProvider.FRENCH));
    }
}
