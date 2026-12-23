package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Écran des machines de fabrication, entièrement dessiné par code. */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> implements TutorialSubject {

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
    /** Barre de progression, depuis le coin de la fenêtre. */
    public static final Rect2i PROGRESS_BAR = new Rect2i(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT);
    private static final int STATUS_Y = 45;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;
    private static final int PARTS_WIDTH = 92;
    private static final int PARTS_GAP = 2;

    /** Plan posé, lu une fois ; {@code null} sans plan. */
    @Nullable
    private Plan plan;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MachineMenu.WIDTH;
        this.imageHeight = menu.height();
        this.inventoryLabelY = menu.playerInventoryY() - 11;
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
        partsPanel().ifPresent(area ->
                panel(graphics, area.getX(), area.getY(), area.getWidth(), area.getHeight()));
    }

    /** @return le volet des pièces à souder, à droite de la fenêtre ; vide quand il n'est pas affiché */
    public Optional<Rect2i> partsPanel() {
        int lines = lines().size();
        return lines == 0 ? Optional.empty()
                : Optional.of(new Rect2i(leftPos + imageWidth + PARTS_GAP, topPos, PARTS_WIDTH,
                        (lines + 1) * LINE_HEIGHT + 2 * MARGIN));
    }

    private static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, SHADOW);
        graphics.fill(x, y, x + width - 2, y + height - 2, LIGHT);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL);
    }

    /** Une ligne de la liste des pièces à souder. */
    private record Line(Component name, String count, boolean missing) {

        Line(Component name, int owned, int required) {
            this(name, owned + "/" + required, owned < required);
        }
    }

    /** Le serveur envoie les nombres ; les noms des puces se lisent dans le plan posé. */
    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        int kinds = ModItems.components().size();
        for (int i = 0; i < kinds + MachineMenu.MAX_CHIP_LINES; i++) {
            if (menu.required(i) > 0) {
                lines.add(new Line(i < kinds ? kindName(ModItems.components().get(i).getId().getPath())
                        : chipName(i - kinds), menu.owned(i), menu.required(i)));
            }
        }
        if (plan != null && plan.parts() != null && plan.parts().chips().size() > MachineMenu.MAX_CHIP_LINES) {
            int hidden = plan.parts().chips().size() - MachineMenu.MAX_CHIP_LINES;
            lines.add(new Line(Component.translatable("screen.siliciumcraft.machine.more_chips"), "+" + hidden, false));
        }
        return lines;
    }

    /** Identifiants courts et compris partout, affichés tels quels. */
    private static final Set<String> PLAIN_NAMES =
            Set.of("resistor", "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos");

    /** Les autres composants prennent le nom de leur item ; le quartz a un nom court à lui. */
    private static Component kindName(String kindId) {
        if (kindId.equals(PartsList.QUARTZ_KIND)) {
            return Component.translatable("screen.siliciumcraft.logic.quartz");
        }
        return PLAIN_NAMES.contains(kindId) ? Component.literal(kindId)
                : ModItems.forComponent(kindId).map(Item::getDescription).orElse(Component.literal(kindId));
    }

    private Component chipName(int index) {
        ItemStack stack = menu.slots.get(MachineKind.SECOND_SLOT).getItem();
        if (plan == null || !plan.isFrom(stack)) {
            plan = Plan.read(stack);
        }
        if (plan == null || plan.parts() == null || index >= plan.parts().chips().size()) {
            return ModItems.CHIP.get().getDescription(); // le plan n'est pas encore arrivé
        }
        PartsList.Chips chip = plan.parts().chips().get(index);
        return Component.literal(chip.name() + " " + chip.key().tier().name());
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
                || status == MachineStatus.PROGRAM_MISSING ? ERROR_TEXT : TEXT;
        List<FormattedCharSequence> lines = font.split(statusText(status), imageWidth - 2 * MARGIN);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), MARGIN + 2, STATUS_Y + i * LINE_HEIGHT, color, false);
        }
        List<Line> parts = lines();
        if (parts.isEmpty()) {
            return;
        }
        int x = imageWidth + PARTS_GAP + MARGIN;
        int y = MARGIN;
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.machine.parts"), x, y, TEXT, false);
        for (Line part : parts) {
            y += LINE_HEIGHT;
            int countX = x + PARTS_WIDTH - 2 * MARGIN - font.width(part.count());
            int lineColor = part.missing() ? ERROR_TEXT : TEXT;
            graphics.drawString(font, font.plainSubstrByWidth(part.name().getString(), countX - x - 2),
                    x, y, lineColor, false);
            graphics.drawString(font, part.count(), countX, y, lineColor, false);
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
