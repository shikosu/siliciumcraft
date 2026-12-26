package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes des capteurs, à équilibrer. Toutes deux demandent une matière du four à arc (ère 3) : du silicium
 * pour la couche sensible de la photorésistance, de l'aluminium pour la céramique de la thermistance.
 */
abstract class SensorRecipes extends RecipeProvider {

    private static final int SENSORS_PER_CRAFT = 4;

    private SensorRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.LDR, SENSORS_PER_CRAFT)
                .pattern(" G ") // fenêtre
                .pattern(" S ") // couche photosensible
                .pattern("W W") // pattes
                .define('G', Tags.Items.GLASS_PANES)
                .define('S', ModItems.RAW_SILICON)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_raw_silicon", has(ModItems.RAW_SILICON))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.THERMISTOR, SENSORS_PER_CRAFT)
                .pattern(" N ") // oxydes métalliques
                .pattern(" AC") // céramique frittée
                .pattern("W W")
                .define('N', Tags.Items.NUGGETS_IRON)
                .define('A', ModTags.ANY_ALUMINIUM_INGOT)
                .define('C', Items.CLAY_BALL)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_aluminium", has(ModTags.ANY_ALUMINIUM_INGOT))
                .save(output);
    }
}
