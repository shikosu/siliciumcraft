package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.ProgramState;
import eu.teovidal.siliciumcraft.item.CardItem;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.item.InventionSheetItem;
import eu.teovidal.siliciumcraft.menu.ChassisMenu;
import eu.teovidal.siliciumcraft.sim.computer.ComputerAssembler;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Écran du châssis, dessiné par code : les cartes en haut, l'état de l'ordinateur dessous. */
public class ChassisScreen extends AbstractContainerScreen<ChassisMenu> {

    public static final String PREFIX = "screen.siliciumcraft.chassis.";

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int TEXT = 0x404040;
    private static final int ERROR_TEXT = 0xA01010;
    private static final int OK_TEXT = 0x1F6B2C;

    private static final int TEXT_Y = 40;
    private static final int MARGIN = 8;
    private static final int LINE_HEIGHT = 10;

    public ChassisScreen(ChassisMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = ChassisMenu.WIDTH;
        this.imageHeight = ChassisMenu.HEIGHT;
        this.inventoryLabelY = ChassisMenu.PLAYER_INVENTORY_Y - 11;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, SHADOW);
        graphics.fill(leftPos, topPos, leftPos + imageWidth - 2, topPos + imageHeight - 2, LIGHT);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, PANEL);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, SHADOW);
            graphics.fill(x, y, x + 17, y + 17, LIGHT);
            graphics.fill(x, y, x + 16, y + 16, SLOT_BACKGROUND);
        }
    }

    private record Line(Component text, int color) {
    }

    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        ChassisStatus status = ChassisStatus.values()[menu.value(ChassisMenu.Value.STATUS)];
        lines.add(new Line(text("status." + name(status)), switch (status) {
            case RUNNING -> OK_TEXT;
            case INCOMPLETE, BROKEN, NO_POWER, STOPPED -> ERROR_TEXT;
            case STARTING, WAITING, PAUSED -> TEXT;
        }));
        int issues = menu.value(ChassisMenu.Value.ISSUES);
        for (ComputerAssembler.Issue issue : ComputerAssembler.Issue.values()) {
            if ((issues >> issue.ordinal() & 1) != 0) {
                lines.add(new Line(text("issue." + name(issue)), ERROR_TEXT));
            }
        }
        if (status == ChassisStatus.STOPPED) {
            int stop = menu.value(ChassisMenu.Value.STOP);
            if (stop > 0) {
                lines.add(new Line(text("stop." + name(CpuTrap.Cause.values()[stop - 1])), ERROR_TEXT));
                lines.add(new Line(text("pc", String.format("0x%08X", menu.value(ChassisMenu.Value.PC))), TEXT));
            }
        }
        Locale locale = Locale.forLanguageTag(
                Language.getInstance().getOrDefault(InventionSheetItem.NUMBER_LOCALE_KEY));
        int frequency = menu.value(ChassisMenu.Value.FREQUENCY_HZ);
        if (frequency > 0) {
            lines.add(new Line(text("clock", EngineeringFormat.format(frequency, "Hz", locale)), TEXT));
        }
        lines.add(new Line(text("memory", capacity(menu.value(ChassisMenu.Value.ROM_BYTES)),
                capacity(menu.value(ChassisMenu.Value.RAM_BYTES))), TEXT));
        ProgramState program = ProgramState.values()[menu.value(ChassisMenu.Value.PROGRAM)];
        if (program != ProgramState.NONE) {
            lines.add(new Line(text("program." + name(program),
                    CardItem.size(menu.value(ChassisMenu.Value.PROGRAM_BYTES))),
                    program == ProgramState.LOADED ? TEXT : ERROR_TEXT));
        }
        if (status == ChassisStatus.RUNNING) {
            lines.add(new Line(text("load", menu.value(ChassisMenu.Value.SPEED_PERCENT),
                    EngineeringFormat.format(menu.value(ChassisMenu.Value.POWER_MW) / 1000.0, "W", locale)), TEXT));
        }
        return lines;
    }

    private static Component capacity(int bytes) {
        return bytes == 0 ? text("none") : CardItem.size(bytes);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /** Coordonnées relatives au coin de la fenêtre. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        int y = TEXT_Y;
        for (Line line : lines()) {
            for (FormattedCharSequence part : font.split(line.text(), imageWidth - 2 * MARGIN)) {
                if (y > inventoryLabelY - LINE_HEIGHT) {
                    return;
                }
                graphics.drawString(font, part, MARGIN, y, line.color(), false);
                y += LINE_HEIGHT;
            }
        }
    }
}
