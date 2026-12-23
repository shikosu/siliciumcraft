package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Écran des machines de fabrication, entièrement dessiné par code. */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> {

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int OUTPUT_BORDER = 0xFFB87333;
    private static final int BAR_BACKGROUND = 0xFF373737;
    private static final int BAR_FILL = 0xFF3FA34D;
    private static final int TEXT = 0x404040;
    private static final int ERROR_TEXT = 0xA01010;

    private static final int BAR_X = 68;
    private static final int BAR_Y = 27;
    private static final int BAR_WIDTH = 58;
    private static final int BAR_HEIGHT = 8;
    private static final int STATUS_Y = 45;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;
    private static final int PARTS_WIDTH = 92;
    private static final int PARTS_GAP = 2;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MachineMenu.WIDTH;
        this.imageHeight = menu.height();
        this.inventoryLabelY = menu.playerInventoryY() - 11;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        int machineSlots = menu.kind().slotCount();
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            int border = i >= menu.kind().outputSlot() && i < machineSlots ? OUTPUT_BORDER : SHADOW;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, border);
            graphics.fill(x, y, x + 17, y + 17, LIGHT);
            graphics.fill(x, y, x + 16, y + 16, SLOT_BACKGROUND);
        }
        int x = leftPos + BAR_X;
        int y = topPos + BAR_Y;
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, BAR_BACKGROUND);
        int filled = Math.round(Math.min(1.0F, menu.progress()) * (BAR_WIDTH - 2));
        graphics.fill(x + 1, y + 1, x + 1 + filled, y + BAR_HEIGHT - 1, BAR_FILL);
        int lines = requiredKinds();
        if (lines > 0) {
            panel(graphics, leftPos + imageWidth + PARTS_GAP, topPos, PARTS_WIDTH,
                    (lines + 1) * LINE_HEIGHT + 2 * MARGIN);
        }
    }

    private static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, SHADOW);
        graphics.fill(x, y, x + width - 2, y + height - 2, LIGHT);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL);
    }

    private int requiredKinds() {
        int count = 0;
        for (int i = 0; i < ModItems.components().size(); i++) {
            count += menu.required(i) > 0 ? 1 : 0;
        }
        return count;
    }

    /** Coordonnées relatives au coin de la fenêtre. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        MachineStatus status = menu.status();
        int color = status == MachineStatus.REFUSED || status == MachineStatus.MISMATCH
                || status == MachineStatus.BAD_PLAN || status == MachineStatus.UNKNOWN_STACK
                || status == MachineStatus.WRONG_TIER ? ERROR_TEXT : TEXT;
        List<FormattedCharSequence> lines = font.split(statusText(status), imageWidth - 2 * MARGIN);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), MARGIN + 2, STATUS_Y + i * LINE_HEIGHT, color, false);
        }
        if (requiredKinds() == 0) {
            return;
        }
        int x = imageWidth + PARTS_GAP + MARGIN;
        int y = MARGIN;
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.machine.parts"), x, y, TEXT, false);
        for (int i = 0; i < ModItems.components().size(); i++) {
            if (menu.required(i) > 0) {
                y += LINE_HEIGHT;
                graphics.drawString(font, ModItems.components().get(i).getId().getPath() + " "
                                + menu.owned(i) + "/" + menu.required(i), x, y,
                        menu.owned(i) < menu.required(i) ? ERROR_TEXT : TEXT, false);
            }
        }
    }

    private Component statusText(MachineStatus status) {
        String key = "screen.siliciumcraft.machine.status." + status.name().toLowerCase(Locale.ROOT);
        return status == MachineStatus.REFUSED
                ? Component.translatable(key, InventionReportScreen.issueText(
                        new ErcIssue(menu.refusal(), new GridPoint(0, 0), "")))
                : Component.translatable(key);
    }
}
