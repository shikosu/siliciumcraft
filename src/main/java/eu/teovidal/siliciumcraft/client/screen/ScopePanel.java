package eu.teovidal.siliciumcraft.client.screen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.client.plot.Plot;
import eu.teovidal.siliciumcraft.client.plot.PlotAxis;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import eu.teovidal.siliciumcraft.sim.scope.Measurements;
import eu.teovidal.siliciumcraft.sim.scope.ScopeCapture;
import eu.teovidal.siliciumcraft.sim.scope.Spectrum;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Oscilloscope : jusqu'à 4 voies, une base de temps commune, un calibre vertical par voie, et trois
 * vues (Y(t), XY, FFT). Les réglages sont rangés dans trois onglets, pour tenir sur un petit écran.
 * Les calculs sont dans {@code sim.scope} ; ce panneau ne fait que dessiner.
 */
final class ScopePanel {

    static final int[] CHANNEL_COLORS = {0xFFFFD84A, 0xFF4AD8FF, 0xFFFF6FD0, 0xFF7CF07C};
    /** Bande du haut : la ligne des onglets, puis les réglages de l'onglet choisi. */
    static final int HEADER = 29;

    private static final int BACKGROUND = 0xFF0B1210;
    private static final int GRATICULE = 0xFF1F3A30;
    private static final int AXIS = 0xFF3D6B58;
    private static final int TEXT = 0xFFC8D0D8;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int TRIGGER = 0xFFFF9C40;
    private static final int CURSOR = 0xFFFFFFFF;
    /** Trait sous l'onglet ouvert et sous un réglage en marche. */
    private static final int ACTIVE = 0xFFFFD84A;
    private static final int TEXT_BACKGROUND = 0xC0101418;
    private static final int SELECTED_BACKGROUND = 0xE0303C48;
    /** Divisions verticales : 3 au-dessus de zéro, 3 au-dessous. */
    private static final int HALF_DIVISIONS = 3;
    private static final int LINE = 10;
    /** Hauteur de tracé à partir de laquelle mesures et curseurs tiennent ensemble. */
    private static final int ROOMY_HEIGHT = 80;
    /** Calibres : suite 1-2-5 à partir de 1 µ. */
    private static final int FIRST_DECADE = -6;
    private static final int SCALES = 27;
    /** Pas le plus sensible choisi tout seul : 1 mV ou 1 mA par division. */
    private static final double AUTO_FLOOR = 1.0e-3;
    /** De même pour une voie en ampères : 1 µA par division. */
    private static final double AUTO_FLOOR_A = 1.0e-6;
    /** Hystérésis proposées, en fraction de la tension crête à crête. */
    private static final double[] HYSTERESIS = {0.02, TriggerSettings.DEFAULT_HYSTERESIS, 0.1, 0.25};
    /** Un appui sur « + » déplace le niveau de cette fraction d'une division (sans unité). */
    private static final double LEVEL_STEP = 0.2;
    /** Étendue de l'axe des décibels. */
    private static final double DB_SPAN = 80.0;
    /** En dessous de cette part du pic, une raie ne compte pas pour cadrer l'axe des fréquences : −40 dB. */
    private static final double SIGNIFICANT = 1.0e-2;
    private static final int MIN_SHOWN_BINS = 20;

    private enum Tab { BASE, TRIGGER, VIEW }

    private enum View { TIME, XY, FFT }

    /** Calibre choisi pour chaque voie ; -1 = automatique. */
    private final int[] chosen = {-1, -1, -1, -1};
    private final int[] shown = new int[SchematicLimits.MAX_PROBES];
    private final Map<Tab, List<AbstractWidget>> widgets = new EnumMap<>(Tab.class);
    private final List<Runnable> labels = new ArrayList<>();
    /** Boutons à souligner, tant que leur condition est vraie. */
    private final Map<Button, BooleanSupplier> marks = new LinkedHashMap<>();
    private final double[] cursors = {0.3, 0.7};
    private Tab tab = Tab.BASE;
    private View view = View.TIME;
    private TriggerSettings trigger = TriggerSettings.DEFAULT;
    private boolean cursorsOn;
    private boolean measuresOn = true;
    private boolean logFrequency;
    private boolean decibels = true;
    private boolean large;
    private int xChannel;
    private int selected;
    /** Curseur tenu à la souris ; -1 sinon. */
    private int dragged = -1;
    private int channels;
    private ScopeCapture last = ScopeCapture.EMPTY;
    private Spectrum spectrum = Spectrum.NONE;
    private ScopeCapture spectrumOf;
    private int spectrumChannel;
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

    /** @return {@code true} si l'oscilloscope doit prendre presque tout l'écran */
    boolean large() {
        return large;
    }

    TriggerSettings trigger() {
        return trigger;
    }

    // ---- Boutons ---------------------------------------------------------------------

    /**
     * Crée les boutons. À appeler après {@link #setBounds}.
     *
     * @param add     ajoute un bouton à l'écran
     * @param faster  raccourcit la base de temps
     * @param slower  l'allonge
     * @param restart relance la simulation à t = 0
     * @param resize  reconstruit l'écran après un changement de taille du panneau
     * @return l'abscisse libre à droite des réglages de base, pour le bouton « Écouter »
     */
    int init(Consumer<Button> add, Runnable faster, Runnable slower, Runnable restart, Runnable resize) {
        widgets.clear();
        labels.clear();
        marks.clear();
        for (Tab each : Tab.values()) {
            widgets.put(each, new ArrayList<>());
        }
        int left = x + 2;
        int top = y + 2;
        int row = top + 13;

        int next = left;
        for (Tab each : Tab.values()) {
            String key = "tab." + each.name().toLowerCase(Locale.ROOT);
            marks.put(button(add, null, next, top, 34, () -> text(key), key, () -> tab = each), () -> tab == each);
            next += 35;
        }
        button(add, null, x + width - 14, top, 12, () -> Component.literal(large ? "⤓" : "⤒"), "resize",
                () -> {
                    large = !large;
                    resize.run();
                });
        button(add, null, x + width - 27, top, 12, () -> Component.literal("↻"), "restart", () -> {
            trigger = trigger.rearmed();
            restart.run();
        });
        Button rearm = button(add, null, x + width - 40, top, 12, () -> Component.literal("▶"), "rearm",
                () -> trigger = trigger.rearmed());
        labels.add(() -> rearm.visible = trigger.mode() == TriggerSettings.Mode.SINGLE);

        button(add, Tab.BASE, left, row, 12, () -> Component.literal("−"), "faster", faster);
        button(add, Tab.BASE, left + 62, row, 12, () -> Component.literal("+"), "slower", slower);
        button(add, Tab.BASE, left + 78, row, 12, () -> Component.literal("−"), "scale_down",
                () -> changeScale(-1));
        button(add, Tab.BASE, left + 92, row, 12, () -> Component.literal("+"), "scale_up", () -> changeScale(1));
        button(add, Tab.BASE, left + 106, row, 28, () -> text("auto"), "scale_auto", () -> chosen[selected] = -1);

        button(add, Tab.TRIGGER, left, row, 34,
                () -> text("mode." + trigger.mode().name().toLowerCase(Locale.ROOT)), "mode",
                () -> trigger = trigger.withMode(next(TriggerSettings.Mode.values(), trigger.mode())));
        button(add, Tab.TRIGGER, left + 35, row, 22, () -> channelName(trigger.channel()), "trigger_channel",
                () -> trigger = trigger.withChannel((trigger.channel() + 1) % Math.max(1, channels))
                        .withLevel(Double.NaN));
        button(add, Tab.TRIGGER, left + 58, row, 12,
                () -> Component.literal(trigger.edge() == TriggerSettings.Edge.RISING ? "↑" : "↓"), "edge",
                () -> trigger = trigger.withEdge(next(TriggerSettings.Edge.values(), trigger.edge())));
        button(add, Tab.TRIGGER, left + 71, row, 12, () -> Component.literal("−"), "level_down",
                () -> moveLevel(-1));
        button(add, Tab.TRIGGER, left + 84, row, 36, this::levelText, "level",
                () -> trigger = trigger.withLevel(Double.NaN));
        button(add, Tab.TRIGGER, left + 121, row, 12, () -> Component.literal("+"), "level_up",
                () -> moveLevel(1));
        button(add, Tab.TRIGGER, left + 134, row, 24,
                () -> Component.literal(Math.round(trigger.hysteresisShare() * 100) + "%"), "hysteresis",
                () -> trigger = trigger.withHysteresis(nextHysteresis()));

        button(add, Tab.VIEW, left, row, 30, () -> text("view." + view.name().toLowerCase(Locale.ROOT)), "view",
                () -> view = next(View.values(), view));
        marks.put(button(add, Tab.VIEW, left + 31, row, 30, () -> text("measures"), "measures",
                () -> measuresOn = !measuresOn), () -> measuresOn);
        marks.put(button(add, Tab.VIEW, left + 62, row, 30, () -> text("cursors"), "cursors",
                () -> cursorsOn = !cursorsOn), () -> cursorsOn);
        Button source = button(add, Tab.VIEW, left + 93, row, 36,
                () -> Component.literal("X:").append(channelName(xChannel)), "x_channel",
                () -> xChannel = (xChannel + 1) % Math.max(1, channels));
        Button axis = button(add, Tab.VIEW, left + 93, row, 30, () -> text(logFrequency ? "log" : "linear"),
                "frequency_axis", () -> logFrequency = !logFrequency);
        Button unit = button(add, Tab.VIEW, left + 124, row, 22,
                () -> Component.literal(decibels ? "dB" : "V"), "amplitude_unit", () -> decibels = !decibels);
        labels.add(() -> {
            source.visible = tab == Tab.VIEW && view == View.XY;
            axis.visible = tab == Tab.VIEW && view == View.FFT;
            unit.visible = tab == Tab.VIEW && view == View.FFT;
        });
        refreshButtons();
        return left + 138;
    }

    /** Ajoute à l'onglet de base un bouton créé par l'écran. */
    void addToBase(AbstractWidget widget) {
        widgets.get(Tab.BASE).add(widget);
        widget.visible = tab == Tab.BASE;
    }

    private Button button(Consumer<Button> add, Tab of, int left, int top, int size,
                          java.util.function.Supplier<Component> label, String tooltipKey, Runnable action) {
        Button button = Button.builder(label.get(), pressed -> {
            action.run();
            refreshButtons();
        }).bounds(left, top, size, 12)
                .tooltip(Tooltip.create(text("tip." + tooltipKey))).build();
        add.accept(button);
        labels.add(() -> button.setMessage(label.get()));
        if (of != null) {
            widgets.get(of).add(button);
        }
        return button;
    }

    private void refreshButtons() {
        widgets.forEach((each, list) -> list.forEach(widget -> widget.visible = each == tab));
        labels.forEach(Runnable::run);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("screen.siliciumcraft.scope." + key, arguments);
    }

    private static Component channelName(int channel) {
        return text("selected", channel + 1);
    }

    private static <E> E next(E[] all, E current) {
        return all[(Arrays.asList(all).indexOf(current) + 1) % all.length];
    }

    private double nextHysteresis() {
        for (double share : HYSTERESIS) {
            if (share > trigger.hysteresisShare()) {
                return share;
            }
        }
        return HYSTERESIS[0];
    }

    private void changeScale(int delta) {
        chosen[selected] = Math.clamp(shown[selected] + delta, 0, SCALES - 1);
    }

    private void moveLevel(int direction) {
        double from = Double.isNaN(trigger.level()) ? last.level() : trigger.level();
        double step = LEVEL_STEP * scale(shown[Math.min(trigger.channel(), shown.length - 1)]);
        // Arrondi sur le pas : on retrouve ainsi exactement 0 V.
        trigger = trigger.withLevel(Double.isNaN(from) ? 0.0 : (Math.round(from / step) + direction) * step);
    }

    private Component levelText() {
        if (Double.isNaN(trigger.level())) {
            return text("auto");
        }
        return Component.literal(SiValue.format(trigger.level()) + unit(trigger.channel()));
    }

    private String unit(int channel) {
        return channel < last.channels() && last.current()[channel] ? "A" : "V";
    }

    // ---- Souris ----------------------------------------------------------------------

    private double plotLeft() {
        return x + 2;
    }

    private double plotRight() {
        return x + width - 2;
    }

    private double plotTop() {
        return y + HEADER;
    }

    /** Largeur d'une case de la légende : quatre par ligne au plus, davantage de place avec moins de voies. */
    private int cellWidth() {
        return (width - 8) / Math.max(2, channels);
    }

    /** Un clic choisit une voie dans la légende, ou prend le curseur le plus proche. */
    void click(double mouseX, double mouseY) {
        if (mouseX < plotLeft() || mouseX >= plotRight() || mouseY < plotTop() || mouseY >= y + height) {
            return;
        }
        if (mouseY < plotTop() + 2 + LINE) {
            int channel = (int) ((mouseX - x - 4) / cellWidth());
            if (channel >= 0 && channel < channels) {
                selected = channel;
                refreshButtons();
                return;
            }
        }
        if (cursorsOn && view != View.XY) {
            double at = fraction(mouseX);
            dragged = Math.abs(at - cursors[0]) <= Math.abs(at - cursors[1]) ? 0 : 1;
            cursors[dragged] = at;
        }
    }

    /** @return {@code true} si la souris tient un curseur */
    boolean drag(double mouseX) {
        if (dragged < 0) {
            return false;
        }
        cursors[dragged] = fraction(mouseX);
        return true;
    }

    void release() {
        dragged = -1;
    }

    private double fraction(double mouseX) {
        return Math.clamp((mouseX - plotLeft()) / (plotRight() - plotLeft()), 0.0, 1.0);
    }

    // ---- Dessin ----------------------------------------------------------------------

    private static double scale(int index) {
        int[] series = {1, 2, 5};
        return series[index % 3] * Math.pow(10, FIRST_DECADE + index / 3);
    }

    private static int autoIndex(double peak, double floor) {
        int index = 0;
        // Marge sur le pas le plus sensible : 1e-6 calculé par une puissance ne vaut pas exactement 1e-6.
        while (index < SCALES - 1 && (scale(index) < floor * 0.999 || scale(index) * HALF_DIVISIONS < peak)) {
            index++;
        }
        return index;
    }

    private void updateScales(ScopeCapture capture) {
        for (int i = 0; i < capture.channels(); i++) {
            double peak = 0;
            for (double value : capture.values()[i]) {
                if (!Double.isNaN(value)) {
                    peak = Math.max(peak, Math.abs(value));
                }
            }
            shown[i] = chosen[i] >= 0 ? chosen[i] : autoIndex(peak, capture.current()[i] ? AUTO_FLOOR_A : AUTO_FLOOR);
        }
    }

    private PlotAxis voltageAxis(int channel) {
        double full = HALF_DIVISIONS * scale(shown[channel]);
        return PlotAxis.linear(-full, full);
    }

    /**
     * @param probeCount nombre de sondes du schéma
     * @param capture    écran à jour de la simulation, s'il existe
     */
    void render(GuiGraphics graphics, Font font, CanvasPainter painter, double guiScale,
                int probeCount, Optional<ScopeCapture> capture, TimeBase timeBase, Locale locale) {
        channels = probeCount;
        selected = Math.min(selected, Math.max(0, probeCount - 1));
        xChannel = Math.min(xChannel, Math.max(0, probeCount - 1));
        if (trigger.channel() >= Math.max(1, probeCount)) {
            trigger = trigger.withChannel(0).withLevel(Double.NaN);
        }
        // Pendant le premier pas d'une simulation relancée, il n'y a encore rien à montrer.
        last = capture.filter(c -> c.channels() == probeCount).orElse(ScopeCapture.EMPTY);
        updateScales(last);
        refreshButtons();
        marks.forEach((button, on) -> {
            if (button.visible && on.getAsBoolean()) {
                graphics.fill(button.getX() + 1, button.getBottom() - 1, button.getRight() - 1, button.getBottom() + 1,
                        ACTIVE);
            }
        });

        double left = plotLeft() * guiScale;
        double right = plotRight() * guiScale;
        double top = plotTop() * guiScale;
        double bottom = (y + height - 2) * guiScale;
        double thick = Math.max(1, Math.round(guiScale / 2));

        List<Component> notes = new ArrayList<>();
        painter.draw(() -> {
            painter.rect(left, top, right, bottom, BACKGROUND);
            switch (view) {
                case TIME -> drawTime(painter, left, top, right, bottom, thick);
                case XY -> drawXy(painter, left, top, right, bottom, thick);
                case FFT -> drawSpectrum(painter, left, top, right, bottom, (int) Math.max(1, guiScale), thick,
                        notes, locale);
            }
        });

        if (probeCount == 0) {
            graphics.drawCenteredString(font, text("empty"), x + width / 2,
                    (int) (plotTop() + y + height) / 2 - 4, TEXT);
            return;
        }
        legend(graphics, font, locale);
        readouts(graphics, font, notes, timeBase, locale);
    }

    private void drawTime(CanvasPainter painter, double left, double top, double right, double bottom,
                          double thick) {
        double span = last.windowS() > 0 ? last.windowS() : 1.0;
        PlotAxis time = PlotAxis.linear(last.startS(), last.startS() + span);
        Plot grid = new Plot(left, top, right, bottom, time, PlotAxis.linear(-HALF_DIVISIONS, HALF_DIVISIONS));
        List<Double> columns = new ArrayList<>();
        for (int i = 0; i <= TimeBase.DIVISIONS; i++) {
            columns.add(time.value((double) i / TimeBase.DIVISIONS));
        }
        grid.grid(painter, columns, grid.y().ticks(2 * HALF_DIVISIONS), GRATICULE, AXIS);
        for (int i = 0; i < last.channels(); i++) {
            new Plot(left, top, right, bottom, time, voltageAxis(i))
                    .envelope(painter, last.timesS(), last.values()[i], thick + 1, CHANNEL_COLORS[i]);
        }
        if (!Double.isNaN(last.triggerS())) { // repères en haut et en bas, à la date du déclenchement
            double px = Math.floor(grid.pixelX(last.triggerS()));
            double mark = (bottom - top) / 12;
            painter.rect(px, top, px + thick, top + mark, TRIGGER);
            painter.rect(px, bottom - mark, px + thick, bottom, TRIGGER);
        }
        if (!Double.isNaN(last.level()) && trigger.channel() < last.channels()) { // niveau, sur les bords
            Plot level = new Plot(left, top, right, bottom, time, voltageAxis(trigger.channel()));
            double py = Math.floor(Math.clamp(level.pixelY(last.level()), top, bottom - thick));
            double mark = (right - left) / 20;
            painter.rect(left, py, left + mark, py + thick, TRIGGER);
            painter.rect(right - mark, py, right, py + thick, TRIGGER);
        }
        drawCursors(painter, grid, thick);
    }

    private void drawXy(CanvasPainter painter, double left, double top, double right, double bottom,
                        double thick) {
        int half = TimeBase.DIVISIONS / 2;
        double full = half * (xChannel < last.channels() ? scale(shown[xChannel]) : 1.0);
        PlotAxis horizontal = PlotAxis.linear(-full, full);
        Plot grid = new Plot(left, top, right, bottom, horizontal,
                PlotAxis.linear(-HALF_DIVISIONS, HALF_DIVISIONS));
        List<Double> columns = new ArrayList<>();
        for (int i = -half; i <= half; i++) {
            columns.add(full * i / half);
        }
        grid.grid(painter, columns, grid.y().ticks(2 * HALF_DIVISIONS), GRATICULE, AXIS);
        if (selected < last.channels()) {
            new Plot(left, top, right, bottom, horizontal, voltageAxis(selected))
                    .path(painter, last.values()[xChannel], last.values()[selected], thick + 1,
                            CHANNEL_COLORS[selected]);
        }
    }

    private void drawSpectrum(CanvasPainter painter, double left, double top, double right, double bottom,
                              int textScale, double thick, List<Component> notes, Locale locale) {
        Spectrum found = spectrum();
        double[] amplitudes = found.amplitudes();
        if (amplitudes.length == 0) {
            return;
        }
        int peak = found.peakBin();
        double highest = 0;
        for (double amplitude : amplitudes) {
            highest = Math.max(highest, amplitude);
        }
        int lastBin = MIN_SHOWN_BINS;
        for (int k = lastBin; k < amplitudes.length; k++) {
            if (amplitudes[k] > highest * SIGNIFICANT) {
                lastBin = k;
            }
        }
        double nyquistHz = found.frequencyHz(amplitudes.length - 1);
        PlotAxis frequency = logFrequency ? PlotAxis.logarithmic(found.binHz(), nyquistHz)
                : PlotAxis.linear(0.0, Math.min(nyquistHz, PlotAxis.niceCeil(found.frequencyHz(lastBin))));

        double[] hertz = new double[amplitudes.length];
        double[] values = new double[amplitudes.length];
        double floorDb = 0;
        PlotAxis level;
        if (decibels) {
            double topDb = 20 * Math.ceil(Math.log10(Math.max(highest, 1.0e-6)) + 1.0e-9);
            floorDb = topDb - DB_SPAN;
            level = PlotAxis.linear(floorDb, topDb);
        } else {
            level = PlotAxis.linear(0.0, PlotAxis.niceCeil(Math.max(highest, AUTO_FLOOR)));
        }
        for (int k = 0; k < amplitudes.length; k++) {
            // En logarithmique, la composante continue (0 Hz) n'a pas de place.
            hertz[k] = logFrequency && k == 0 ? Double.NaN : found.frequencyHz(k);
            values[k] = decibels ? Math.max(floorDb, 20 * Math.log10(amplitudes[k])) : amplitudes[k];
        }
        Plot plot = new Plot(left, top, right, bottom, frequency, level);
        plot.grid(painter, frequency.ticks(5), level.ticks(4), GRATICULE, AXIS);
        plot.envelope(painter, hertz, values, thick, CHANNEL_COLORS[selected]);
        plot.labels(painter, frequency.ticks(5), SiValue::format, level.ticks(4), SiValue::format, textScale,
                DIM_TEXT);
        drawCursors(painter, plot, thick);

        fftNotes(found, frequency, notes, locale);
    }

    /** Les lignes de texte du spectre : une seule sur un petit écran, pour ne pas le cacher. */
    private void fftNotes(Spectrum found, PlotAxis frequency, List<Component> notes, Locale locale) {
        double[] amplitudes = found.amplitudes();
        String unit = unit(selected);
        int peak = found.peakBin();
        Component peakLine = text("fft.peak", quantity(found.frequencyHz(peak), "Hz", locale),
                quantity(amplitudes[peak], unit, locale));
        Component cursorLine = null;
        if (cursorsOn) {
            int[] bins = new int[2];
            for (int i = 0; i < 2; i++) {
                bins[i] = (int) Math.clamp(Math.round(frequency.value(cursors[i]) / found.binHz()), 0,
                        amplitudes.length - 1);
            }
            double delta = decibels ? 20 * (Math.log10(amplitudes[bins[1]]) - Math.log10(amplitudes[bins[0]]))
                    : amplitudes[bins[1]] - amplitudes[bins[0]];
            if (!Double.isFinite(delta)) {
                delta = Double.NaN; // une raie nulle n'a pas de niveau en décibels
            }
            cursorLine = text("cursor.frequency",
                    quantity(found.frequencyHz(bins[1]) - found.frequencyHz(bins[0]), "Hz", locale),
                    decibels ? String.format(locale, "%.1f dB", delta) : quantity(delta, unit, locale));
        }
        if (roomy()) {
            notes.add(text("fft.axes", quantity(frequency.max(), "Hz", locale),
                    quantity(found.binHz(), "Hz", locale)));
            if (peak > 0) {
                notes.add(peakLine);
            }
            if (cursorLine != null) {
                notes.add(cursorLine);
            }
        } else {
            notes.add(cursorLine != null ? cursorLine : text("fft.bin", quantity(found.binHz(), "Hz", locale),
                    quantity(found.frequencyHz(peak), "Hz", locale)));
        }
    }

    /** @return {@code true} si le tracé est assez haut pour plusieurs lignes de texte */
    private boolean roomy() {
        return height - HEADER >= ROOMY_HEIGHT;
    }

    /** Le spectre de la voie choisie, recalculé seulement quand l'écran ou la voie change. */
    private Spectrum spectrum() {
        if (last != spectrumOf || selected != spectrumChannel) {
            spectrumOf = last;
            spectrumChannel = selected;
            spectrum = selected < last.channels()
                    ? Spectrum.of(last.timesS(), last.values()[selected], last.startS(), last.endS())
                    : Spectrum.NONE;
        }
        return spectrum;
    }

    private void drawCursors(CanvasPainter painter, Plot plot, double thick) {
        if (cursorsOn) {
            for (double cursor : cursors) {
                plot.cursor(painter, cursor, thick, CURSOR);
            }
        }
    }

    private static String quantity(double value, String unit, Locale locale) {
        // Les périodes et les écarts de temps descendent sous la microseconde.
        return unit.equals("s") ? EngineeringFormat.formatFine(value, unit, locale)
                : EngineeringFormat.format(value, unit, locale);
    }

    /** Une case par voie avec sa valeur instantanée, puis le calibre et l'état. */
    private void legend(GuiGraphics graphics, Font font, Locale locale) {
        int top = y + HEADER + 2;
        for (int i = 0; i < last.channels(); i++) {
            line(graphics, font, Component.literal(legendValue(font, i, locale)),
                    x + 4 + i * cellWidth(), top, CHANNEL_COLORS[i], i == selected);
        }
        if (selected >= last.channels()) {
            return;
        }
        String range = SiValue.format(scale(shown[selected])) + unit(selected) + "/div";
        if (view == View.XY) {
            range = "X " + SiValue.format(scale(shown[xChannel])) + unit(xChannel) + "  Y " + range;
        } else if (view == View.FFT) { // le calibre ne sert pas ici ; l'axe a ses propres graduations
            range = decibels ? "0 dB = 1 " + unit(selected) : unit(selected);
        }
        line(graphics, font, Component.literal(range), x + 4, top + LINE, CHANNEL_COLORS[selected], false);
        Component state = text("state." + last.state().name().toLowerCase(Locale.ROOT));
        int scaleRoom = view == View.FFT ? font.width("-100") + 4 : 0; // graduations de l'axe vertical
        line(graphics, font, state, x + width - 8 - scaleRoom - font.width(state), top + LINE,
                last.state() == ScopeCapture.State.ROLL ? DIM_TEXT : TRIGGER, false);
    }

    /**
     * La valeur d'une voie dans sa case. Trop longue, elle perd des chiffres, puis son unité : un nombre
     * coupé au milieu se lirait comme un autre nombre.
     */
    private String legendValue(Font font, int channel, Locale locale) {
        String name = (channel + 1) + " ";
        double value = last.last(channel);
        String unit = unit(channel);
        int room = cellWidth() - 5;
        String text = name + quantity(value, unit, locale);
        for (int digits = 2; digits > 0 && font.width(text) > room; digits--) {
            text = name + (Double.isFinite(value)
                    ? SiValue.format(new BigDecimal(value).round(new MathContext(digits)).doubleValue())
                            .replace('.', DecimalFormatSymbols.getInstance(locale).getDecimalSeparator()) + unit
                    : "—");
        }
        return font.width(text) > room ? Integer.toString(channel + 1) : text;
    }

    /** Mesures et curseurs, en bas de l'écran de l'oscilloscope. */
    private void readouts(GuiGraphics graphics, Font font, List<Component> notes, TimeBase timeBase,
                          Locale locale) {
        List<Component> lines = new ArrayList<>(notes);
        boolean cursorsShown = cursorsOn && view == View.TIME && selected < last.channels();
        if (measuresOn && view == View.TIME && selected < last.channels() && (!cursorsShown || roomy())) {
            Measurements m = Measurements.of(last.timesS(), last.values()[selected], last.startS(), last.endS());
            String unit = unit(selected);
            if (roomy()) {
                lines.add(text("measure.period", quantity(m.frequencyHz(), "Hz", locale),
                        quantity(m.periodS(), "s", locale),
                        Double.isNaN(m.duty()) ? "—" : Math.round(m.duty() * 100) + " %"));
                lines.add(text("measure.levels", quantity(m.mean(), unit, locale),
                        quantity(m.rms(), unit, locale)));
                lines.add(text("measure.peaks", quantity(m.peakToPeak(), unit, locale),
                        quantity(m.min(), unit, locale), quantity(m.max(), unit, locale)));
            } else { // une seule ligne : l'oscilloscope agrandi montre le reste
                lines.add(text("measure.short", quantity(m.frequencyHz(), "Hz", locale),
                        quantity(m.rms(), unit, locale)));
            }
        }
        if (cursorsShown) {
            double a = last.startS() + cursors[0] * last.windowS();
            double b = last.startS() + cursors[1] * last.windowS();
            String delta = quantity(last.valueAt(selected, b) - last.valueAt(selected, a), unit(selected), locale);
            if (roomy()) {
                lines.add(text("cursor.time", quantity(b - a, "s", locale),
                        quantity(1.0 / Math.abs(b - a), "Hz", locale)));
                lines.add(text("cursor.volts", delta));
            } else {
                lines.add(text("cursor.short", quantity(b - a, "s", locale), delta));
            }
        }
        // Sur le spectre, la ligne du bas porte les fréquences.
        int top = y + height - 3 - LINE * lines.size() - (view == View.FFT ? LINE : 0);
        for (int i = 0; i < lines.size(); i++) {
            line(graphics, font, lines.get(i), x + 4, top + LINE * i, TEXT, false);
        }
    }

    private static void line(GuiGraphics graphics, Font font, Component text, int left, int top,
                             int color, boolean highlighted) {
        graphics.fill(left, top - 1, left + 4 + font.width(text), top + 9,
                highlighted ? SELECTED_BACKGROUND : TEXT_BACKGROUND);
        graphics.drawString(font, text, left + 2, top, color, false);
    }

    /** @return la durée d'une division, par exemple « 1ms/div » */
    static String timeLabel(TimeBase timeBase) {
        return SiValue.format(timeBase.divisionS()) + "s/div";
    }
}
