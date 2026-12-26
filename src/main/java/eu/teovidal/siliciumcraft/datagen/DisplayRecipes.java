package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;

/**
 * Recettes des afficheurs : des DEL autour de leur électronique. Comme {@link ComputerRecipes}, la classe n'hérite de
 * {@link RecipeProvider} que pour {@code has}.
 */
abstract class DisplayRecipes extends RecipeProvider {

    private DisplayRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SEVEN_SEGMENT)
                .pattern("LLL") // huit DEL : sept segments et le point
                .pattern("LRL") // leurs résistances
                .pattern("LLL")
                .define('L', ModItems.LED)
                .define('R', ModItems.RESISTOR)
                .unlockedBy("has_led", has(ModItems.LED))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.LED_MATRIX)
                .pattern("LLL")
                .pattern("NRN") // les transistors des verrous
                .pattern("LLL")
                .define('L', ModItems.LED)
                .define('N', ModItems.NMOS)
                .define('R', ModItems.RESISTOR)
                .unlockedBy("has_led", has(ModItems.LED))
                .save(output);
    }
}
