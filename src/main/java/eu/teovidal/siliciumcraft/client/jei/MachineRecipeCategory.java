package eu.teovidal.siliciumcraft.client.jei;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.screen.InventionReportScreen;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Notion JEI, <b>catégorie</b> : un onglet du livre de recettes. Il y en a une par machine, disposée comme
 * l'écran de la machine : les entrées et les sorties sur la première ligne, les matières sur la seconde,
 * puis la durée, la tension et la puissance.
 */
final class MachineRecipeCategory extends AbstractRecipeCategory<MachineRecipe> {

    /** Tension, puissance et durée ; puis « non consommé ». */
    static final String SUPPLY_KEY = "recipe.siliciumcraft.supply";
    static final String KEPT_KEY = "recipe.siliciumcraft.kept";

    private static final int WIDTH = 160;
    private static final int SLOT_SPACING = 18;
    /** Une case est dessinée 1 pixel autour de son contenu. */
    private static final int FIRST_SLOT = 1;
    private static final int MATERIALS_Y = FIRST_SLOT + SLOT_SPACING + 3;
    private static final int ARROW_X = 62;
    private static final int OUTPUT_X = 94;
    private static final int TEXT_GAP = 4;
    private static final int LINE_HEIGHT = 10;
    private static final int NOTE_LINES = 2;
    private static final int TEXT_COLOR = 0xFF505050;
    /** La flèche avance à la vitesse de la machine, dans ces limites : 3 minutes sembleraient immobiles. */
    private static final int MIN_ARROW_TICKS = 20;
    private static final int MAX_ARROW_TICKS = 200;

    /** Un type de recette JEI par machine : c'est lui qui relie l'onglet, les fiches et le bloc. */
    private static final Map<MachineKind, RecipeType<MachineRecipe>> TYPES = new EnumMap<>(MachineKind.class);

    static {
        for (MachineKind kind : MachineKind.values()) {
            TYPES.put(kind, RecipeType.create(SiliciumCraft.MODID, kind.getSerializedName(), MachineRecipe.class));
        }
    }

    private final int textY;

    /** @param noted vrai si une fiche de cette machine porte une précision à écrire */
    MachineRecipeCategory(MachineBlock machine, boolean noted, IGuiHelper helper) {
        super(type(machine.kind()), machine.getName(), helper.createDrawableItemLike(machine), WIDTH,
                textY(machine.kind()) + LINE_HEIGHT * (noted ? 1 + NOTE_LINES : 1));
        this.textY = textY(machine.kind());
    }

    static RecipeType<MachineRecipe> type(MachineKind kind) {
        return TYPES.get(kind);
    }

    private static int textY(MachineKind kind) {
        return (kind.materialSlots() > 0 ? MATERIALS_Y : FIRST_SLOT) + SLOT_SPACING + TEXT_GAP;
    }

    /**
     * Pose les cases. L'ordre compte : {@link MachineRecipeTransfer} associe la énième case d'entrée au énième
     * emplacement qu'il annonce, y compris les cases laissées vides.
     */
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MachineRecipe recipe, IFocusGroup focuses) {
        int firstRow = recipe.kind().inputSlots();
        for (int slot = 0; slot < Math.max(firstRow, recipe.inputs().size()); slot++) {
            boolean material = slot >= firstRow;
            addInput(builder, recipe.input(slot), FIRST_SLOT + (material ? slot - firstRow : slot) * SLOT_SPACING,
                    material ? MATERIALS_Y : FIRST_SLOT);
        }
        List<ItemStack> results = recipe.results();
        for (int i = 0; i < results.size(); i++) {
            builder.addOutputSlot(OUTPUT_X + i * SLOT_SPACING, FIRST_SLOT).setStandardSlotBackground()
                    .addItemStack(results.get(i));
        }
    }

    /** Un plan ou un jeu de masques n'est pas consommé : pour JEI c'est un catalyseur, comme la machine. */
    private static void addInput(IRecipeLayoutBuilder builder, MachineRecipe.Input input, int x, int y) {
        IRecipeSlotBuilder slot = builder
                .addSlot(input.kept() ? RecipeIngredientRole.CATALYST : RecipeIngredientRole.INPUT, x, y)
                .setStandardSlotBackground().addItemStacks(input.choices());
        if (input.kept()) {
            slot.addRichTooltipCallback((view, tooltip) ->
                    tooltip.add(Component.translatable(KEPT_KEY).withStyle(ChatFormatting.GOLD)));
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, MachineRecipe recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrowWidget(
                Mth.clamp((int) recipe.ticks(), MIN_ARROW_TICKS, MAX_ARROW_TICKS)).setPosition(ARROW_X, FIRST_SLOT);
        String duration = (recipe.atLeast() ? "≥ " : "") + EngineeringFormat.format(recipe.ticks() / SharedConstants.TICKS_PER_SECOND, "s",
                InventionReportScreen.locale());
        builder.addText(Component.translatable(SUPPLY_KEY, duration, Math.round(recipe.kind().nominalV()),
                        Math.round(recipe.kind().nominalW())), WIDTH, LINE_HEIGHT)
                .setPosition(0, textY).setColor(TEXT_COLOR);
        recipe.note().ifPresent(note -> builder.addText(note, WIDTH, NOTE_LINES * LINE_HEIGHT)
                .setPosition(0, textY + LINE_HEIGHT).setColor(TEXT_COLOR));
    }
}
