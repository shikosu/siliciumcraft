package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.recipe.RackModuleRecipe;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;

/**
 * Recettes de survie des ères des relais et des tubes, à équilibrer : les deux machines, le contacteur et
 * les pièces faites à la main. Aucune ne demande de semi-conducteur.
 *
 * <p>Comme {@link ComputerRecipes}, la classe n'hérite de {@link RecipeProvider} que pour {@code has} ;
 * {@link ModRecipeProvider} l'appelle.
 */
abstract class ElectromechanicsRecipes extends RecipeProvider {

    private static final int HV_CAPACITORS_PER_CRAFT = 2;

    private ElectromechanicsRecipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    static void build(RecipeOutput output) {
        // Les machines : même châssis que les autres, avec leur pièce distinctive. Pas de bobine.
        machine(output, ModItems.COIL_WINDER, Items.LOOM); // métier à enrouler le fil
        machine(output, ModItems.VACUUM_PUMP, Items.GLASS_BOTTLE); // cloche à vide

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.CONTACTOR)
                .pattern("ICI")
                .pattern("WYW")
                .pattern("IRI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('C', Tags.Items.INGOTS_COPPER) // barre de contact
                .define('W', ModItems.COPPER_CABLE) // bornes
                .define('Y', ModItems.RELAY) // relais pilote
                .define('R', Tags.Items.DUSTS_REDSTONE) // commande
                .unlockedBy("has_relay", has(ModItems.RELAY))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.TUBE_GRID)
                .pattern("WWW") // spires
                .pattern("N N") // montants
                .define('W', ModItems.COPPER_WIRE)
                .define('N', Tags.Items.NUGGETS_IRON)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.BUZZER)
                .requires(ModItems.INDUCTOR) // électroaimant
                .requires(Tags.Items.NUGGETS_IRON) // lame vibrante
                .requires(Items.PAPER) // membrane
                .unlockedBy("has_inductor", has(ModItems.INDUCTOR))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.POTENTIOMETER)
                .pattern(" N ") // axe
                .pattern("WCW") // piste au carbone et ses deux bouts
                .pattern(" W ") // curseur
                .define('N', Tags.Items.NUGGETS_IRON)
                .define('C', ItemTags.COALS)
                .define('W', ModItems.COPPER_WIRE)
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.CAPACITOR_HV, HV_CAPACITORS_PER_CRAFT)
                .pattern("PPP") // diélectrique épais
                .pattern("CPC") // armatures
                .pattern("PPP")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('P', Items.PAPER)
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);

        audio(output);
    }

    /** Composants de l'audio : recettes provisoires, à revoir avec l'équilibrage. */
    private static void audio(RecipeOutput output) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.CAPACITOR_POLARIZED)
                .requires(ModItems.CAPACITOR)
                .requires(Items.PAPER) // buvard imbibé d'électrolyte
                .requires(Tags.Items.NUGGETS_IRON) // boîtier
                .unlockedBy("has_capacitor", has(ModItems.CAPACITOR))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.SPEAKER)
                .requires(ModItems.INDUCTOR) // bobine mobile
                .requires(Tags.Items.INGOTS_IRON) // aimant et saladier
                .requires(Items.PAPER) // membrane
                .unlockedBy("has_inductor", has(ModItems.INDUCTOR))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.JACK)
                .requires(ModItems.COPPER_WIRE) // lames
                .requires(Tags.Items.NUGGETS_IRON) // canon
                .requires(Items.PAPER) // isolant
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        // Un AOP audio se tire d'un AOP ordinaire : il faut donc déjà savoir graver des puces.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.OP_AMP_AUDIO)
                .requires(ModItems.OP_AMP)
                .requires(Tags.Items.NUGGETS_GOLD)
                .unlockedBy("has_op_amp", has(ModItems.OP_AMP))
                .save(output);

        // Un OTA est l'étage d'entrée d'un AOP, sorti sur ses propres broches.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.OTA)
                .requires(ModItems.OP_AMP)
                .requires(Tags.Items.DUSTS_REDSTONE)
                .unlockedBy("has_op_amp", has(ModItems.OP_AMP))
                .save(output);

        rack(output);

        jfet(output, ModItems.JFET_N, ModItems.NMOS, "has_nmos");
        jfet(output, ModItems.JFET_P, ModItems.PMOS, "has_pmos");
    }

    /** Rack, haut-parleur, clavier et câble audio, et le montage des modules (recette spéciale). */
    private static void rack(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.AUDIO_RACK)
                .pattern("IJI") // prise de sortie
                .pattern("IOI") // convertisseur ±12 V
                .pattern("ITI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('J', ModItems.JACK)
                .define('O', ModItems.OP_AMP) // régulation
                .define('T', ModItems.TRANSFORMER)
                .unlockedBy("has_jack", has(ModItems.JACK))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.AUDIO_SPEAKER)
                .pattern("PPP") // enceinte
                .pattern("PSP")
                .pattern("PJP")
                .define('P', ItemTags.PLANKS)
                .define('S', ModItems.SPEAKER)
                .define('J', ModItems.JACK)
                .unlockedBy("has_speaker", has(ModItems.SPEAKER))
                .save(output);

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.AUDIO_KEYBOARD) // provisoire
                .pattern("SSS") // un interrupteur sous les touches
                .pattern("PRP")
                .pattern("PJP")
                .define('S', ModItems.SWITCH)
                .define('R', ModItems.RESISTOR)
                .define('P', ItemTags.PLANKS)
                .define('J', ModItems.JACK)
                .unlockedBy("has_jack", has(ModItems.JACK))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, ModItems.AUDIO_CABLE)
                .requires(ModItems.JACK, 2) // une fiche à chaque bout
                .requires(ModItems.COPPER_WIRE, 2)
                .unlockedBy("has_jack", has(ModItems.JACK))
                .save(output);

        SpecialRecipeBuilder.special(RackModuleRecipe::new).save(output, "siliciumcraft:rack_module");
    }

    /** Un JFET se tire du MOSFET de même canal. */
    private static void jfet(RecipeOutput output, ItemLike jfet, ItemLike mosfet, String unlock) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, jfet)
                .requires(mosfet)
                .requires(Tags.Items.DUSTS_REDSTONE)
                .unlockedBy(unlock, has(mosfet))
                .save(output);
    }

    private static void machine(RecipeOutput output, ItemLike machine, ItemLike part) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, machine)
                .pattern("CRC")
                .pattern("IPI")
                .pattern("III")
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('P', part)
                .unlockedBy("has_copper_ingot", has(Tags.Items.INGOTS_COPPER))
                .save(output);
    }
}
