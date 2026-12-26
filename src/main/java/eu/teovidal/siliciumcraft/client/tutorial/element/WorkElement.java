package eu.teovidal.siliciumcraft.client.tutorial.element;

import net.createmod.catnip.math.Pointing;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/** Barre de progression d'une machine, sous la ligne qui rappelle sa tension, sa puissance et sa durée. */
public final class WorkElement extends PanelElement {

    private static final int MARGIN_PX = 3;
    private static final int BAR_TOP_PX = 14;
    private static final int BAR_HEIGHT_PX = 4;
    private static final int TEXT_COLOR = 0xFFEEEEEE;
    private static final int TROUGH_COLOR = 0xFF2B2B2B;
    private static final int BAR_COLOR = 0xFFFFB428;

    private final String label;

    public WorkElement(Vec3 target, Pointing pointing, String label, int lifeTicks) {
        super(target, pointing, lifeTicks);
        this.label = label;
    }

    @Override
    protected int width(Font font) {
        return font.width(label) + 2 * MARGIN_PX;
    }

    @Override
    protected int height(Font font) {
        return BAR_TOP_PX + BAR_HEIGHT_PX + MARGIN_PX;
    }

    @Override
    protected void draw(GuiGraphics graphics, Font font, float partialTicks) {
        int width = font.width(label);
        graphics.drawString(font, label, MARGIN_PX, MARGIN_PX, TEXT_COLOR, false);
        graphics.fill(MARGIN_PX, BAR_TOP_PX, MARGIN_PX + width, BAR_TOP_PX + BAR_HEIGHT_PX, TROUGH_COLOR);
        graphics.fill(MARGIN_PX, BAR_TOP_PX, MARGIN_PX + Math.round(width * progress(partialTicks)),
                BAR_TOP_PX + BAR_HEIGHT_PX, BAR_COLOR);
    }
}
