package eu.teovidal.siliciumcraft.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.registry.ModRecipes;
import eu.teovidal.siliciumcraft.sim.computer.CardKind;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Montage des puces sur les cartes, dans la grille de fabrication, et l'inverse :
 * <ul>
 * <li>carte vierge + les puces qu'il lui faut, toutes identiques → carte montée ;</li>
 * <li>carte montée seule → carte vierge, les puces restent dans la grille.</li>
 * </ul>
 *
 * <p>Notion Minecraft, <b>recette spéciale</b> : quand le résultat dépend des données des ingrédients, une
 * recette JSON ne suffit pas ; on écrit la règle en Java, et le JSON se réduit à son nom.
 */
public class CardAssemblyRecipe extends CustomRecipe {

    public CardAssemblyRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** La carte de la grille, et les autres piles. */
    private record Contents(int cardSlot, ItemStack card, CardKind kind, List<ItemStack> others) {
    }

    private static Optional<Contents> contents(CraftingInput input) {
        int cardSlot = -1;
        CardKind kind = null;
        List<ItemStack> others = new ArrayList<>();
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Optional<CardKind> card = CardStacks.kind(stack);
            if (card.isPresent() && cardSlot < 0) {
                cardSlot = slot;
                kind = card.get();
            } else {
                others.add(stack);
            }
        }
        return cardSlot < 0 ? Optional.empty()
                : Optional.of(new Contents(cardSlot, input.getItem(cardSlot), kind, others));
    }

    private static boolean assembles(Contents grid) {
        return grid.kind().chips() > 0 && grid.others().size() == grid.kind().chips()
                && CardStacks.chips(grid.card()).isEmpty()
                && grid.others().stream().allMatch(chip -> CardStacks.fits(grid.kind(), chip)
                        && ItemStack.isSameItemSameComponents(chip, grid.others().getFirst()));
    }

    /** Des puces différentes (commande) ne tiendraient pas dans la case de la carte : on ne démonte pas. */
    private static boolean dismounts(Contents grid) {
        List<ItemStack> chips = CardStacks.chips(grid.card());
        return grid.others().isEmpty() && !chips.isEmpty()
                && chips.stream().allMatch(chip -> ItemStack.isSameItemSameComponents(chip, chips.getFirst()));
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return contents(input).filter(grid -> assembles(grid) || dismounts(grid)).isPresent();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return contents(input).map(grid -> assembles(grid) ? CardStacks.mount(grid.card(), grid.others())
                : dismounts(grid) ? CardStacks.dismount(grid.card()) : ItemStack.EMPTY).orElse(ItemStack.EMPTY);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        contents(input).filter(CardAssemblyRecipe::dismounts).ifPresent(grid -> {
            List<ItemStack> chips = CardStacks.chips(grid.card());
            remaining.set(grid.cardSlot(), chips.getFirst().copyWithCount(chips.size()));
        });
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CARD_ASSEMBLY.get();
    }
}
