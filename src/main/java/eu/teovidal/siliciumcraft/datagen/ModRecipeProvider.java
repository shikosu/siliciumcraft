package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de l'ère 0. Les ingrédients suivent les vrais objets : une lampe a un filament de
 * carbone, une pile deux métaux séparés par du papier imbibé, un multimètre à aiguille est
 * un galvanomètre (la boussole) avec une résistance et une pile.
 *
 * <p>{@code unlockedBy} choisit l'objet dont la possession révèle la recette dans le livre.
 */
class ModRecipeProvider extends RecipeProvider {

    /** Fils par lingot. Provisoire : la tréfileuse ({@code docs/02-PROGRESSION.md}) devra faire mieux. */
    private static final int WIRES_PER_INGOT = 6;

    /** 6 fils de 0,5 mm² donnent 2 câbles de 3 brins, soit 1,5 mm² chacun. */
    private static final int CABLES_PER_CRAFT = 2;

    private static final int RESISTORS_PER_CRAFT = 2;

    ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.COPPER_WIRE, WIRES_PER_INGOT)
                .requires(Tags.Items.INGOTS_COPPER)
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.COPPER_CABLE, CABLES_PER_CRAFT)
                .pattern("WWW")
                .pattern(" P ")
                .pattern("WWW")
                .define('W', ModItems.COPPER_WIRE)
                .define('P', Items.PAPER) // isolant
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.RESISTOR, RESISTORS_PER_CRAFT)
                .pattern("WCW")
                .define('W', ModItems.COPPER_WIRE)
                .define('C', ItemTags.COALS) // résistance au carbone
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.BATTERY)
                .pattern("C")
                .pattern("P")
                .pattern("I")
                .define('C', Tags.Items.INGOTS_COPPER) // électrode +
                .define('P', Items.PAPER)              // séparateur imbibé
                .define('I', Tags.Items.INGOTS_IRON)   // électrode −
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.MULTIMETER)
                .pattern(" G ")
                .pattern("RCB")
                .pattern("W W")
                .define('G', Tags.Items.GLASS_PANES)
                .define('R', ModItems.RESISTOR)
                .define('C', Items.COMPASS) // galvanomètre
                .define('B', ModItems.BATTERY)
                .define('W', ModItems.COPPER_WIRE) // cordons
                .unlockedBy("has_resistor", has(ModItems.RESISTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.HAND_CRANK_DYNAMO)
                .pattern("WSW")
                .pattern("WCW")
                .pattern("III")
                .define('W', ModItems.COPPER_WIRE) // bobinage
                .define('S', Tags.Items.RODS_WOODEN) // manivelle
                .define('C', Items.COMPASS) // aimant du rotor
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.LAMP)
                .pattern(" G ")
                .pattern("GCG")
                .pattern(" W ")
                .define('G', Tags.Items.GLASS_BLOCKS_CHEAP)
                .define('C', Items.CHARCOAL) // filament de carbone
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        // Les deux convertisseurs : même contenu, prises inversées de haut en bas. (Un motif
        // retourné de gauche à droite serait, lui, reconnu comme la même recette.)
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.FE_TO_GRID_CONVERTER)
                .pattern("IRI")
                .pattern("WWW")
                .pattern("ICI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('W', ModItems.COPPER_WIRE)
                .define('C', ModItems.COPPER_CABLE)
                .unlockedBy("has_copper_cable", has(ModItems.COPPER_CABLE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.GRID_TO_FE_CONVERTER)
                .pattern("ICI")
                .pattern("WWW")
                .pattern("IRI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('C', ModItems.COPPER_CABLE)
                .define('W', ModItems.COPPER_WIRE)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .unlockedBy("has_copper_cable", has(ModItems.COPPER_CABLE))
                .save(output);

        // Phase 2 : recettes provisoires, à équilibrer.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.SCHEMATIC_PLAN)
                .requires(Items.PAPER)
                .requires(Tags.Items.DYES_BLUE) // papier à plans
                .unlockedBy("has_paper", has(Items.PAPER))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.INVENTION_SHEET)
                .requires(Items.PAPER)
                .requires(Tags.Items.DYES_BLACK)
                .unlockedBy("has_paper", has(Items.PAPER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.ELECTRONIC_WORKBENCH)
                .pattern("WRW")
                .pattern("PTP")
                .pattern("P P")
                .define('W', ModItems.COPPER_WIRE)
                .define('R', ModItems.RESISTOR)
                .define('P', ItemTags.PLANKS)
                .define('T', Items.CRAFTING_TABLE)
                .unlockedBy("has_resistor", has(ModItems.RESISTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.TEST_BENCH)
                .pattern("WMW")
                .pattern("IBI")
                .pattern("I I")
                .define('W', ModItems.COPPER_WIRE)
                .define('M', ModItems.MULTIMETER)
                .define('B', ModItems.BATTERY)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_multimeter", has(ModItems.MULTIMETER))
                .save(output);

        // Phase 3 : recettes provisoires, à équilibrer.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.TOOLS, ModItems.LOGIC_PLAN)
                .requires(Items.PAPER)
                .requires(Tags.Items.DYES_GREEN)
                .unlockedBy("has_paper", has(Items.PAPER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.LOGIC_WORKBENCH)
                .pattern("WRW")
                .pattern("PTP")
                .pattern("P P")
                .define('W', ModItems.COPPER_WIRE)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('P', ItemTags.PLANKS)
                .define('T', Items.CRAFTING_TABLE)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);
    }
}
