package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.registry.ModItems;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de l'industrie, à équilibrer. La bande se fait tôt, mais rien ne bouge sans transistor : la
 * chaîne appartient à l'ère 3.
 *
 * <p>Comme {@link ComputerRecipes}, la classe n'hérite de {@link RecipeProvider} que pour {@code has} ;
 * {@link ModRecipeProvider} l'appelle.
 */
abstract class IndustryRecipes extends RecipeProvider {

    private static final int CONVEYORS_PER_CRAFT = 8;

    private IndustryRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        Ingredient transistor = Ingredient.of(ModItems.NPN, ModItems.NMOS);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CONVEYOR, CONVEYORS_PER_CRAFT)
                .pattern("LLL")
                .pattern("NNN")
                .pattern("I I")
                .define('L', Tags.Items.LEATHERS) // la bande
                .define('N', Tags.Items.NUGGETS_IRON) // les rouleaux
                .define('I', Tags.Items.INGOTS_IRON) // les pieds
                .unlockedBy("has_leather", has(Tags.Items.LEATHERS))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CONVEYOR_MOTOR)
                .pattern("BTB")
                .pattern("CIC")
                .pattern("III")
                .define('B', ModItems.INDUCTOR) // bobinage du stator
                .define('T', transistor) // variateur
                .define('C', ModItems.COPPER_CABLE)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor", has(ModItems.CONVEYOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CONVEYOR_SORTER)
                .pattern(" S ")
                .pattern("RVR")
                .pattern(" T ")
                .define('S', ModItems.SIGNAL_CABLE)
                .define('R', ModItems.RELAY) // un électroaimant par déviation
                .define('V', ModItems.CONVEYOR)
                .define('T', transistor)
                .unlockedBy("has_conveyor", has(ModItems.CONVEYOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.OPTICAL_SENSOR)
                .pattern("GTL")
                .pattern(" S ")
                .pattern(" I ")
                .define('G', Tags.Items.GLASS_PANES) // lentille
                .define('T', transistor) // récepteur
                .define('L', ModItems.LED) // émetteur
                .define('S', ModItems.SIGNAL_CABLE)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_led", has(ModItems.LED))
                .save(output);

        // Trois moteurs : la tourelle, l'épaule et le coude.
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.ROBOTIC_ARM)
                .pattern(" MI")
                .pattern("ITM")
                .pattern("IMI")
                .define('M', ModItems.CONVEYOR_MOTOR)
                .define('T', transistor)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.TEACH_PENDANT)
                .pattern("GB")
                .pattern("TB")
                .pattern("SI")
                .define('G', Tags.Items.GLASS_PANES) // écran
                .define('B', Items.STONE_BUTTON)
                .define('T', transistor)
                .define('S', ModItems.SIGNAL_CABLE) // cordon
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_robotic_arm", has(ModItems.ROBOTIC_ARM))
                .save(output);
    }
}
