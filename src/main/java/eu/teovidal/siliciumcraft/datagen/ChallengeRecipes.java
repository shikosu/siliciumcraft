package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/** Recette du banc de défis, accessible dès le multimètre : les premiers défis se font avec deux composants. */
abstract class ChallengeRecipes extends RecipeProvider {

    private ChallengeRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.CHALLENGE_BENCH)
                .pattern("IPI") // le tableau d'affichage
                .pattern("WMW")
                .pattern("BBB")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('P', Items.PAPER)
                .define('W', ModItems.COPPER_WIRE)
                .define('M', ModItems.MULTIMETER)
                .define('B', ItemTags.PLANKS)
                .unlockedBy("has_multimeter", has(ModItems.MULTIMETER))
                .save(output);
    }
}
