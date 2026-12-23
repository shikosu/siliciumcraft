package eu.teovidal.siliciumcraft.client.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlock;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity.MachineLine;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.menu.SupervisionMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.industry.ProductionOrder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ItemLike;

/**
 * Écran du poste de supervision. À gauche, quatre plans et leur commande ; à droite, les machines du réseau et
 * leur état, à faire défiler à la molette.
 */
public class SupervisionScreen extends AbstractContainerScreen<SupervisionMenu> implements TutorialSubject {

    private static final String ELLIPSIS = "…";
    private static final String KEY = "screen.siliciumcraft.supervision_station.";

    private static final int MINUS_X = 28;
    private static final int COUNT_X = 41;
    private static final int COUNT_WIDTH = 52;
    private static final int PLUS_X = COUNT_X + COUNT_WIDTH + 1;
    private static final int START_X = PLUS_X + 14;
    private static final int STEP_WIDTH = 12;
    private static final int START_WIDTH = 18;
    private static final int BUTTON_HEIGHT = 12;
    private static final int BAR_OFFSET_Y = 13;
    private static final int BAR_HEIGHT = 4;

    private static final int LIST_X = 134;
    private static final int LIST_Y = 19;
    private static final int LIST_WIDTH = SupervisionMenu.WIDTH - LIST_X - 8;
    private static final int ROW_HEIGHT = 12;
    private static final int VISIBLE_ROWS = 8;
    private static final int LIST_BACKGROUND = 0xFF1E2A22;
    private static final int LIST_TEXT = 0x9FE8B0;
    private static final float ICON_SCALE = 0.625F;
    private static final int TEXT_OFFSET_X = 13;

    private final List<Button> starts = new ArrayList<>();
    private int scroll;

    public SupervisionScreen(SupervisionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = SupervisionMenu.WIDTH;
        this.imageHeight = SupervisionMenu.HEIGHT;
        this.inventoryLabelX = SupervisionMenu.PLAYER_INVENTORY_X;
        this.inventoryLabelY = SupervisionMenu.PLAYER_INVENTORY_Y - 11;
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.SUPERVISION_STATION;
    }

    @Override
    protected void init() {
        super.init();
        starts.clear();
        for (int i = 0; i < SupervisionStationBlockEntity.PLANS; i++) {
            int plan = i;
            int y = topPos + rowY(i);
            addRenderableWidget(Button.builder(Component.literal("−"), button -> step(plan, -1))
                    .bounds(leftPos + MINUS_X, y, STEP_WIDTH, BUTTON_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal("+"), button -> step(plan, 1))
                    .bounds(leftPos + PLUS_X, y, STEP_WIDTH, BUTTON_HEIGHT).build());
            starts.add(addRenderableWidget(Button.builder(Component.empty(),
                            button -> press(SupervisionMenu.toggleButton(plan)))
                    .bounds(leftPos + START_X, y, START_WIDTH, BUTTON_HEIGHT).build()));
        }
        containerTick();
    }

    private static int rowY(int plan) {
        return SupervisionMenu.PLANS_Y + plan * SupervisionMenu.PLAN_SPACING - 1;
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    /** Une carte de plus ou de moins ; dix avec Maj, cent avec Ctrl. */
    private void step(int plan, int sign) {
        press(SupervisionMenu.stepButton(plan, sign * (hasControlDown() ? 100 : hasShiftDown() ? 10 : 1)));
    }

    private ProductionOrder order(int plan) {
        return menu.station() == null ? ProductionOrder.NONE : menu.station().order(plan);
    }

    private List<MachineLine> machines() {
        return menu.station() == null ? List.of() : menu.station().machines();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        for (int i = 0; i < starts.size(); i++) {
            starts.get(i).setMessage(Component.literal(order(i).active() ? "■" : "▶"));
            starts.get(i).active = menu.slots.get(i).hasItem() && order(i).requested() > 0;
        }
        scroll = Math.clamp(scroll, 0, Math.max(0, machines().size() - VISIBLE_ROWS));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int turn = (int) Math.signum(scrollY);
        for (int i = 0; i < SupervisionStationBlockEntity.PLANS; i++) {
            if (turn != 0 && isHovering(MINUS_X, rowY(i), PLUS_X + STEP_WIDTH - MINUS_X, BUTTON_HEIGHT,
                    mouseX, mouseY)) {
                step(i, turn);
                return true;
            }
        }
        if (isHovering(LIST_X, LIST_Y, LIST_WIDTH, VISIBLE_ROWS * ROW_HEIGHT, mouseX, mouseY)) {
            scroll = Math.clamp(scroll - turn, 0, Math.max(0, machines().size() - VISIBLE_ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        for (int i = 0; i < SupervisionStationBlockEntity.PLANS; i++) {
            if (isHovering(COUNT_X, rowY(i), COUNT_WIDTH, BAR_OFFSET_Y + BAR_HEIGHT, mouseX, mouseY)) {
                ProductionOrder order = order(i);
                String unit = SupervisionStationBlockEntity.isMasks(menu.slots.get(i).getItem()) ? ".wafers" : "";
                boolean interrupted = !order.active() && order.started() > 0 && !order.isDone();
                graphics.renderComponentTooltip(font, List.of(
                        Component.translatable(KEY + "count" + unit, order.requested(), order.started(),
                                order.finished()),
                        Component.translatable(KEY + (interrupted ? "interrupted" : "steps") + unit)), mouseX, mouseY);
            }
        }
        for (int row = 0; row < Math.min(VISIBLE_ROWS, machines().size() - scroll); row++) {
            if (isHovering(LIST_X, LIST_Y + row * ROW_HEIGHT, LIST_WIDTH, ROW_HEIGHT - 1, mouseX, mouseY)) {
                MachineLine line = machines().get(scroll + row);
                graphics.renderComponentTooltip(font, List.of(line.icon().getHoverName(), line.report()), mouseX,
                        mouseY);
                break; // isHovering déborde d'un pixel : au bord, deux lignes voisines répondraient
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        WindowStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        WindowStyle.slots(graphics, menu.slots, leftPos, topPos, 0, 0);
        for (int i = 0; i < SupervisionStationBlockEntity.PLANS; i++) {
            ProductionOrder order = order(i);
            WindowStyle.bar(graphics, leftPos + MINUS_X, topPos + rowY(i) + BAR_OFFSET_Y,
                    START_X + START_WIDTH - MINUS_X, BAR_HEIGHT,
                    order.requested() == 0 ? 0 : (float) order.finished() / order.requested());
        }
        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        graphics.fill(x - 1, y - 1, x + LIST_WIDTH + 1, y + VISIBLE_ROWS * ROW_HEIGHT + 1, WindowStyle.SHADOW);
        graphics.fill(x, y, x + LIST_WIDTH, y + VISIBLE_ROWS * ROW_HEIGHT, LIST_BACKGROUND);
        List<MachineLine> machines = machines();
        for (int row = 0; row < Math.min(VISIBLE_ROWS, machines.size() - scroll); row++) {
            machine(graphics, machines.get(scroll + row), x, y + row * ROW_HEIGHT);
        }
        if (machines.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable(KEY + (isPowered() ? "no_machine" : "no_power")), x + 4,
                    y + 4, LIST_WIDTH - 8, LIST_TEXT);
        }
    }

    private boolean isPowered() {
        return menu.station() != null && menu.station().getBlockState()
                .getValue(SupervisionStationBlock.LIT);
    }

    /** Coupe un texte trop long ; l'infobulle le donne en entier. */
    private String shortened(String text, int width) {
        return font.width(text) <= width ? text
                : font.plainSubstrByWidth(text, width - font.width(ELLIPSIS)) + ELLIPSIS;
    }

    private void machine(GuiGraphics graphics, MachineLine line, int x, int y) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 1, y + 1, 0);
        pose.scale(ICON_SCALE, ICON_SCALE, 1);
        graphics.renderItem(line.icon(), 0, 0);
        pose.popPose();
        graphics.drawString(font, shortened(line.report().getString(), LIST_WIDTH - TEXT_OFFSET_X - 1),
                x + TEXT_OFFSET_X, y + 2, LIST_TEXT, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        for (int i = 0; i < SupervisionStationBlockEntity.PLANS; i++) {
            ProductionOrder order = order(i);
            String text = order.active() || order.isDone() ? order.finished() + "/" + order.requested()
                    : String.valueOf(order.requested());
            graphics.drawString(font, text, COUNT_X + (COUNT_WIDTH - font.width(text)) / 2, rowY(i) + 2,
                    menu.slots.get(i).hasItem() ? WindowStyle.TEXT : WindowStyle.SHADOW, false);
        }
    }
}
