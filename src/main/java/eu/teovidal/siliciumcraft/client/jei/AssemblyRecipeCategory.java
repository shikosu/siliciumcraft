package eu.teovidal.siliciumcraft.client.jei;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.fabrication.AssemblyRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.world.item.ItemStack;

/** Onglet d'une machine de la ligne de montage : ce qui entre, ce qui sort, et une précision. */
final class AssemblyRecipeCategory extends AbstractRecipeCategory<AssemblyRecipe> {

    private static final int WIDTH = 160;
    private static final int HEIGHT = 44;
    private static final int SLOT_SPACING = 18;
    private static final int SLOT_Y = 1;
    private static final int ARROW_X = 62;
    private static final int OUTPUT_X = 94;
    private static final int ARROW_TICKS = 60;
    private static final int TEXT_Y = 23;
    private static final int TEXT_COLOR = 0xFF505050;

    AssemblyRecipeCategory(AssemblyMachineBlock machine, IGuiHelper helper) {
        super(type(machine), machine.getName(), helper.createDrawableItemLike(machine), WIDTH, HEIGHT);
    }

    static RecipeType<AssemblyRecipe> type(AssemblyMachineBlock machine) {
        return RecipeType.create(SiliciumCraft.MODID, machine.kind().getSerializedName(), AssemblyRecipe.class);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AssemblyRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.inputs().size(); i++) {
            MachineRecipeCategory.addInput(builder, recipe.inputs().get(i), 1 + i * SLOT_SPACING, SLOT_Y);
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            ItemStack result = recipe.results().get(i);
            builder.addOutputSlot(OUTPUT_X + i * SLOT_SPACING, SLOT_Y).setStandardSlotBackground()
                    .addItemStack(result);
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, AssemblyRecipe recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrowWidget(ARROW_TICKS).setPosition(ARROW_X, SLOT_Y);
        builder.addText(recipe.note(), WIDTH, HEIGHT - TEXT_Y).setPosition(0, TEXT_Y).setColor(TEXT_COLOR);
    }
}
