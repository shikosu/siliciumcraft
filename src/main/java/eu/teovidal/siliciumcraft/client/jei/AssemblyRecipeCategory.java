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
    private static final int SLOT_SPACING = 18;
    /** Entrées par rangée, à gauche de la flèche. */
    private static final int COLUMNS = 3;
    /** Trois lignes de texte. */
    private static final int TEXT_HEIGHT = 32;
    private static final int SLOT_Y = 1;
    private static final int ARROW_X = 62;
    private static final int OUTPUT_X = 94;
    private static final int ARROW_TICKS = 60;
    /** Sous la dernière rangée. */
    private static final int TEXT_MARGIN = 4;
    private static final int TEXT_COLOR = 0xFF505050;

    /** Rangées d'entrées, sur la page la plus fournie de cette machine. */
    private final int rows;

    AssemblyRecipeCategory(AssemblyMachineBlock machine, IGuiHelper helper) {
        this(machine, helper, AssemblyRecipe.all().stream().filter(recipe -> recipe.kind() == machine.kind())
                .mapToInt(recipe -> Math.ceilDiv(recipe.inputs().size(), COLUMNS)).max().orElse(1));
    }

    private AssemblyRecipeCategory(AssemblyMachineBlock machine, IGuiHelper helper, int rows) {
        super(type(machine), machine.getName(), helper.createDrawableItemLike(machine), WIDTH,
                rows * SLOT_SPACING + TEXT_MARGIN + TEXT_HEIGHT);
        this.rows = rows;
    }

    static RecipeType<AssemblyRecipe> type(AssemblyMachineBlock machine) {
        return RecipeType.create(SiliciumCraft.MODID, machine.kind().getSerializedName(), AssemblyRecipe.class);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AssemblyRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.inputs().size(); i++) {
            MachineRecipeCategory.addInput(builder, recipe.inputs().get(i), 1 + i % COLUMNS * SLOT_SPACING,
                    SLOT_Y + i / COLUMNS * SLOT_SPACING);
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
        builder.addText(recipe.note(), WIDTH, TEXT_HEIGHT).setPosition(0, rows * SLOT_SPACING + TEXT_MARGIN)
                .setColor(TEXT_COLOR);
    }
}
