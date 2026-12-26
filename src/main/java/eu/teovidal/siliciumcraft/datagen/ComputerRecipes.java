package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.recipe.CardAssemblyRecipe;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

/**
 * Recettes de l'ordinateur, à équilibrer. Les cartes vierges sont des plaques cuivrées avec leurs composants
 * passifs ; le silicium vient ensuite, sous forme de puces montées dans la grille.
 *
 * <p>La classe n'hérite de {@link RecipeProvider} que pour ses aides ({@code has}) : elle n'est pas
 * enregistrée, {@link ModRecipeProvider} l'appelle.
 */
abstract class ComputerRecipes extends RecipeProvider {

    private ComputerRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        card(output, ModItems.POWER_CARD, ModItems.CAPACITOR, ModItems.INDUCTOR, ModItems.DIODE);
        card(output, ModItems.CPU_CARD, ModItems.COPPER_WIRE, ModItems.QUARTZ_CRYSTAL, ModItems.RESISTOR);
        card(output, ModItems.RAM_CARD, ModItems.COPPER_WIRE, ModItems.CAPACITOR, ModItems.COPPER_WIRE);
        card(output, ModItems.ROM_CARD, ModItems.COPPER_WIRE, ModItems.RESISTOR, ModItems.COPPER_WIRE);
        card(output, ModItems.IO_CARD, ModItems.COPPER_WIRE, ModItems.SIGNAL_CABLE, ModItems.COPPER_WIRE);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CHASSIS)
                .pattern("IBI")
                .pattern("CPC")
                .pattern("IBI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('B', ModItems.SIGNAL_CABLE) // fond de panier
                .define('C', ModItems.COPPER_CABLE)
                .define('P', ModItems.COPPER_CLAD)
                .unlockedBy("has_copper_clad", has(ModItems.COPPER_CLAD))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.ROM_BURNER)
                .pattern("CRC")
                .pattern("IPI")
                .pattern("III")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('P', ModItems.CHIP)
                .unlockedBy("has_chip", has(ModItems.CHIP))
                .save(output);

        // Le banc se monte avec la première puce sortie du testeur.
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CERTIFICATION_BENCH)
                .pattern("BGB")
                .pattern("CUC")
                .pattern("IPI")
                .define('B', ModItems.SIGNAL_CABLE)
                .define('G', Tags.Items.GLASS_PANES) // l'écran de l'oscilloscope
                .define('C', ModItems.COPPER_CABLE)
                .define('U', ModItems.CHIP)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('P', ModItems.COPPER_CLAD)
                .unlockedBy("has_chip", has(ModItems.CHIP))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.MACRO_PLAN)
                // « strict » : sans aucune donnée en plus. Un plan déjà dessiné serait perdu.
                .requires(DataComponentIngredient.of(true, ModItems.LOGIC_PLAN.toStack()))
                .requires(ModItems.PHOTORESIST)
                .unlockedBy("has_photoresist", has(ModItems.PHOTORESIST))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.PROGRAM_TAPE)
                .requires(Items.PAPER, 3)
                .requires(Tags.Items.NUGGETS_IRON)
                .unlockedBy("has_paper", has(Items.PAPER))
                .save(output);

        SpecialRecipeBuilder.special(CardAssemblyRecipe::new).save(output, "siliciumcraft:card_assembly");
    }

    /** Trois composants au-dessus d'une plaque cuivrée. */
    private static void card(RecipeOutput output, ItemLike card, ItemLike left, ItemLike middle, ItemLike right) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, card)
                .pattern("LMR")
                .pattern(" P ")
                .define('L', left)
                .define('M', middle)
                .define('R', right)
                .define('P', ModItems.COPPER_CLAD)
                .unlockedBy("has_copper_clad", has(ModItems.COPPER_CLAD))
                .save(output);
    }
}
