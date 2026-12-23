package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.block.industry.ArmMove;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.menu.RoboticArmMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Écran d'un bras robotisé : sélecteur Manuel / Distance, bouton Cycle, état, et la liste des mouvements
 * appris. Chaque ligne montre la prise, la dépose et le filtre.
 */
public class RoboticArmScreen extends AbstractContainerScreen<RoboticArmMenu> implements TutorialSubject {

    private static final String KEY = "screen.siliciumcraft.robotic_arm.";

    private static final int PANEL = 0xFFC6C6C6;
    private static final int SHADOW = 0xFF555555;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int ROW_BACKGROUND = 0xFFB4B4B4;
    private static final int HIGHLIGHT = 0x80FFFFFF;
    private static final int TEXT = 0x404040;
    private static final int FORGET_TEXT = 0xA02020;

    private static final int MARGIN = 8;
    private static final int BUTTON_Y = 17;
    private static final int BUTTON_HEIGHT = 14;
    private static final int MODE_WIDTH = 78;
    private static final int CYCLE_X = 90;
    private static final int CYCLE_WIDTH = 56;
    private static final int STATUS_Y = 35;

    /** Deux colonnes de trois mouvements. */
    private static final int ROWS_Y = 46;
    private static final int ROW_HEIGHT = 18;
    private static final int ROW_WIDTH = 79;
    private static final int COLUMN_SPACING = 81;
    private static final int ROWS_PER_COLUMN = 3;
    private static final int PICK_X = 10;
    private static final int ARROW_X = 27;
    private static final int PLACE_X = 33;
    private static final int FILTER_X = 52;
    private static final int FORGET_X = 71;

    private Button mode;
    private Button cycle;

    public RoboticArmScreen(RoboticArmMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = RoboticArmMenu.WIDTH;
        this.imageHeight = RoboticArmMenu.HEIGHT;
        this.inventoryLabelY = RoboticArmMenu.PLAYER_INVENTORY_Y - 11;
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.ROBOTIC_ARM;
    }

    @Override
    protected void init() {
        super.init();
        mode = addRenderableWidget(Button.builder(Component.empty(), button -> press(RoboticArmMenu.BUTTON_MODE))
                .bounds(leftPos + MARGIN, topPos + BUTTON_Y, MODE_WIDTH, BUTTON_HEIGHT).build());
        cycle = addRenderableWidget(Button.builder(Component.translatable(KEY + "cycle"),
                        button -> press(RoboticArmMenu.BUTTON_CYCLE))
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
        boolean remote = menu.arm() != null && menu.arm().isRemote();
        mode.setMessage(Component.translatable(KEY + (remote ? "remote" : "manual")));
        cycle.active = !remote;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        rowTooltip(graphics, mouseX, mouseY);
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
        RoboticArmBlockEntity arm = menu.arm();
        if (arm == null) {
            return;
        }
        List<ArmMove> moves = arm.moves();
        for (int i = 0; i < moves.size(); i++) {
            ArmMove move = moves.get(i);
            int x = leftPos + rowX(i);
            int y = topPos + rowY(i);
            graphics.fill(x, y, x + ROW_WIDTH, y + ROW_HEIGHT - 1, ROW_BACKGROUND);
            graphics.drawString(font, String.valueOf(i + 1), x + 2, y + 5, TEXT, false);
            graphics.renderItem(icon(arm, move.pick()), x + PICK_X, y);
            graphics.drawString(font, "›", x + ARROW_X, y + 5, TEXT, false);
            graphics.renderItem(icon(arm, move.place()), x + PLACE_X, y);
            graphics.fill(x + FILTER_X, y, x + FILTER_X + 16, y + 16, SLOT_BACKGROUND);
            graphics.renderItem(move.filter(), x + FILTER_X, y);
            if (isOver(i, FILTER_X, 16, mouseX, mouseY)) {
                graphics.fill(x + FILTER_X, y, x + FILTER_X + 16, y + 16, HIGHLIGHT);
            }
            graphics.drawString(font, "×", x + FORGET_X, y + 5, FORGET_TEXT, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        RoboticArmBlockEntity arm = menu.arm();
        if (arm == null) {
            return;
        }
        graphics.drawString(font, arm.status().text(), MARGIN, STATUS_Y, TEXT, false);
        if (arm.moves().isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable(KEY + "how_to_teach"), MARGIN, ROWS_Y + 2,
                    imageWidth - 2 * MARGIN, TEXT);
        }
    }

    private static ItemStack icon(RoboticArmBlockEntity arm, BlockPos offset) {
        return new ItemStack(arm.getLevel().getBlockState(arm.getBlockPos().offset(offset)).getBlock());
    }

    private static int rowX(int index) {
        return MARGIN - 1 + index / ROWS_PER_COLUMN * COLUMN_SPACING;
    }

    private static int rowY(int index) {
        return ROWS_Y + index % ROWS_PER_COLUMN * ROW_HEIGHT;
    }

    private boolean isOver(int index, int offsetX, int width, double mouseX, double mouseY) {
        return isHovering(rowX(index) + offsetX, rowY(index), width, ROW_HEIGHT - 2, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int moves = menu.arm() == null ? 0 : menu.arm().moves().size();
        for (int i = 0; i < moves; i++) {
            if (isOver(i, FILTER_X, 16, mouseX, mouseY)) {
                press(RoboticArmMenu.BUTTON_FILTER + i);
                return true;
            }
            if (isOver(i, FORGET_X - 1, 8, mouseX, mouseY)) {
                press(RoboticArmMenu.BUTTON_FORGET + i);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void rowTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int moves = menu.arm() == null ? 0 : menu.arm().moves().size();
        for (int i = 0; i < moves; i++) {
            ItemStack filter = menu.arm().moves().get(i).filter();
            if (isOver(i, FILTER_X, 16, mouseX, mouseY)) {
                graphics.renderTooltip(font, filter.isEmpty() ? Component.translatable(KEY + "filter")
                        : filter.getHoverName(), mouseX, mouseY);
            } else if (isOver(i, FORGET_X - 1, 8, mouseX, mouseY)) {
                graphics.renderTooltip(font, Component.translatable(KEY + "forget"), mouseX, mouseY);
            }
        }
    }
}
