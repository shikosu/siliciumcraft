package eu.teovidal.siliciumcraft.client.jei;

import java.util.List;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.screen.CombustionGeneratorScreen;
import eu.teovidal.siliciumcraft.client.screen.AssemblyScreen;
import eu.teovidal.siliciumcraft.client.screen.MachineScreen;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.fabrication.AssemblyRecipe;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipes;
import eu.teovidal.siliciumcraft.recipe.CardAssemblyRecipe;
import eu.teovidal.siliciumcraft.recipe.RackModuleRecipe;
import eu.teovidal.siliciumcraft.recipe.ItemGuide;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

/**
 * Greffon JEI : montre au joueur ce que font les machines. Les recettes d'établi en JSON, JEI les trouve seul.
 *
 * <p>JEI est facultatif (décision D85). C'est lui qui cherche les classes annotées {@link JeiPlugin} et qui
 * les crée : sans JEI, rien ne charge jamais ce paquetage, et l'absence de ses classes ne gêne pas. Pour que
 * cela reste vrai, <b>aucune classe du mod ne doit importer ce paquetage</b>.
 */
@JeiPlugin
public final class SiliciumCraftJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "jei");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        ItemSubtypes.register(registration);
    }

    /**
     * Ajoute à la liste de JEI ce qui n'est pas dans l'onglet créatif : masques, cartes en cours de fabrication,
     * puces. Les étapes d'un wafer rempliraient des pages, et une carte ROM de démonstration n'a pas de programme.
     */
    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        registration.addExtraItemStacks(MachineRecipes.all().stream().flatMap(recipe -> recipe.results().stream())
                .filter(stack -> !stack.is(ModItems.WAFER.get()) && !stack.has(ModDataComponents.PROGRAM))
                .map(stack -> stack.copyWithCount(1)).toList());
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        List<MachineRecipe> recipes = MachineRecipes.all();
        for (MachineBlock machine : ModBlocks.fabricationMachines()) {
            boolean noted = recipes.stream()
                    .anyMatch(recipe -> recipe.kind() == machine.kind() && recipe.note().isPresent());
            registration.addRecipeCategories(new MachineRecipeCategory(machine, noted,
                    registration.getJeiHelpers().getGuiHelper()));
        }
        for (AssemblyMachineBlock machine : ModBlocks.assemblyMachines()) {
            registration.addRecipeCategories(new AssemblyRecipeCategory(machine,
                    registration.getJeiHelpers().getGuiHelper()));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        MachineRecipes.all().stream().collect(Collectors.groupingBy(MachineRecipe::kind))
                .forEach((kind, recipes) -> registration.addRecipes(MachineRecipeCategory.type(kind), recipes));
        for (AssemblyRecipe recipe : AssemblyRecipe.all()) {
            registration.addRecipes(AssemblyRecipeCategory.type(ModBlocks.assemblyOf(recipe.kind())), List.of(recipe));
        }
        registration.addRecipes(RecipeTypes.CRAFTING, CardAssemblyRecipe.examples());
        registration.addRecipes(RecipeTypes.CRAFTING, RackModuleRecipe.examples());
        for (ItemGuide guide : ItemGuide.all()) {
            registration.addIngredientInfo(guide.items(), VanillaTypes.ITEM_STACK, guide.text());
        }
    }

    /** Notion JEI, <b>catalyseur</b> : le bloc où se fait la recette, affiché à gauche de l'onglet. */
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (MachineBlock machine : ModBlocks.fabricationMachines()) {
            registration.addRecipeCatalyst(machine, MachineRecipeCategory.type(machine.kind()));
        }
        for (AssemblyMachineBlock machine : ModBlocks.assemblyMachines()) {
            registration.addRecipeCatalyst(machine, AssemblyRecipeCategory.type(machine));
        }
        registration.addRecipeCatalyst(ModItems.COMBUSTION_GENERATOR, RecipeTypes.FUELING);
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        for (MachineKind kind : MachineKind.values()) {
            registration.addRecipeTransferHandler(new MachineRecipeTransfer(kind));
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(MachineScreen.class, new MachineGuiHandler());
        registration.addGuiContainerHandler(AssemblyScreen.class, new AssemblyGuiHandler());
        Rect2i flame = CombustionGeneratorScreen.FUEL_BAR;
        registration.addRecipeClickArea(CombustionGeneratorScreen.class, flame.getX(), flame.getY(),
                flame.getWidth(), flame.getHeight(), RecipeTypes.FUELING);
    }
}
