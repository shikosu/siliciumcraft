package eu.teovidal.siliciumcraft.datagen;

import java.util.concurrent.CompletableFuture;

import eu.teovidal.siliciumcraft.recipe.RackModuleRecipe;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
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
import net.minecraft.world.item.crafting.Ingredient;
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
    /** Un lingot fait les deux feuilles de plusieurs petits condensateurs (valeur de jeu). */
    private static final int POLARIZED_CAPACITORS_PER_CRAFT = 4;
    private static final int JACKS_PER_CRAFT = 2;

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

    /**
     * Composants de l'audio faits à la main. Les JFET sortent du four à diffusion, l'AOP audio et l'OTA de la
     * chaîne du silicium : ils n'ont pas de recette ici.
     */
    private static void audio(RecipeOutput output) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.CAPACITOR_POLARIZED,
                        POLARIZED_CAPACITORS_PER_CRAFT)
                .requires(ModTags.ANY_ALUMINIUM_INGOT) // deux feuilles
                .requires(Items.PAPER) // buvard imbibé d'électrolyte
                .requires(ModItems.COPPER_WIRE) // pattes
                .unlockedBy("has_aluminium", has(ModTags.ANY_ALUMINIUM_INGOT))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.SPEAKER)
                .requires(ModItems.INDUCTOR) // bobine mobile
                .requires(Tags.Items.INGOTS_IRON) // aimant et saladier
                .requires(Items.PAPER) // membrane
                .unlockedBy("has_inductor", has(ModItems.INDUCTOR))
                .save(output);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.JACK, JACKS_PER_CRAFT)
                .requires(ModItems.COPPER_WIRE) // lames
                .requires(Tags.Items.NUGGETS_IRON) // canon
                .requires(Items.PAPER) // isolant
                .unlockedBy("has_copper_wire", has(ModItems.COPPER_WIRE))
                .save(output);

        rack(output);
    }

    /** Rack, haut-parleur, clavier et câble audio, et le montage des modules (recette spéciale). */
    private static void rack(RecipeOutput output) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModItems.AUDIO_RACK)
                .pattern("IJI") // prise de sortie
                .pattern("IOI") // convertisseur ±12 V
                .pattern("ITI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('J', ModItems.JACK)
                .define('O', Ingredient.of(ModItems.OP_AMP, ModItems.OP_AMP_AUDIO)) // régulation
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
