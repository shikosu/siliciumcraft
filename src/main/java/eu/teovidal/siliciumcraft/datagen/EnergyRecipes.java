package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de survie du réseau d'énergie, à équilibrer. Aucune ne demande de semi-conducteur ; le câble de
 * puissance, lui, ne sort que de la tréfileuse.
 *
 * <p>Comme {@link ElectromechanicsRecipes}, la classe n'hérite de {@link RecipeProvider} que pour {@code has}.
 */
abstract class EnergyRecipes extends RecipeProvider {

    private EnergyRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        // Ère 0 : ni redstone ni composant, seulement du métal ; la filière est faite de barreaux.
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.WIRE_DRAWER)
                .pattern("CBC") // bobine, filière, bobine
                .pattern("ICI")
                .pattern("III")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('B', Items.IRON_BARS)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);

        // Ère 1 : quatre batteries et un chargeur à vibreur (relais et transformateur).
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.LEAD_BATTERY)
                .pattern("BWB")
                .pattern("IYI")
                .pattern("BTB")
                .define('B', ModItems.BATTERY)
                .define('W', ModItems.COPPER_CABLE) // bornes
                .define('I', Tags.Items.INGOTS_IRON) // plaques (le jeu n'a pas de plomb)
                .define('Y', ModItems.RELAY)
                .define('T', ModItems.TRANSFORMER)
                .unlockedBy("has_transformer", has(ModItems.TRANSFORMER))
                .save(output);

        // Ère 1 : bobine du déclencheur magnétique, bilame fer et cuivre.
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CIRCUIT_BREAKER)
                .pattern(" C ")
                .pattern("WLW")
                .pattern("INI")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('W', ModItems.COPPER_CABLE)
                .define('L', ModItems.INDUCTOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('N', Tags.Items.NUGGETS_IRON)
                .unlockedBy("has_inductor", has(ModItems.INDUCTOR))
                .save(output);
    }
}
