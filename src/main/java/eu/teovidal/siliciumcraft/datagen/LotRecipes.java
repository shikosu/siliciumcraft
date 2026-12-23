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

/** Recettes des machines à lots de wafers, à équilibrer. Presque toutes demandent une puce : fin de l'ère 4. */
abstract class LotRecipes extends RecipeProvider {

    private static final int PODS_PER_CRAFT = 2;
    private static final int RAILS_PER_CRAFT = 8;

    private LotRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.WAFER_POD, PODS_PER_CRAFT)
                .pattern("KGK")
                .pattern("K K")
                .pattern("KKK")
                .define('K', Items.DRIED_KELP) // tient lieu de plastique
                .define('G', Tags.Items.GLASS_PANES) // porte transparente
                .unlockedBy("has_pod_loader", has(ModItems.POD_LOADER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CEILING_RAIL, RAILS_PER_CRAFT)
                .pattern("III")
                .pattern("WWW")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('W', ModItems.COPPER_WIRE) // alimente le chariot
                .unlockedBy("has_hoist_dock", has(ModItems.HOIST_DOCK))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.HOIST_DOCK)
                .pattern("ICI")
                .pattern("MAM")
                .pattern("SIS")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('C', ModItems.CHIP) // choisit les trajets
                .define('M', ModItems.CONVEYOR_MOTOR) // roues et treuil
                .define('A', ModItems.ROBOTIC_ARM) // la pince
                .define('S', Tags.Items.STRINGS) // sangles
                .unlockedBy("has_pod_loader", has(ModItems.POD_LOADER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.POD_LOADER)
                .pattern("GAG")
                .pattern("ITI")
                .pattern("IOI")
                .define('G', Tags.Items.GLASS_PANES)
                .define('A', ModItems.ROBOTIC_ARM)
                .define('T', Ingredient.of(ModItems.NPN, ModItems.NMOS))
                .define('O', ModItems.OPTICAL_SENSOR) // compte les wafers
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_wafer", has(ModItems.WAFER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.PHOTO_CELL)
                .pattern("GCG")
                .pattern("FAF")
                .pattern("IMI")
                .define('G', Tags.Items.GLASS_PANES)
                .define('C', ModItems.CHIP)
                .define('F', ModItems.CLEAN_ROOM_FILTER) // air propre autour des wafers
                .define('A', ModItems.ROBOTIC_ARM)
                .define('M', ModItems.CONVEYOR_MOTOR) // tournette à résine
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_pod_loader", has(ModItems.POD_LOADER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.PROCESS_CELL)
                .pattern("PCP")
                .pattern("FAF")
                .pattern("IKI")
                .define('P', ModItems.PROCESS_STATION)
                .define('C', ModItems.CHIP)
                .define('F', ModItems.CLEAN_ROOM_FILTER)
                .define('A', ModItems.ROBOTIC_ARM)
                .define('K', ModItems.POWER_CABLE) // chauffe des tubes
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_pod_loader", has(ModItems.POD_LOADER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.WAFER_PROBER)
                .pattern("GCG")
                .pattern("ITI")
                .pattern("IAI")
                .define('G', Tags.Items.GLASS_PANES)
                .define('C', ModItems.CHIP)
                .define('T', ModItems.CHIP_TESTER)
                .define('A', ModItems.ROBOTIC_ARM)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_pod_loader", has(ModItems.POD_LOADER))
                .save(output);
    }
}
