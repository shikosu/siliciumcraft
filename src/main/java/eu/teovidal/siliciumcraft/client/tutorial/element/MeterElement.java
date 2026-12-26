package eu.teovidal.siliciumcraft.client.tutorial.element;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.client.screen.InventionReportScreen;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import net.createmod.catnip.math.Pointing;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Afficheur de mesures, écrit comme celui du multimètre. Ses valeurs glissent de l'une à la suivante. */
public final class MeterElement extends PanelElement {

    /**
     * Une grandeur affichée.
     *
     * @param symbol nom de la grandeur : U, I, P…
     * @param unit   unité SI, sans préfixe
     */
    public record Reading(String symbol, String unit, double value) {

        public static Reading volts(double voltageV) {
            return new Reading("U", "V", voltageV);
        }

        public static Reading amps(double currentA) {
            return new Reading("I", "A", currentA);
        }

        public static Reading watts(double powerW) {
            return new Reading("P", "W", powerW);
        }
    }

    /**
     * Valeurs affichées à partir d'un instant.
     *
     * @param tick instant, compté depuis l'apparition de l'afficheur
     */
    public record Frame(int tick, List<Reading> readings) {
    }

    /** Durée du passage d'une valeur à la suivante, en ticks. */
    private static final float SLEW_TICKS = 14F;
    private static final int LINE_PX = 10;
    private static final int MARGIN_PX = 3;
    /** Largeur fixe : sinon la bulle changerait de taille pendant que les chiffres défilent. */
    private static final int WIDTH_PX = 62;
    private static final int LCD_COLOR = 0xFF9BE27A;

    private final List<Frame> frames;

    public MeterElement(Vec3 target, Pointing pointing, List<Frame> frames, int lifeTicks) {
        super(target, pointing, lifeTicks);
        this.frames = List.copyOf(frames);
    }

    @Override
    protected int width(Font font) {
        return WIDTH_PX;
    }

    @Override
    protected int height(Font font) {
        return LINE_PX * frames.getFirst().readings().size() + MARGIN_PX;
    }

    @Override
    protected void draw(GuiGraphics graphics, Font font, float partialTicks) {
        float now = age(partialTicks);
        int current = 0;
        while (current + 1 < frames.size() && frames.get(current + 1).tick() <= now) {
            current++;
        }
        Frame frame = frames.get(current);
        Frame previous = frames.get(Math.max(0, current - 1));
        float slew = Mth.clamp((now - frame.tick()) / SLEW_TICKS, 0F, 1F);
        Locale locale = InventionReportScreen.locale();
        for (int i = 0; i < frame.readings().size(); i++) {
            Reading reading = frame.readings().get(i);
            double value = Mth.lerp(slew, previous.readings().get(i).value(), reading.value());
            String text = EngineeringFormat.format(value, reading.unit(), locale);
            int y = MARGIN_PX + i * LINE_PX;
            graphics.drawString(font, reading.symbol(), MARGIN_PX, y, LCD_COLOR, false);
            graphics.drawString(font, text, WIDTH_PX - MARGIN_PX - font.width(text), y, LCD_COLOR, false);
        }
    }
}
