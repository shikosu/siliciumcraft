package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;


import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ItemLike;

/** Écran des machines de fabrication, entièrement dessiné par code. */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> implements TutorialSubject {

    private static final int BAR_X = 68;
    private static final int BAR_Y = 27;
    private static final int BAR_WIDTH = 58;
    private static final int BAR_HEIGHT = 8;
    /** Barre de progression, depuis le coin de la fenêtre. */
    public static final Rect2i PROGRESS_BAR = new Rect2i(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT);
    private static final int STATUS_Y = 45;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;

    private final PartsPanel parts;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MachineMenu.WIDTH;
        this.imageHeight = menu.height();
        this.inventoryLabelY = menu.playerInventoryY() - 11;
        this.parts = new PartsPanel(menu::required, menu::owned,
                () -> menu.slots.get(MachineKind.SECOND_SLOT).getItem(), UnaryOperator.identity(), null);
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.machineOf(menu.kind());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        WindowStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        MachineKind kind = menu.kind();
        WindowStyle.slots(graphics, menu.slots, leftPos, topPos, kind.outputSlot(), kind.slotCount());
        WindowStyle.bar(graphics, leftPos + BAR_X, topPos + BAR_Y, BAR_WIDTH, BAR_HEIGHT, menu.progress());
        parts.renderBackground(graphics, leftPos + imageWidth, topPos);
    }

    /** @return le volet des pièces à souder, à droite de la fenêtre ; vide quand il n'est pas affiché */
    public Optional<Rect2i> partsPanel() {
        return parts.area(leftPos + imageWidth, topPos);
    }

    /** Coordonnées relatives au coin de la fenêtre. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        MachineStatus status = menu.status();
        int color = status == MachineStatus.REFUSED || status == MachineStatus.MISMATCH
                || status == MachineStatus.BAD_PLAN || status == MachineStatus.UNKNOWN_STACK
                || status == MachineStatus.WRONG_TIER || status == MachineStatus.EMPTY_CARD
                || status == MachineStatus.PROGRAM_TOO_LARGE
                || status == MachineStatus.PROGRAM_MISSING ? WindowStyle.ERROR_TEXT : WindowStyle.TEXT;
        List<FormattedCharSequence> lines = font.split(statusText(status), imageWidth - 2 * MARGIN);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), MARGIN + 2, STATUS_Y + i * LINE_HEIGHT, color, false);
        }
        parts.renderLabels(graphics, font, imageWidth);
    }

    private Component statusText(MachineStatus status) {
        String key = "screen.siliciumcraft.machine.status." + status.name().toLowerCase(Locale.ROOT);
        return status == MachineStatus.REFUSED
                ? Component.translatable(key, InventionReportScreen.issueText(
                        new ErcIssue(menu.refusal(), new GridPoint(0, 0), "")))
                : Component.translatable(key);
    }
}
