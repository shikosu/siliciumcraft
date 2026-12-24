package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.HoistStatus;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.menu.HoistDockMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Écran de la station du chariot : son mode, ce qu'il fait, ce qu'il porte, et l'état du rail. */
public class HoistDockScreen extends AbstractContainerScreen<HoistDockMenu> implements TutorialSubject {

    private static final String KEY = "screen.siliciumcraft.hoist_dock.";
    private static final String CONTROL = "screen.siliciumcraft.robotic_arm.";

    private static final int WIDTH = 176;
    private static final int HEIGHT = 94;
    private static final int MARGIN = 8;
    private static final int BUTTON_Y = 17;
    private static final int BUTTON_HEIGHT = 14;
    private static final int MODE_WIDTH = 72;
    private static final int CYCLE_X = 84;
    private static final int CYCLE_WIDTH = 48;
    private static final int CARRIED_X = 150;
    private static final int CARRIED_Y = 21;
    private static final int STATUS_Y = 38;
    private static final int STOPS_Y = 64;
    private static final int LOTS_Y = 76;
    private static final int LINE_HEIGHT = 10;
    private static final int ICON_SIZE = 16;

    private Button mode;
    private Button cycle;

    public HoistDockScreen(HoistDockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.HOIST_DOCK;
    }

    @Override
    protected void init() {
        super.init();
        mode = addRenderableWidget(Button.builder(Component.empty(), button -> press(HoistDockMenu.BUTTON_MODE))
                .bounds(leftPos + MARGIN, topPos + BUTTON_Y, MODE_WIDTH, BUTTON_HEIGHT).build());
        cycle = addRenderableWidget(Button.builder(Component.translatable(CONTROL + "cycle"),
                        button -> press(HoistDockMenu.BUTTON_CYCLE))
                .bounds(leftPos + CYCLE_X, topPos + BUTTON_Y, CYCLE_WIDTH, BUTTON_HEIGHT).build());
        containerTick();
    }

    /** Le serveur exécute le clic : l'écran ne fait que le lui transmettre. */
    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        boolean remote = menu.dock() != null && menu.dock().isRemote();
        mode.setMessage(Component.translatable(CONTROL + (remote ? "remote" : "manual")));
        cycle.active = !remote;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ItemStack carried = carried();
        if (!carried.isEmpty() && isHovering(CARRIED_X, CARRIED_Y, ICON_SIZE, ICON_SIZE, mouseX, mouseY)) {
            graphics.renderTooltip(font, carried, mouseX, mouseY);
        }
    }

    private ItemStack carried() {
        return menu.dock() == null ? ItemStack.EMPTY : menu.dock().carried();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        WindowStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        graphics.fill(leftPos + CARRIED_X - 1, topPos + CARRIED_Y - 1, leftPos + CARRIED_X + ICON_SIZE + 1,
                topPos + CARRIED_Y + ICON_SIZE + 1, WindowStyle.SHADOW);
        graphics.renderItem(carried(), leftPos + CARRIED_X, topPos + CARRIED_Y);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, WindowStyle.TEXT, false);
        HoistDockBlockEntity dock = menu.dock();
        if (dock == null) {
            return;
        }
        HoistStatus status = dock.status();
        int y = STATUS_Y;
        for (FormattedCharSequence line : font.split(status.text(), imageWidth - 2 * MARGIN)) {
            graphics.drawString(font, line, MARGIN, y, status.isFault() ? WindowStyle.ERROR_TEXT : WindowStyle.TEXT,
                    false);
            y += LINE_HEIGHT;
        }
        graphics.drawString(font, Component.translatable(KEY + "stops", dock.stops()), MARGIN, STOPS_Y,
                WindowStyle.TEXT, false);
        Component lots = dock.maxLots() > 0 ? Component.translatable(KEY + "lots", dock.lots(), dock.maxLots())
                : Component.translatable(KEY + "lots.no_loop", dock.lots());
        graphics.drawString(font, lots, MARGIN, LOTS_Y, WindowStyle.TEXT, false);
    }
}
