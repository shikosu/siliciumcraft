package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.registry.ModItems;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de la ligne de montage, à équilibrer. La placeuse et le poste de supervision demandent une puce :
 * ils viennent à l'ère 4, le reste à l'ère 3.
 */
abstract class AssemblyRecipes extends RecipeProvider {

    private static final int PASTE_PER_CRAFT = 8;
    private static final int BARS_PER_CRAFT = 16;
    private static final int REELS_PER_CRAFT = 4;
    private static final int CABLES_PER_CRAFT = 8;
    private static final int PASTE_NUGGETS = 4;

    private AssemblyRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        materials(output);
        machines(output);
    }

    private static void materials(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.LAMINATE_PANEL)
                .pattern("LL")
                .define('L', ModItems.LAMINATE)
                .unlockedBy("has_laminate", has(ModItems.LAMINATE))
                .save(output);

        // Billes d'alliage dans un flux collant ; le cuivre de SAC305, et du fer à la place de l'étain.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.SOLDER_PASTE, PASTE_PER_CRAFT)
                .requires(Ingredient.of(Tags.Items.NUGGETS_IRON), PASTE_NUGGETS)
                .requires(ModItems.COPPER_WIRE)
                .requires(Tags.Items.SLIMEBALLS)
                .unlockedBy("has_screen_printer", has(ModItems.SCREEN_PRINTER))
                .save(output);

        // Le même alliage que la pâte, sans flux, coulé en barres.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.SOLDER_BAR, BARS_PER_CRAFT)
                .pattern("III")
                .pattern(" W ")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_wave_solderer", has(ModItems.WAVE_SOLDERER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.EMPTY_REEL, REELS_PER_CRAFT)
                .pattern(" K ")
                .pattern("KPK")
                .pattern(" K ")
                .define('K', Items.DRIED_KELP) // tient lieu de plastique
                .define('P', Items.PAPER)
                .unlockedBy("has_reel_winder", has(ModItems.REEL_WINDER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.NETWORK_CABLE, CABLES_PER_CRAFT)
                .pattern("KKK")
                .pattern("WWW")
                .pattern("KKK")
                .define('K', Items.DRIED_KELP) // gaine
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_supervision_station", has(ModItems.SUPERVISION_STATION))
                .save(output);
    }

    private static void machines(RecipeOutput output) {
        Ingredient transistor = Ingredient.of(ModItems.NPN, ModItems.NMOS);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.REEL_WINDER)
                .pattern(" M ")
                .pattern("ITI")
                .pattern("III")
                .define('M', ModItems.CONVEYOR_MOTOR)
                .define('T', transistor)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.PASSIVES_LINE)
                .pattern("GCG")
                .pattern("VPV")
                .pattern("FWI")
                .define('G', Tags.Items.GLASS_PANES) // hublots
                .define('C', ModItems.CHIP)
                .define('V', ModItems.CONVEYOR)
                .define('P', ModItems.SCREEN_PRINTER) // imprime les électrodes
                .define('F', Items.BLAST_FURNACE) // cuit la céramique
                .define('W', ModItems.REEL_WINDER)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_reel_winder", has(ModItems.REEL_WINDER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.DISCRETES_LINE)
                .pattern("GCG")
                .pattern("VDV")
                .pattern("SAW")
                .define('G', Tags.Items.GLASS_PANES)
                .define('C', ModItems.CHIP)
                .define('V', ModItems.CONVEYOR)
                .define('D', ModItems.DIFFUSION_FURNACE)
                .define('S', ModItems.WAFER_SAW) // découpe la tranche en puces
                .define('A', ModItems.ROBOTIC_ARM) // soude les fils
                .define('W', ModItems.REEL_WINDER)
                .unlockedBy("has_reel_winder", has(ModItems.REEL_WINDER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.ETCHING_LINE)
                .pattern("GCG")
                .pattern("VEV")
                .pattern("IMI")
                .define('G', Tags.Items.GLASS_PANES) // hublots
                .define('C', ModItems.CHIP) // pilote le laser qui dessine le plan
                .define('V', ModItems.CONVEYOR)
                .define('E', ModItems.ETCHING_STATION)
                .define('M', ModItems.CONVEYOR_MOTOR) // pompe des buses
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_etching_station", has(ModItems.ETCHING_STATION))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SPINDLE_DRILL)
                .pattern("MTM")
                .pattern("VDV")
                .pattern("PPP")
                .define('M', ModItems.CONVEYOR_MOTOR) // portique
                .define('T', transistor)
                .define('V', ModItems.CONVEYOR)
                .define('D', ModItems.CNC_DRILL)
                .define('P', Items.POLISHED_GRANITE) // socle lourd, qui ne vibre pas
                .unlockedBy("has_cnc_drill", has(ModItems.CNC_DRILL))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SCREEN_PRINTER)
                .pattern("GMG")
                .pattern("TVT")
                .pattern("III")
                .define('G', Tags.Items.GLASS_PANES) // capot
                .define('M', ModItems.CONVEYOR_MOTOR) // raclette
                .define('T', transistor)
                .define('V', ModItems.CONVEYOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.PICK_AND_PLACE)
                .pattern("GAG")
                .pattern("VCV")
                .pattern("III")
                .define('G', Tags.Items.GLASS_PANES)
                .define('A', ModItems.ROBOTIC_ARM) // la tête, sur son portique
                .define('V', ModItems.CONVEYOR)
                .define('C', ModItems.CHIP)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_robotic_arm", has(ModItems.ROBOTIC_ARM))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.REFLOW_OVEN)
                .pattern("CTC")
                .pattern("VFV")
                .pattern("IMI")
                .define('C', ModItems.POWER_CABLE) // résistances
                .define('T', transistor) // thermostat
                .define('V', ModItems.CONVEYOR)
                .define('F', Items.BLAST_FURNACE)
                .define('M', ModItems.CONVEYOR_MOTOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.INSERTER)
                .pattern("GAG")
                .pattern("HCH")
                .pattern("VIV")
                .define('G', Tags.Items.GLASS_PANES)
                .define('A', ModItems.ROBOTIC_ARM) // la pince
                .define('H', Items.HOPPER) // magasins
                .define('C', ModItems.CHIP)
                .define('V', ModItems.CONVEYOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_robotic_arm", has(ModItems.ROBOTIC_ARM))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.WAVE_SOLDERER)
                .pattern("CTC")
                .pattern("VBV")
                .pattern("IMI")
                .define('C', ModItems.POWER_CABLE) // résistances
                .define('T', transistor) // thermostat
                .define('V', ModItems.CONVEYOR)
                .define('B', Items.CAULDRON) // bain de soudure
                .define('M', ModItems.CONVEYOR_MOTOR) // pompe de la vague
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.DEPANELER)
                .pattern("GMG")
                .pattern("TDT")
                .pattern("IVI")
                .define('G', Tags.Items.GLASS_PANES)
                .define('M', ModItems.CONVEYOR_MOTOR)
                .define('T', transistor)
                .define('D', Tags.Items.GEMS_DIAMOND) // disque diamanté
                .define('V', ModItems.CONVEYOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_conveyor_motor", has(ModItems.CONVEYOR_MOTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SUPERVISION_STATION)
                .pattern("GTG")
                .pattern("SCS")
                .pattern("III")
                .define('G', Tags.Items.GLASS_PANES) // seconds écrans
                .define('T', ModItems.TERMINAL)
                .define('S', ModItems.SIGNAL_CABLE)
                .define('C', ModItems.CHIP)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_terminal", has(ModItems.TERMINAL))
                .save(output);
    }
}
