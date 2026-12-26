package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import net.minecraft.advancements.Criterion;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de l'ère 0. Les ingrédients suivent les vrais objets : une lampe a un filament de
 * carbone, une pile deux métaux séparés par du papier imbibé, un multimètre à aiguille est
 * un galvanomètre (la boussole) avec une résistance et une pile.
 *
 * <p>{@code unlockedBy} choisit l'objet dont la possession révèle la recette dans le livre.
 */
class ModRecipeProvider extends RecipeProvider {

    /** Fils par lingot à la main ; la tréfileuse fait mieux (voir {@code WireProcesses}). */
    private static final int WIRES_PER_INGOT = 6;

    /** 6 fils de 0,5 mm² donnent 2 câbles de 3 brins, soit 1,5 mm² chacun. */
    private static final int CABLES_PER_CRAFT = 2;
    private static final int SIGNAL_CABLES_PER_CRAFT = 16;

    private static final int RESISTORS_PER_CRAFT = 2;

    // Rendements provisoires, phase 5.
    private static final int COMPONENTS_PER_CRAFT = 4;
    private static final int PHOTORESIST_PER_CRAFT = 4;
    private static final int GAS_PER_CRAFT = 4;
    private static final int MASK_BLANKS_PER_CRAFT = 2;
    private static final int DIP_PER_CRAFT = 4;
    private static final int QFP_PER_CRAFT = 2;
    private static final int SCRAP_PER_SILICON = ChipYield.SCRAP_PER_WAFER;
    private static final int SWITCHES_PER_CRAFT = 2;
    private static final int LAMINATES_PER_CRAFT = 2;

    ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        ComputerRecipes.build(output);
        SensorRecipes.build(output);
        ElectromechanicsRecipes.build(output);
        DisplayRecipes.build(output);
        EnergyRecipes.build(output);
        IndustryRecipes.build(output);
        AssemblyRecipes.build(output);
        LotRecipes.build(output);
        ChallengeRecipes.build(output);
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

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.TERMINAL)
                .pattern("IGI")
                .pattern("IRI")
                .pattern("WWW")
                .define('I', Tags.Items.INGOTS_IRON) // boîtier
                .define('G', Tags.Items.GLASS_PANES) // écran
                .define('R', Items.REDSTONE)
                .define('W', ModItems.COPPER_WIRE) // liaison série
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

        buildProvisionalComponents(output);
        buildFabricationRecipes(output);
        buildSiliconRecipes(output);
        buildCleanRoomRecipes(output);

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

        // Bus : le nombre de conducteurs se conserve, dans les deux sens.
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.SIGNAL_CABLE, SIGNAL_CABLES_PER_CRAFT)
                .pattern("PPP")
                .pattern("WRW")
                .pattern("PPP")
                .define('W', ModItems.COPPER_WIRE)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('P', Items.PAPER) // isolant
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);
        bundle(output, ModItems.SIGNAL_CABLE, 8, ModItems.BUS_CABLE_8);
        bundle(output, ModItems.BUS_CABLE_8, 2, ModItems.BUS_CABLE_16);
        bundle(output, ModItems.BUS_CABLE_16, 2, ModItems.BUS_CABLE_32);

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

    /** Phase 5 : générateur, filtration et combinaison, sans aucun transistor. Provisoires. */
    private void buildCleanRoomRecipes(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.COMBUSTION_GENERATOR)
                .pattern("III")
                .pattern("WFW") // alternateur autour du foyer
                .pattern("ICI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('W', ModItems.COPPER_WIRE)
                .define('F', Items.FURNACE)
                .define('C', ModItems.COPPER_CABLE)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CLEAN_ROOM_FILTER)
                .pattern("IBI") // grille
                .pattern("PPP") // média filtrant
                .pattern("IWI") // ventilateur
                .define('I', Tags.Items.INGOTS_IRON)
                .define('B', Items.IRON_BARS)
                .define('P', Items.PAPER)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        cleanSuit(output, ModItems.CLEAN_SUIT_HELMET, "WWW", "WGW");
        cleanSuit(output, ModItems.CLEAN_SUIT_CHESTPLATE, "W W", "WWW", "WWW");
        cleanSuit(output, ModItems.CLEAN_SUIT_LEGGINGS, "WWW", "W W", "W W");
        cleanSuit(output, ModItems.CLEAN_SUIT_BOOTS, "W W", "W W");
    }

    /** En laine blanche ; la cagoule a une visière de verre. */
    private void cleanSuit(RecipeOutput output, ItemLike piece, String... rows) {
        ShapedRecipeBuilder builder = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, piece);
        for (String row : rows) {
            builder.pattern(row);
        }
        builder.define('W', Items.WHITE_WOOL);
        if (String.join("", rows).contains("G")) {
            builder.define('G', Tags.Items.GLASS_PANES);
        }
        builder.unlockedBy("has_white_wool", has(Items.WHITE_WOOL)).save(output);
    }

    /** Chaîne PCB : recettes provisoires, à équilibrer. Chaque machine a son élément distinctif. */
    private void buildFabricationRecipes(RecipeOutput output) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.LAMINATE, LAMINATES_PER_CRAFT)
                .requires(Items.PAPER, 2) // fibres
                .requires(Tags.Items.GLASS_PANES) // verre
                .unlockedBy("has_paper", has(Items.PAPER))
                .save(output);

        fabricationMachine(output, ModItems.LAMINATING_PRESS, Items.PISTON);
        fabricationMachine(output, ModItems.ETCHING_STATION, Items.BUCKET); // bac
        fabricationMachine(output, ModItems.CNC_DRILL, Items.DIAMOND); // foret
        fabricationMachine(output, ModItems.SOLDERING_STATION, ModItems.RESISTOR); // panne chauffante
    }

    /**
     * Chaîne du silicium : recettes provisoires, à équilibrer. Le four à diffusion et le four à arc ne
     * demandent aucun semi-conducteur : ce sont eux qui donnent les premiers.
     */
    private void buildSiliconRecipes(RecipeOutput output) {
        fabricationMachine(output, ModItems.DIFFUSION_FURNACE, Items.FURNACE);
        fabricationMachine(output, ModItems.ARC_FURNACE, Items.BLAST_FURNACE);
        chipMachine(output, ModItems.CRYSTAL_PULLER, Items.CAULDRON); // creuset
        chipMachine(output, ModItems.WAFER_SAW, Items.STONECUTTER);
        chipMachine(output, ModItems.CONTACT_ALIGNER, Items.SPYGLASS); // optique
        chipMachine(output, ModItems.PROCESS_STATION, Items.BREWING_STAND); // chimie
        chipMachine(output, ModItems.CHIP_TESTER, ModItems.MULTIMETER);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.WAFER_STEPPER)
                .pattern("NSN")
                .pattern("PAP")
                .pattern("III")
                .define('N', ModItems.NMOS)
                .define('P', ModItems.PMOS)
                .define('S', Items.SPYGLASS) // objectif de réduction
                .define('A', ModItems.CONTACT_ALIGNER)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_contact_aligner", has(ModItems.CONTACT_ALIGNER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.EXCIMER_SCANNER)
                .pattern("CDC")
                .pattern("IAI")
                .pattern("III")
                .define('C', ModItems.CHIP) // pilote du laser
                .define('D', Tags.Items.GEMS_DIAMOND) // lentille
                .define('A', ModItems.WAFER_STEPPER)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_wafer_stepper", has(ModItems.WAFER_STEPPER))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.PHOTORESIST, PHOTORESIST_PER_CRAFT)
                .requires(Items.SUGAR) // solvant
                .requires(Tags.Items.DUSTS_GLOWSTONE) // photosensible
                .requires(Items.INK_SAC)
                .unlockedBy("has_glowstone_dust", has(Tags.Items.DUSTS_GLOWSTONE))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.PROCESS_GAS, GAS_PER_CRAFT)
                .requires(Items.GLASS_BOTTLE)
                .requires(Tags.Items.GUNPOWDERS)
                .unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.MASK_BLANK, MASK_BLANKS_PER_CRAFT)
                .requires(Tags.Items.GEMS_QUARTZ) // support de silice
                .requires(Tags.Items.GLASS_PANES)
                .requires(Tags.Items.NUGGETS_IRON) // couche opaque (chrome)
                .unlockedBy("has_quartz", has(Tags.Items.GEMS_QUARTZ))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.DIP_PACKAGE, DIP_PER_CRAFT)
                .pattern("WWW")
                .pattern(" K ")
                .pattern("WWW")
                .define('W', ModItems.COPPER_WIRE) // broches
                .define('K', Items.DRIED_KELP) // boîtier moulé
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.QFP_PACKAGE, QFP_PER_CRAFT)
                .pattern("WWW")
                .pattern("WKW")
                .pattern("WWW")
                .define('W', ModItems.COPPER_WIRE)
                .define('K', Items.DRIED_KELP)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.QUARTZ_CRYSTAL)
                .pattern(" Q ")
                .pattern("WIW")
                .define('Q', Tags.Items.GEMS_QUARTZ)
                .define('I', Tags.Items.NUGGETS_IRON)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_quartz", has(Tags.Items.GEMS_QUARTZ))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.RAW_SILICON)
                .requires(ModItems.SILICON_SCRAP, SCRAP_PER_SILICON)
                .unlockedBy("has_silicon_scrap", has(ModItems.SILICON_SCRAP))
                .save(output);
    }

    private void fabricationMachine(RecipeOutput output, ItemLike machine, ItemLike part) {
        machine(output, machine, part, Ingredient.of(Tags.Items.DUSTS_REDSTONE), "has_copper_ingot",
                has(Tags.Items.INGOTS_COPPER));
    }

    /** Machine de l'ère 4 : sa commande est à transistor, donc elle ne se fabrique pas avant l'ère 3. */
    private void chipMachine(RecipeOutput output, ItemLike machine, ItemLike part) {
        machine(output, machine, part, Ingredient.of(ModItems.NPN, ModItems.NMOS), "has_raw_silicon",
                has(ModItems.RAW_SILICON));
    }

    private static void machine(RecipeOutput output, ItemLike machine, ItemLike part, Ingredient control,
                                String criterion, Criterion<?> unlock) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, machine)
                .pattern("CRC")
                .pattern("IPI")
                .pattern("III")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('R', control)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('P', part)
                .unlockedBy(criterion, unlock)
                .save(output);
    }

    /** Composants passifs provisoires ; la bobine sort de la bobineuse, les semi-conducteurs du four. */
    private void buildProvisionalComponents(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.CAPACITOR, COMPONENTS_PER_CRAFT) // provisoire, phase 5
                .pattern("CPC")
                .define('C', Tags.Items.INGOTS_COPPER) // armatures
                .define('P', Items.PAPER)              // diélectrique
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, ModItems.SWITCH, SWITCHES_PER_CRAFT) // provisoire, phase 5
                .requires(Items.LEVER)
                .requires(ModItems.COPPER_WIRE, 2)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);
    }

    /** Réunit {@code count} câbles fins en un gros, et l'inverse. */
    private static void bundle(RecipeOutput output, ItemLike thin, int count, ItemLike thick) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, thick)
                .requires(thin, count)
                .unlockedBy("has_thin_cable", has(thin))
                .save(output);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, thin, count)
                .requires(thick)
                .unlockedBy("has_thick_cable", has(thick))
                .save(output, getItemName(thin) + "_from_" + getItemName(thick));
    }
}
