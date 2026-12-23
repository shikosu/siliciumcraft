package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyStatus;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.SeriesRecipe;
import eu.teovidal.siliciumcraft.menu.AssemblyMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Écran des machines de la ligne de montage : sélecteur Manuel / Distance, ordre, état et matières. */
public class AssemblyScreen extends AbstractContainerScreen<AssemblyMenu> implements TutorialSubject {

    /** Mêmes mots que pour le bras robotisé. */
    private static final String CONTROL = "screen.siliciumcraft.robotic_arm.";
    private static final String KEY = "screen.siliciumcraft.assembly.";
    private static final String SERIES = KEY + "series.";
    private static final int HINT_WIDTH = 180;

    private static final int MARGIN = 8;
    private static final int BUTTON_Y = 17;
    private static final int BUTTON_HEIGHT = 14;
    private static final int MODE_WIDTH = 72;
    private static final int CYCLE_X = 84;
    private static final int CYCLE_WIDTH = 48;
    private static final int CHIPS_X = 136;
    private static final int CHIPS_WIDTH = 32;
    private static final int TEMPERATURE_Y = BUTTON_Y + 3;
    private static final int STATUS_Y = 57;
    private static final int LINE_HEIGHT = 10;
    private static final int LOT_SIZE = 16;
    /** Barre de progression, depuis le coin de la fenêtre. */
    public static final Rect2i PROGRESS_BAR = new Rect2i(56, AssemblyMenu.TOP_SLOTS_Y + 4, 60, 8);

    private final PartsPanel parts;
    private Button mode;
    private Button cycle;
    /** Boîtier des petites puces ; {@code null} pour les machines qui n'ont pas ce réglage. */
    @Nullable
    private Button smallChips;

    public AssemblyScreen(AssemblyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = AssemblyMenu.WIDTH;
        this.imageHeight = menu.height();
        this.inventoryLabelY = menu.playerInventoryY() - 11;
        this.parts = new PartsPanel(menu::required, menu::owned, menu::planStack, menu::share,
                menu.kind().chipBox());
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.assemblyOf(menu.kind());
    }

    @Override
    protected void init() {
        super.init();
        mode = addRenderableWidget(Button.builder(Component.empty(), button -> press(AssemblyMenu.BUTTON_MODE))
                .bounds(leftPos + MARGIN, topPos + BUTTON_Y, MODE_WIDTH, BUTTON_HEIGHT).build());
        cycle = addRenderableWidget(Button.builder(Component.empty(), button -> press(AssemblyMenu.BUTTON_CYCLE))
                .bounds(leftPos + CYCLE_X, topPos + BUTTON_Y, CYCLE_WIDTH, BUTTON_HEIGHT).build());
        smallChips = menu.kind() != AssemblyKind.PICK_AND_PLACE ? null : addRenderableWidget(
                Button.builder(Component.empty(), button -> press(AssemblyMenu.BUTTON_SMALL_CHIPS))
                        .bounds(leftPos + CHIPS_X, topPos + BUTTON_Y, CHIPS_WIDTH, BUTTON_HEIGHT).build());
        containerTick();
    }

    /** Le serveur exécute le clic : l'écran ne fait que le lui transmettre. */
    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        mode.setMessage(Component.translatable(CONTROL + (menu.isRemote() ? "remote" : "manual")));
        cycle.setMessage(Component.translatable(!menu.kind().isHeated() ? CONTROL + "cycle"
                : KEY + (menu.isSwitchedOn() ? "switch_off" : "switch_on")));
        cycle.active = !menu.isRemote();
        if (smallChips != null) {
            ChipPackage box = menu.isLeavingSmallChips() ? ChipPackage.DIP : ChipPackage.QFP;
            smallChips.setMessage(Component.literal(box.name()));
            smallChips.setTooltip(Tooltip.create(
                    Component.translatable(KEY + "small_chips." + box.name().toLowerCase(Locale.ROOT))));
        }
    }

    /** @return le volet des composants ; vide quand il n'est pas affiché */
    public Optional<Rect2i> partsPanel() {
        return parts.area(leftPos + imageWidth, topPos);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            String hint = menu.kind().isSeries() ? hint(hoveredSlot.index)
                    : menu.kind().isPodMachine() ? lotHint(hoveredSlot.index) : null;
            if (hint != null) {
                graphics.renderTooltip(font, font.split(Component.translatable(hint), HINT_WIDTH), mouseX, mouseY);
            }
        }
        ItemStack lot = menu.lot();
        if (!lot.isEmpty() && isHovering(AssemblyMenu.LOT_X, AssemblyMenu.TOP_SLOTS_Y, LOT_SIZE, LOT_SIZE, mouseX,
                mouseY)) {
            graphics.renderTooltip(font, lot, mouseX, mouseY);
        }
    }

    /** @return ce qui se met dans cet emplacement vide d'une machine à lots */
    @Nullable
    private String lotHint(int slot) {
        AssemblyKind kind = menu.kind();
        String group = slot >= kind.slotCount() ? null
                : slot == AssemblyKind.PANEL_SLOT ? "input"
                : slot == kind.outputSlot() ? "output"
                : slot > kind.outputSlot() ? slot == kind.slotCount() - 1 ? "scrap" : "chips"
                : kind.isLibrarySlot(slot) ? "library"
                : kind == AssemblyKind.PHOTO_CELL && slot == AssemblyKind.FIRST_SUPPLY_SLOT ? "optics" : "material";
        return group == null ? null : KEY + "lot.hint." + kind.getSerializedName() + "." + group;
    }

    /** @return ce qui se met dans cet emplacement vide d'une ligne de composants */
    @Nullable
    private String hint(int slot) {
        AssemblyKind kind = menu.kind();
        String group = slot >= kind.slotCount() ? null : slot == AssemblyKind.PANEL_SLOT ? "reel"
                : slot == AssemblyKind.FIRST_SUPPLY_SLOT ? "base." + kind.getSerializedName()
                : kind.isModelSlot(slot) ? "model" : kind.isMaterialSlot(slot) ? "material" : "product";
        return group == null ? null : SERIES + "hint." + group;
    }

    /** Sur un modèle : ce que demande une bobine, en rouge ce qui manque. */
    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot == null || !menu.kind().isModelSlot(hoveredSlot.index)) {
            return lines;
        }
        List<Component> all = new ArrayList<>(lines);
        SeriesRecipe.of(menu.kind(), stack).ifPresent(recipe -> {
            all.add(Component.translatable(SERIES + "needs", ReelContent.CAPACITY).withStyle(ChatFormatting.GRAY));
            for (SeriesRecipe.Material material : recipe.materials()) {
                all.add(Component.translatable(SERIES + "material", material.count(),
                                material.choices().get().getFirst().getHoverName())
                        .withStyle(menu.owned(material) < material.count() ? ChatFormatting.RED
                                : ChatFormatting.GREEN));
            }
        });
        return all;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        WindowStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        AssemblyKind kind = menu.kind();
        WindowStyle.slots(graphics, menu.slots, leftPos, topPos, kind.outputSlot(), kind.slotCount());
        WindowStyle.bar(graphics, leftPos + PROGRESS_BAR.getX(), topPos + PROGRESS_BAR.getY(),
                PROGRESS_BAR.getWidth(), PROGRESS_BAR.getHeight(), menu.progress());
        if (menu.kind().isPodMachine()) {
            graphics.renderItem(menu.lot(), leftPos + AssemblyMenu.LOT_X, topPos + AssemblyMenu.TOP_SLOTS_Y);
        }
        parts.renderBackground(graphics, leftPos + imageWidth, topPos);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        AssemblyStatus status = menu.status();
        Component text = switch (status) {
            case REFUSED -> status.text(InventionReportScreen.issueText(
                    new ErcIssue(menu.refusal(), new GridPoint(0, 0), "")));
            case NO_POWER -> status.text(Math.round(menu.kind().nominalV()), Math.round(menu.kind().nominalW()));
            default -> status.text();
        };
        List<FormattedCharSequence> lines = font.split(text, imageWidth - 2 * MARGIN);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), MARGIN, STATUS_Y + i * LINE_HEIGHT,
                    status.isFault() ? WindowStyle.ERROR_TEXT : WindowStyle.TEXT, false);
        }
        if (menu.kind().isHeated()) {
            String temperature = menu.temperatureC() + " °C";
            graphics.drawString(font, temperature, imageWidth - MARGIN - font.width(temperature), TEMPERATURE_Y,
                    WindowStyle.TEXT, false);
        }
        parts.renderLabels(graphics, font, imageWidth);
    }
}
