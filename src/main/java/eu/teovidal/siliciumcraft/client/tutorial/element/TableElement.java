package eu.teovidal.siliciumcraft.client.tutorial.element;

import java.util.List;

import net.createmod.catnip.math.Pointing;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/** Table de vérité que le banc de test vérifie ligne après ligne. */
public final class TableElement extends PanelElement {

    private static final int COLUMN_PX = 14;
    private static final int LINE_PX = 11;
    private static final int MARGIN_PX = 4;
    private static final int HEADER_COLOR = 0xFFFFD54A;
    private static final int VALUE_COLOR = 0xFFEEEEEE;
    private static final int PASSED_COLOR = 0xFF9BE27A;
    private static final int RULE_COLOR = 0xFF5A5A5A;
    private static final String CHECK = "✔";

    private final List<String> header;
    private final List<List<String>> rows;
    private final int ticksPerRow;

    public TableElement(Vec3 target, Pointing pointing, List<String> header, List<List<String>> rows,
                        int ticksPerRow, int lifeTicks) {
        super(target, pointing, lifeTicks);
        this.header = List.copyOf(header);
        this.rows = List.copyOf(rows);
        this.ticksPerRow = ticksPerRow;
    }

    @Override
    protected int width(Font font) {
        return (header.size() + 1) * COLUMN_PX + 2 * MARGIN_PX; // une colonne de plus pour la coche
    }

    @Override
    protected int height(Font font) {
        return (rows.size() + 1) * LINE_PX + MARGIN_PX;
    }

    @Override
    protected void draw(GuiGraphics graphics, Font font, float partialTicks) {
        line(graphics, font, header, 0, HEADER_COLOR);
        graphics.fill(MARGIN_PX, LINE_PX + 1, width(font) - MARGIN_PX, LINE_PX + 2, RULE_COLOR);
        int done = (int) (age(partialTicks) / ticksPerRow);
        for (int i = 0; i < Math.min(done, rows.size()); i++) {
            line(graphics, font, rows.get(i), i + 1, VALUE_COLOR);
            graphics.drawString(font, CHECK, MARGIN_PX + header.size() * COLUMN_PX + 3,
                    MARGIN_PX + (i + 1) * LINE_PX, PASSED_COLOR, false);
        }
    }

    private static void line(GuiGraphics graphics, Font font, List<String> cells, int line, int color) {
        for (int i = 0; i < cells.size(); i++) {
            String cell = cells.get(i);
            graphics.drawString(font, cell, MARGIN_PX + i * COLUMN_PX + (COLUMN_PX - font.width(cell)) / 2,
                    MARGIN_PX + line * LINE_PX, color, false);
        }
    }
}
