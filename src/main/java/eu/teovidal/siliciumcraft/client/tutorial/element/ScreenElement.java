package eu.teovidal.siliciumcraft.client.tutorial.element;

import java.util.List;

import net.createmod.catnip.math.Pointing;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/** Écran de terminal dont le texte s'écrit lettre par lettre. */
public final class ScreenElement extends PanelElement {

    private static final int LINE_PX = 10;
    private static final int MARGIN_PX = 5;
    private static final int TEXT_COLOR = 0xFF7CFF8A;
    private static final float CHARS_PER_TICK = 1.2F;

    private final List<String> lines;

    public ScreenElement(Vec3 target, Pointing pointing, List<String> lines, int lifeTicks) {
        super(target, pointing, lifeTicks);
        this.lines = List.copyOf(lines);
    }

    @Override
    protected int width(Font font) {
        return lines.stream().mapToInt(font::width).max().orElse(0) + 2 * MARGIN_PX + font.width("_");
    }

    @Override
    protected int height(Font font) {
        return lines.size() * LINE_PX + 2 * MARGIN_PX;
    }

    @Override
    protected void draw(GuiGraphics graphics, Font font, float partialTicks) {
        int left = (int) (age(partialTicks) * CHARS_PER_TICK);
        for (int i = 0; i < lines.size() && left > 0; i++) {
            String line = lines.get(i);
            boolean typing = left <= line.length();
            String shown = typing ? line.substring(0, left) + "_" : line;
            graphics.drawString(font, shown, MARGIN_PX, MARGIN_PX + i * LINE_PX, TEXT_COLOR, false);
            left -= line.length();
        }
    }
}
