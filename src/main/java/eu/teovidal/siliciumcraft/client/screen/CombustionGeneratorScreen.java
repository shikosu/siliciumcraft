package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.menu.CombustionGeneratorMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.ItemLike;

/** Écran du générateur à combustion, dessiné par code : foyer, jauge, tension et puissance. */
public class CombustionGeneratorScreen extends AbstractContainerScreen<CombustionGeneratorMenu> implements TutorialSubject {

    private static final int PANEL = 0xFFC6C6C6;
    private static final int SHADOW = 0xFF555555;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int BAR_BACKGROUND = 0xFF373737;
    private static final int BAR_FILL = 0xFFE08020;
    private static final int TEXT = 0x404040;

    private static final int BAR_X = 52;
    private static final int BAR_Y = 34;
    private static final int BAR_WIDTH = 100;
    private static final int BAR_HEIGHT = 8;
    /** Barre de combustible, depuis le coin de la fenêtre. */
    public static final Rect2i FUEL_BAR = new Rect2i(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT);
    private static final int OUTPUT_Y = 52;

    public CombustionGeneratorScreen(CombustionGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = CombustionGeneratorMenu.WIDTH;
        this.imageHeight = CombustionGeneratorMenu.HEIGHT;
        this.inventoryLabelY = CombustionGeneratorMenu.INVENTORY_Y - 11;
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.COMBUSTION_GENERATOR;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, SHADOW);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, PANEL);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, SHADOW);
            graphics.fill(x, y, x + 16, y + 16, SLOT_BACKGROUND);
        }
        int x = leftPos + BAR_X;
        int y = topPos + BAR_Y;
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, BAR_BACKGROUND);
        int filled = Math.round(menu.fuelLeft() * (BAR_WIDTH - 2));
        graphics.fill(x + 1, y + 1, x + 1 + filled, y + BAR_HEIGHT - 1, BAR_FILL);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.generator.output",
                menu.voltageV(), menu.powerW()), BAR_X, OUTPUT_Y, TEXT, false);
    }
}
