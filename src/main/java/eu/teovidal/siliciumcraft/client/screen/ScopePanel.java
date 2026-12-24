package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Oscilloscope : jusqu'à 4 voies, une base de temps commune et un calibre vertical par voie. La
 * légende est posée sur l'écran de l'oscilloscope ; un clic sur une de ses lignes choisit la voie
 * dont on règle le calibre.
 */
final class ScopePanel {

    static final int[] CHANNEL_COLORS = {0xFFFFD84A, 0xFF4AD8FF, 0xFFFF6FD0, 0xFF7CF07C};
    /** Bande du haut, où l'écran place les boutons. */
    static final int HEADER = 16;

    private static final int BACKGROUND = 0xFF0B1210;
    private static final int GRATICULE = 0xFF1F3A30;
    private static final int AXIS = 0xFF3D6B58;
    private static final int TEXT = 0xFFC8D0D8;
    /** Divisions verticales : 3 au-dessus de zéro, 3 au-dessous. */
    private static final int HALF_DIVISIONS = 3;
    private static final int LEGEND_LINE = 10;
    /** En dessous de cette hauteur, la légende complète cacherait les traces. */
    private static final int COMPACT_HEIGHT = 150;
    /** Calibres : suite 1-2-5 à partir de 1 µ. */
    private static final int FIRST_DECADE = -6;
    private static final int SCALES = 27;

    /** Calibre choisi pour chaque voie ; -1 = automatique. */
    private final int[] chosen = {-1, -1, -1, -1};
    private final int[] shown = new int[SchematicLimits.MAX_PROBES];
    private int selected;
    private int x;
    private int y;
    private int width;
    private int height;

    void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    int selected() {
        return selected;
    }

    /** Passe au calibre voisin de la voie choisie ({@code delta} = ±1). */
    void changeScale(int delta) {
        chosen[selected] = Math.clamp(shown[selected] + delta, 0, SCALES - 1);
    }

    void autoScale() {
        chosen[selected] = -1;
    }

    /** @return {@code true} si le clic a choisi une voie dans la légende */
    boolean click(double mouseX, double mouseY, int channels) {
        if (mouseX < x || mouseX >= x + width || mouseY < y + HEADER + 2) {
            return false;
        }
        int line = (int) ((mouseY - y - HEADER - 2) / LEGEND_LINE);
        int channel = line;
        if (height < COMPACT_HEIGHT) { // une ligne de 4 cases
            channel = line == 0 ? (int) ((mouseX - x - 4) / cellWidth()) : channels;
        }
        if (channel < channels) {
            selected = channel;
            return true;
        }
        return false;
    }

    private static double scale(int index) {
        int[] series = {1, 2, 5};
        return series[index % 3] * Math.pow(10, FIRST_DECADE + index / 3);
    }

    private static int autoIndex(double peak) {
        int index = 0;
        double floor = 1.0e-3; // pas plus sensible que 1 mV ou 1 mA par division
        while (index < SCALES - 1 && (scale(index) < floor || scale(index) * HALF_DIVISIONS < peak)) {
            index++;
        }
        return index;
    }

    /**
     * @param probeCount nombre de sondes du schéma
     * @param snapshot   photo à jour de la simulation, si elle existe
     */
    void render(GuiGraphics graphics, Font font, CanvasPainter painter, double guiScale,
                int probeCount, Optional<PreviewSnapshot> snapshot, TimeBase timeBase,
                Locale locale) {
        List<PreviewSnapshot.Trace> traces = snapshot.map(PreviewSnapshot::traces).orElse(List.of());
        selected = Math.min(selected, Math.max(0, probeCount - 1));
        double left = (x + 2) * guiScale;
        double right = (x + width - 2) * guiScale;
        double top = (y + HEADER) * guiScale;
        double bottom = (y + height - 2) * guiScale;
        double middle = Math.floor((top + bottom) / 2);
        double division = (bottom - top) / (2 * HALF_DIVISIONS);

        for (int i = 0; i < traces.size(); i++) {
            double peak = 0;
            for (double sample : traces.get(i).samples()) {
                if (!Double.isNaN(sample)) {
                    peak = Math.max(peak, Math.abs(sample));
                }
            }
            shown[i] = chosen[i] >= 0 ? chosen[i] : autoIndex(peak);
        }

        painter.draw(() -> {
            painter.rect(left, top, right, bottom, BACKGROUND);
            for (int i = 0; i <= TimeBase.DIVISIONS; i++) {
                double gx = left + (right - left - 1) * i / TimeBase.DIVISIONS;
                painter.rect(gx, top, gx + 1, bottom, GRATICULE);
            }
            for (int i = -HALF_DIVISIONS; i <= HALF_DIVISIONS; i++) {
                double gy = Math.min(bottom - 1, Math.floor(middle + i * division));
                painter.rect(left, gy, right, gy + 1, i == 0 ? AXIS : GRATICULE);
            }
            for (int i = 0; i < traces.size(); i++) {
                trace(painter, traces.get(i).samples(), CHANNEL_COLORS[i],
                        division / scale(shown[i]), left, right, top, bottom, middle);
            }
        });

        legend(graphics, font, traces, locale);
        if (probeCount == 0) {
            graphics.drawCenteredString(font, Component.translatable("screen.siliciumcraft.scope.empty"),
                    x + width / 2, y + HEADER + (height - HEADER) / 2 - 4, TEXT);
        }
    }

    private int cellWidth() {
        return (width - 8) / SchematicLimits.MAX_PROBES;
    }

    /**
     * Valeur instantanée, minimum, maximum et calibre de chaque voie. Sur un petit écran : les
     * valeurs instantanées sur une ligne, puis le détail de la voie choisie.
     */
    private void legend(GuiGraphics graphics, Font font, List<PreviewSnapshot.Trace> traces,
                        Locale locale) {
        boolean compact = height < COMPACT_HEIGHT;
        int top = y + HEADER + 2;
        for (int i = 0; i < traces.size(); i++) {
            PreviewSnapshot.Trace trace = traces.get(i);
            double[] samples = trace.samples();
            String unit = trace.isCurrent() ? "A" : "V";
            double now = samples.length == 0 ? Double.NaN : samples[samples.length - 1];
            Component value = Component.translatable("screen.siliciumcraft.scope.value", i + 1,
                    EngineeringFormat.format(now, unit, locale));
            int left = compact ? x + 4 + i * cellWidth() : x + 4;
            int lineY = compact ? top : top + i * LEGEND_LINE;
            if (!compact) {
                value = Component.empty().append(value).append("  ").append(range(i, trace, locale));
            }
            line(graphics, font, value, left, lineY, CHANNEL_COLORS[i], i == selected);
        }
        if (compact && selected < traces.size()) {
            line(graphics, font, range(selected, traces.get(selected), locale), x + 4,
                    top + LEGEND_LINE, CHANNEL_COLORS[selected], false);
        }
    }

    private static void line(GuiGraphics graphics, Font font, Component text, int left, int top,
                             int color, boolean highlighted) {
        graphics.fill(left, top - 1, left + 4 + font.width(text), top + 9,
                highlighted ? 0xE0303C48 : 0xB0101418);
        graphics.drawString(font, text, left + 2, top, color, false);
    }

    private Component range(int channel, PreviewSnapshot.Trace trace, Locale locale) {
        String unit = trace.isCurrent() ? "A" : "V";
        double min = Double.NaN;
        double max = Double.NaN;
        for (double sample : trace.samples()) {
            if (!Double.isNaN(sample)) {
                min = Double.isNaN(min) ? sample : Math.min(min, sample);
                max = Double.isNaN(max) ? sample : Math.max(max, sample);
            }
        }
        return Component.translatable("screen.siliciumcraft.scope.range",
                EngineeringFormat.format(min, unit, locale),
                EngineeringFormat.format(max, unit, locale),
                SiValue.format(scale(shown[channel])) + unit);
    }

    /** Une barre verticale du minimum au maximum par colonne de pixels. */
    private static void trace(CanvasPainter painter, double[] samples, int color, double pixelsPerUnit,
                              double left, double right, double top, double bottom, double middle) {
        int columns = (int) (right - left);
        double previous = Double.NaN;
        for (int column = 0; column < columns; column++) {
            int first = (int) ((long) column * TimeBase.SAMPLES / columns);
            if (first >= samples.length) {
                break;
            }
            int end = Math.min(samples.length,
                    Math.max(first + 1, (int) ((long) (column + 1) * TimeBase.SAMPLES / columns)));
            double min = previous; // raccorde à la colonne précédente
            double max = previous;
            for (int i = first; i < end; i++) {
                if (!Double.isNaN(samples[i])) {
                    min = Double.isNaN(min) ? samples[i] : Math.min(min, samples[i]);
                    max = Double.isNaN(max) ? samples[i] : Math.max(max, samples[i]);
                    previous = samples[i];
                }
            }
            if (!Double.isNaN(min)) {
                double high = Math.clamp(middle - max * pixelsPerUnit, top, bottom - 2);
                double low = Math.clamp(middle - min * pixelsPerUnit, top, bottom - 2);
                painter.rect(left + column, Math.floor(high), left + column + 1,
                        Math.floor(low) + 2, color);
            }
        }
    }

    /** @return la durée d'une division, par exemple « 1ms/div » */
    static String timeLabel(TimeBase timeBase) {
        return SiValue.format(timeBase.divisionS()) + "s/div";
    }
}
