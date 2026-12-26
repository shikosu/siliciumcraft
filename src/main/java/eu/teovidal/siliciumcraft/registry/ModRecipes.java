package eu.teovidal.siliciumcraft.registry;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.recipe.CardAssemblyRecipe;
import eu.teovidal.siliciumcraft.recipe.RackModuleRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Recettes du mod qui ont leur propre règle. */
public final class ModRecipes {

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, SiliciumCraft.MODID);

    /** Montage et démontage des puces sur les cartes. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<CardAssemblyRecipe>>
            CARD_ASSEMBLY = SERIALIZERS.register("card_assembly",
                    () -> new SimpleCraftingRecipeSerializer<>(CardAssemblyRecipe::new));

    /** Montage d'un module de rack. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<RackModuleRecipe>>
            RACK_MODULE = SERIALIZERS.register("rack_module",
                    () -> new SimpleCraftingRecipeSerializer<>(RackModuleRecipe::new));

    private ModRecipes() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        SERIALIZERS.register(modEventBus);
    }
}
