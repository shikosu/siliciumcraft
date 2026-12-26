package eu.teovidal.siliciumcraft.recipe;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModRecipes;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/**
 * Montage d'un module de rack : carte assemblée + fiche d'invention audio du même schéma + façade. La fiche reste dans
 * la grille.
 */
public class RackModuleRecipe extends CustomRecipe {

    private static final int INGREDIENTS = 3;

    public RackModuleRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** @return la fiche montrée par JEI ; dans la grille, c'est {@link #matches} qui décide */
    public static List<RecipeHolder<CraftingRecipe>> examples() {
        NonNullList<Ingredient> grid = NonNullList.of(Ingredient.EMPTY, Ingredient.of(ModItems.PCB),
                Ingredient.of(ModItems.INVENTION_SHEET), Ingredient.of(ModTags.RACK_FACEPLATES));
        return List.of(new RecipeHolder<>(ModItems.RACK_MODULE.getId().withPrefix("rack_assembly/"),
                new ShapelessRecipe("", CraftingBookCategory.MISC, ModItems.RACK_MODULE.toStack(), grid)));
    }

    /** La fiche de la grille et son rang. */
    private record Sheet(int slot, AudioInvention invention) {
    }

    private static Optional<Sheet> match(CraftingInput input) {
        SchematicDesign board = null;
        Sheet sheet = null;
        boolean faceplate = false;
        int count = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            count++;
            if (stack.is(ModItems.PCB) && !stack.has(ModDataComponents.LOGIC)) {
                board = stack.get(ModDataComponents.SCHEMATIC);
            } else if (stack.is(ModItems.INVENTION_SHEET) && stack.has(ModDataComponents.AUDIO_INVENTION)) {
                sheet = new Sheet(slot, stack.get(ModDataComponents.AUDIO_INVENTION));
            } else if (stack.is(ModTags.RACK_FACEPLATES)) {
                faceplate = true;
            }
        }
        if (count != INGREDIENTS || board == null || sheet == null || !faceplate
                || !board.sameCircuit(sheet.invention().design())) {
            return Optional.empty();
        }
        return Optional.of(sheet);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return match(input).isPresent();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return match(input).map(sheet -> {
            ItemStack module = ModItems.RACK_MODULE.toStack();
            module.set(ModDataComponents.AUDIO_INVENTION, sheet.invention());
            return module;
        }).orElse(ItemStack.EMPTY);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        match(input).ifPresent(sheet -> remaining.set(sheet.slot(), input.getItem(sheet.slot()).copyWithCount(1)));
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= INGREDIENTS;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.RACK_MODULE.get();
    }
}
