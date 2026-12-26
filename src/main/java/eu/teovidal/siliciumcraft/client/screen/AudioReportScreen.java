package eu.teovidal.siliciumcraft.client.screen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.client.canvas.AudioPlots;
import eu.teovidal.siliciumcraft.item.AudioSummary;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * Résultat du banc audio : mesures sur deux colonnes et courbes, ou raison du refus. La fiche tient dans 320 × 180
 * pixels d'interface (1280 × 720 à l'échelle 4).
 */
public class AudioReportScreen extends PaperReportScreen {

    private static final int CARD_WIDTH = 312;
    private static final int CARD_HEIGHT = 176;
    private static final int ROW = 9;
    private static final int GAP = 8;
    private static final int BUTTON_HEIGHT = 14;
    private static final int GRID = 0x40807860;
    /** Couleurs des courbes : de la commande la plus basse (bleu) à la plus haute (rouge). */
    private static final int LOW_COLOR = 0xFF1F5FBF;
    private static final int HIGH_COLOR = 0xFFC23B22;
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+\\.\\d+");

    private static final MathContext TICK_DIGITS = new MathContext(6);

    private final AudioReport report;
    private final List<AudioSummary.Row> rows = new ArrayList<>();
    private List<AudioPlots.Plot> plots = List.of();
    /** Phrase d'un refus, coupée en lignes. */
    private List<FormattedCharSequence> reason = List.of();
    private Component verdict = Component.empty();
    private int cardWidth;
    private int cardHeight;

    public AudioReportScreen(@Nullable Screen parent, String designName, AudioReport report) {
        super(parent, designName);
        this.report = report;
    }

    @Override
    protected void init() {
        cardWidth = Math.min(CARD_WIDTH, width - GAP);
        rows.clear();
        switch (report) {
            case AudioReport.Accepted accepted -> {
                AudioModule module = accepted.module();
                verdict = Component.translatable(AudioSummary.PREFIX + "accepted", AudioSummary.moduleName(module));
                rows.addAll(new AudioSummary(InventionReportScreen.locale(), InventionReportScreen::quantity)
                        .rows(module));
                plots = AudioPlots.of(module, AudioReportScreen::graduation);
                cardHeight = Math.min(CARD_HEIGHT, height - 4);
            }
            case AudioReport.Rejected refusal -> {
                verdict = Component.translatable(AudioSummary.PREFIX + "rejected");
                reason = font.split(sentence(refusal), cardWidth - 2 * PADDING);
                plots = List.of();
                cardHeight = Math.min(height - 4,
                        BANNER_BOTTOM + 6 + reason.size() * ROW + BUTTON_HEIGHT + GAP);
            }
        }
        addDoneButton(top() + cardHeight - BUTTON_HEIGHT - 3, BUTTON_HEIGHT);
    }

    /** Graduation d'un axe : avec son unité, ou un nombre simple (« 0,5 » et non « 500 m » pour des pour-cent). */
    private static String graduation(double value, String unit) {
        return unit.isEmpty() ? localized(new BigDecimal(value).round(TICK_DIGITS).stripTrailingZeros()
                .toPlainString()) : InventionReportScreen.quantity(value, unit);
    }

    private int top() {
        return (height - cardHeight) / 2;
    }

    // ---- Refus ------------------------------------------------------------------------------------------

    /** @return la phrase traduite d'un refus, reprise par la façade du rack */
    static Component sentence(AudioReport.Rejected refusal) {
        Component text = Component.translatable(
                "audio_bench.siliciumcraft." + refusal.reason().name().toLowerCase(Locale.ROOT), arguments(refusal));
        // Le repère du composant n'est pas toujours connu : il s'ajoute après la phrase.
        boolean located = switch (refusal.reason()) {
            case SHORT_CIRCUIT, NOT_CONVERGED -> !refusal.values().isEmpty() && !refusal.values().getFirst().isEmpty();
            default -> false;
        };
        return located ? Component.empty().append(text).append(" (" + refusal.values().getFirst() + ")") : text;
    }

    /** @return les valeurs du refus, dans l'ordre de {@link AudioReport.Reason}, prêtes à placer dans la phrase */
    private static Object[] arguments(AudioReport.Rejected refusal) {
        List<String> values = refusal.values();
        return switch (refusal.reason()) {
            case NOT_AUDIO, NO_GROUND, NO_OUTPUT, FLOATING_PART, BAD_SCALE, TRIAL_TOO_LONG, OSCILLATES,
                    SHORT_CIRCUIT, NOT_CONVERGED -> new Object[0];
            case TOO_LARGE, TUBE, SEVERAL_OUTPUTS, BUS_WIDTH, SENSOR -> values.toArray();
            case DUPLICATE_INPUT -> new Object[] {signals(values.get(0)), values.get(1)};
            case UNKNOWN_JACKS -> new Object[] {signals(values.get(0)), signals(values.get(1))};
            case COMPONENT_BURNT -> new Object[] {measure(values.get(0), values.get(2)),
                    measure(values.get(1), values.get(2)), values.get(3)};
            case NO_OSCILLATION, TOO_QUIET, NO_RISE, NEVER_RETURNS, HIT_TOO_QUIET, NEVER_FADES ->
                    values.stream().map(value -> measure(value, "V")).toArray();
            case TOO_SLOW -> new Object[] {measure(values.getFirst(), "s")};
            case PITCH_RANGE, PITCH_FALLS, SILENT, NOT_A_FILTER, COMMAND_WITHOUT_EFFECT, COMMAND_TOO_WEAK ->
                    values.stream().map(AudioReportScreen::localized).toArray();
            case BIT_WITHOUT_EFFECT, BIT_FALLS -> new Object[] {values.get(0), measure(values.get(1), "V")};
            case BIT_ORDER -> new Object[] {values.get(0), measure(values.get(1), "V"), values.get(2),
                    measure(values.get(3), "V")};
        };
    }

    private static String measure(String value, String unit) {
        return InventionReportScreen.quantity(Double.parseDouble(value), unit);
    }

    private static String localized(String value) {
        char separator = DecimalFormatSymbols.getInstance(InventionReportScreen.locale()).getDecimalSeparator();
        return DECIMAL.matcher(value).matches() ? value.replace('.', separator) : value;
    }

    /** « AUDIO, BUS » devient la liste des noms traduits ; une liste vide s'écrit « aucune ». */
    private static Component signals(String names) {
        if (names.isEmpty()) {
            return Component.translatable(AudioSummary.PREFIX + "value.none");
        }
        MutableComponent list = Component.empty();
        List<String> all = Arrays.asList(names.split(", "));
        for (int i = 0; i < all.size(); i++) {
            String name = all.get(i);
            list.append(i == 0 ? "" : ", ").append(Component.translatable(name.equals("BUS")
                    ? "jack_signal.siliciumcraft.bus" : AudioSummary.signalKey(JackSignal.valueOf(name))));
        }
        return list;
    }

    // ---- Dessin -----------------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - cardWidth) / 2;
        int top = top();
        renderCard(graphics, left, top, cardWidth, cardHeight, verdict, report instanceof AudioReport.Accepted);
        int x = left + PADDING;
        int y = top + BANNER_BOTTOM + 3;
        if (report instanceof AudioReport.Rejected) {
            for (FormattedCharSequence line : reason) {
                graphics.drawString(font, line, x, y, INK, false);
                y += ROW;
            }
            return;
        }
        int inner = cardWidth - 2 * PADDING;
        int column = (inner - GAP) / 2;
        for (int i = 0; i < rows.size(); i++) {
            drawRow(graphics, rows.get(i), x + i % 2 * (column + GAP), y + i / 2 * ROW, column);
        }
        y += (rows.size() + 1) / 2 * ROW;
        if (report instanceof AudioReport.Accepted accepted && accepted.module() instanceof Oscillator oscillator
                && oscillator.notes().size() > 1) {
            drawFitted(graphics, Component.translatable(AudioSummary.PREFIX + "cent_help"), x, y, inner, 0xFF6A6450);
            y += ROW;
        }

        int plotTop = y + 2;
        int plotBottom = top + cardHeight - BUTTON_HEIGHT - 5;
        int plotWidth = plots.size() > 1 ? column : inner;
        // Un seul appel de rendu pour les centaines de petits rectangles des courbes.
        graphics.drawManaged(() -> {
            for (int i = 0; i < plots.size(); i++) {
                drawPlot(graphics, plots.get(i), x + i * (column + GAP), plotTop, plotWidth, plotBottom - plotTop);
            }
        });
    }

    private void drawRow(GuiGraphics graphics, AudioSummary.Row row, int x, int y, int column) {
        int valueWidth = Math.min(font.width(row.value()), column * 2 / 3);
        drawFitted(graphics, Component.translatable(row.key()), x, y, column - valueWidth - 4, INK);
        drawFitted(graphics, row.value(), x + column - valueWidth, y, valueWidth, INK);
        graphics.fill(x, y + ROW - 1, x + column, y + ROW, GRID);
    }

    /** Titre et légende, puis le cadre, ses graduations et ses courbes. */
    private void drawPlot(GuiGraphics graphics, AudioPlots.Plot plot, int x, int y, int plotWidth, int plotHeight) {
        int titleWidth = plotWidth;
        if (!plot.lowLabel().isEmpty()) {
            int low = font.width(plot.lowLabel());
            int high = font.width(plot.highLabel());
            int swatch = 32;
            int legendX = x + plotWidth - high - swatch - low - 6;
            graphics.drawString(font, plot.lowLabel(), legendX, y, LOW_COLOR, false);
            for (int i = 0; i < swatch; i++) {
                graphics.fill(legendX + low + 3 + i, y + 2, legendX + low + 4 + i, y + 5,
                        color((double) i / (swatch - 1)));
            }
            graphics.drawString(font, plot.highLabel(), x + plotWidth - high, y, HIGH_COLOR, false);
            titleWidth = legendX - x - 4;
        }
        drawFitted(graphics, Component.translatable(plot.titleKey()), x, y, titleWidth, INK);

        int margin = plot.y().ticks().stream().mapToInt(tick -> font.width(tick.label())).max().orElse(0) + 3;
        int left = x + margin;
        int right = x + plotWidth - 1;
        int top = y + ROW + 3;
        int bottom = y + plotHeight - ROW - 1;
        int labelledY = top - ROW;
        for (int i = plot.y().ticks().size() - 1; i >= 0; i--) {
            AudioPlots.Tick tick = plot.y().ticks().get(i);
            int tickY = pixelY(plot, tick.value(), top, bottom);
            graphics.fill(left, tickY, right + 1, tickY + 1, GRID);
            if (tickY - labelledY >= ROW) { // pas de graduations qui se chevauchent
                // En bas, il remonte un peu : la place est prise par le premier nombre de l'autre axe.
                graphics.drawString(font, tick.label(), left - 3 - font.width(tick.label()),
                        Math.min(tickY - 3, bottom - 6), INK, false);
                labelledY = tickY;
            }
        }
        // Les deux bouts de l'axe d'abord : ce sont les graduations à garder si la place manque.
        List<AudioPlots.Tick> ticks = new ArrayList<>(plot.x().ticks());
        if (ticks.size() > 2) {
            ticks.add(1, ticks.removeLast());
        }
        if (plot.x().log()) {
            ticks = plot.x().ticks(); // de gauche à droite : 10k et 20k tiennent tout juste
        }
        List<int[]> labelled = new ArrayList<>();
        for (AudioPlots.Tick tick : ticks) {
            int tickX = pixelX(plot, tick.value(), left, right);
            graphics.fill(tickX, top, tickX + 1, bottom + 1, GRID);
            int textWidth = font.width(tick.label());
            int textX = Math.clamp(tickX - textWidth / 2, left, Math.max(left, right + 1 - textWidth));
            if (labelled.stream().allMatch(used -> textX >= used[1] || textX + textWidth <= used[0])) {
                graphics.drawString(font, tick.label(), textX, bottom + 2, INK, false);
                labelled.add(new int[] {textX, textX + textWidth});
            }
        }
        graphics.fill(left, top, left + 1, bottom + 1, INK);
        graphics.fill(left, bottom, right + 1, bottom + 1, INK);

        int count = plot.series().size();
        for (int s = 0; s < count; s++) {
            int color = color(count > 1 ? (double) s / (count - 1) : 0.0);
            List<double[]> points = plot.series().get(s).xy();
            if (plot.bars()) {
                drawBars(graphics, plot, points, left, right, top, bottom, color);
                continue;
            }
            for (int i = 1; i < points.size(); i++) {
                drawSegment(graphics,
                        pixelX(plot, points.get(i - 1)[0], left, right), pixelY(plot, points.get(i - 1)[1], top, bottom),
                        pixelX(plot, points.get(i)[0], left, right), pixelY(plot, points.get(i)[1], top, bottom),
                        color);
            }
        }
    }

    private static void drawBars(GuiGraphics graphics, AudioPlots.Plot plot, List<double[]> points, int left,
                                 int right, int top, int bottom, int color) {
        int zero = pixelY(plot, 0.0, top, bottom);
        int half = Math.max(1, (right - left) / points.size() / 3);
        graphics.fill(left, zero, right + 1, zero + 1, INK);
        for (double[] point : points) {
            int middle = pixelX(plot, point[0], left, right);
            int end = pixelY(plot, point[1], top, bottom);
            graphics.fill(middle - half, Math.min(zero, end), middle + half, Math.max(zero, end) + 1, color);
        }
    }

    /** Segment d'un pixel d'épais : un rectangle par pas le long de sa plus grande direction. */
    private static void drawSegment(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + Math.round((float) (x2 - x1) * i / steps);
            int y = y1 + Math.round((float) (y2 - y1) * i / steps);
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static int pixelX(AudioPlots.Plot plot, double value, int left, int right) {
        return left + (int) Math.round(plot.x().position(value) * (right - left));
    }

    private static int pixelY(AudioPlots.Plot plot, double value, int top, int bottom) {
        return bottom - (int) Math.round(plot.y().position(value) * (bottom - top));
    }

    private static int color(double share) {
        int mixed = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int low = LOW_COLOR >> shift & 0xFF;
            int high = HIGH_COLOR >> shift & 0xFF;
            mixed |= (int) Math.round(low + share * (high - low)) << shift;
        }
        return mixed;
    }
}
