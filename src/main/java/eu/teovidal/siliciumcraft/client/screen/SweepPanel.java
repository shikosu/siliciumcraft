package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.plot.Plot;
import eu.teovidal.siliciumcraft.client.plot.PlotAxis;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult.Trace;
import eu.teovidal.siliciumcraft.sim.curves.Range;
import eu.teovidal.siliciumcraft.sim.curves.Reading;
import eu.teovidal.siliciumcraft.sim.curves.Stimulus;
import eu.teovidal.siliciumcraft.sim.curves.SweepSettings;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Courbes en régime continu : une grandeur varie, une deuxième donne une famille. Les réglages tiennent dans trois
 * onglets, comme ceux de l'oscilloscope. Les calculs sont dans {@code sim.curves}.
 */
final class SweepPanel extends CurvePanel {

    enum Tab { VARIABLE, FAMILY, AXES }

    // ---- Disposition, en pixels d'interface ------------------------------------------
    static final int TAB_WIDTH = 40;
    static final int NAME_WIDTH = 40;
    static final int FIELD_WIDTH = 42;
    static final int FAMILY_FIELD_WIDTH = 34;
    static final int COUNT_WIDTH = 18;
    /** Place d'une unité après les champs. */
    static final int UNIT_WIDTH = 11;
    static final int Y_WIDTH = 68;
    static final int X_WIDTH = 52;
    static final int TRIP_WIDTH = 16;

    /** Couleurs d'une famille, de la première courbe à la dernière. */
    private static final int[] FAMILY_COLORS = {0x5B8CFF, 0x4AD8FF, 0x7CF07C, 0xFFD84A, 0xFF6B4A};
    /** Le retour est la même couleur, assombrie. */
    private static final double BACK_SHADE = 0.55;
    /** Étendue minimale de l'ordonnée : 1 mV ou 1 nA. */
    private static final double MIN_SPAN_V = 1.0e-3;
    private static final double MIN_SPAN_A = 1.0e-9;
    /** Au-delà de cet écart, en fraction de l'étendue, l'aller et le retour diffèrent à l'œil. */
    private static final double SAME_WAY = 0.02;

    private final SweepSettings settings = new SweepSettings();
    private Tab tab = Tab.VARIABLE;
    /** Courbe et point du curseur ; −1 sans curseur. */
    private int cursorTrace = -1;
    private int cursorPoint;
    /** Zone et courbes de la dernière image, pour la souris ; {@code null} avant. */
    private Plot shown;
    private List<Trace> shownTraces = List.of();
    private double guiScale = 1.0;
    private RangeFields variableRange;
    private RangeFields familyRange;

    SweepPanel(Editor editor) {
        super(editor);
    }

    private SchematicDesign design() {
        return editor.design();
    }

    @Override
    void addControls(Font font, Consumer<AbstractWidget> add, int left, int firstRow, int secondRow) {
        int next = left;
        for (Tab each : Tab.values()) {
            String key = "tab." + each.name().toLowerCase(Locale.ROOT);
            button(add, next, firstRow, TAB_WIDTH, () -> text(key), () -> text("tip." + key), () -> tab = each);
            next += TAB_WIDTH + 1;
        }
        Map<Tab, List<Button>> buttons = new EnumMap<>(Tab.class);

        Button variable = button(add, left, secondRow, NAME_WIDTH, () -> nameOf(settings.variable(design())),
                () -> text("tip.variable"), () -> settings.nextVariable(design(), editor.selection()));
        buttons.put(Tab.VARIABLE, List.of(variable));
        variableRange = new RangeFields(font, add, left + NAME_WIDTH + 1, secondRow, FIELD_WIDTH,
                () -> settings.range(design()), () -> limits(settings.variable(design())),
                range -> settings.setRange(design(), range), () -> unit(settings.variable(design())));

        Button family = button(add, left, secondRow, NAME_WIDTH, () -> settings.family(design()).isPresent()
                        ? nameOf(settings.family(design())) : text("no_family"), () -> text("tip.family"),
                () -> settings.nextFamily(design(), editor.selection()));
        int fields = 2 * FAMILY_FIELD_WIDTH + ARROW_WIDTH + UNIT_WIDTH;
        Button count = button(add, left + NAME_WIDTH + 1 + fields, secondRow, COUNT_WIDTH,
                () -> Component.literal("×" + settings.count()), () -> text("tip.count"), settings::nextCount);
        buttons.put(Tab.FAMILY, List.of(family, count));
        familyRange = new RangeFields(font, add, left + NAME_WIDTH + 1, secondRow, FAMILY_FIELD_WIDTH,
                () -> settings.familyRange(design()), () -> limits(settings.family(design())),
                range -> settings.setFamilyRange(design(), range), () -> unit(settings.family(design())));

        buttons.put(Tab.AXES, List.of(
                button(add, left, secondRow, Y_WIDTH, () -> text("axis_y", settings.y(design())
                                .map(this::nameOf).orElse("—")), () -> text("tip.axis_y"),
                        () -> settings.nextY(design(), editor.selection())),
                button(add, left + Y_WIDTH + 1, secondRow, X_WIDTH,
                        () -> text("axis_x", nameOf(settings.x(design()))), () -> text("tip.axis_x"),
                        () -> settings.nextX(design())),
                button(add, left + Y_WIDTH + X_WIDTH + 2, secondRow, TRIP_WIDTH,
                        () -> Component.literal(settings.roundTrip() ? "⇄" : "→"),
                        () -> text(settings.roundTrip() ? "tip.round_trip" : "tip.one_way"),
                        settings::toggleRoundTrip)));
        onUpdate(() -> {
            buttons.forEach((each, list) -> list.forEach(button -> button.visible = each == tab));
            boolean several = settings.family(design()).isPresent();
            count.visible &= several;
            variableRange.setVisible(tab == Tab.VARIABLE && settings.variable(design()).isPresent());
            familyRange.setVisible(tab == Tab.FAMILY && several);
        });
    }

    private static Component nameOf(Optional<Stimulus> stimulus) {
        return Component.literal(stimulus.map(Stimulus::name).orElse("—"));
    }

    private static String unit(Optional<Stimulus> stimulus) {
        return stimulus.map(each -> each.kind().unit()).orElse("");
    }

    private static Range limits(Optional<Stimulus> stimulus) {
        return stimulus.map(Stimulus::limits).orElse(new Range(0.0, 1.0));
    }

    /** @return « CH1 », « I(Q1) » ou le nom de la grandeur balayée */
    private String nameOf(Reading reading) {
        return switch (reading) {
            case Reading.Variable ignored -> settings.variable(design()).map(Stimulus::name).orElse("—");
            case Reading.AtProbe probe -> channelName(design(), probe.at());
            case Reading.Through through -> "I(" + through.name() + ")";
        };
    }

    @Override
    Optional<CurveRequest.Missing> missing(SchematicDesign design) {
        return settings.missing(design);
    }

    @Override
    CurveRequest request(SchematicDesign design) {
        return settings.request(design);
    }

    /** L'onglet choisi est souligné, comme l'outil actif. */
    @Override
    void render(GuiGraphics graphics, Font font, CanvasPainter painter, double scale, Locale locale) {
        super.render(graphics, font, painter, scale, locale);
        int left = x + 2 + tab.ordinal() * (TAB_WIDTH + 1);
        graphics.fill(left + 1, y + 1 + ROW_HEIGHT, left + TAB_WIDTH - 1, y + 2 + ROW_HEIGHT, SheetEditorScreen.SELECTION);
    }

    // ---- Curseur --------------------------------------------------------------------------

    @Override
    void moveCursor(double mouseX, double mouseY) {
        if (shown == null) {
            return;
        }
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < shownTraces.size(); i++) {
            Trace trace = shownTraces.get(i);
            Plot.Nearest found = shown.nearest(trace.x(), trace.y(), mouseX * guiScale, mouseY * guiScale);
            if (found.distance() < nearest) {
                nearest = found.distance();
                cursorTrace = i;
                cursorPoint = found.index();
            }
        }
    }

    @Override
    void clearCursor() {
        cursorTrace = -1;
    }

    /** @return la courbe sous le curseur, si elle existe encore après un nouveau calcul */
    private Optional<Trace> cursorTrace(CurveResult.Sweep sweep) {
        return cursorTrace < 0 || cursorTrace >= sweep.traces().size()
                || Double.isNaN(sweep.traces().get(cursorTrace).y()[cursorPoint]) ? Optional.empty()
                : Optional.of(sweep.traces().get(cursorTrace));
    }

    // ---- Lecture ----------------------------------------------------------------------------

    private int color(CurveResult.Sweep sweep, Trace trace) {
        int curves = 1 + sweep.traces().stream().mapToInt(Trace::family).max().orElse(0);
        int color;
        if (curves > 1) {
            color = gradient((double) trace.family() / (curves - 1));
        } else {
            color = settings.y(design()).filter(Reading.AtProbe.class::isInstance).map(Reading.AtProbe.class::cast)
                    .map(probe -> channelColor(design(), probe.at())).orElse(ScopePanel.CHANNEL_COLORS[0]);
        }
        return 0xFF000000 | (trace.back() ? mix(0, color, BACK_SHADE) : color);
    }

    private static int gradient(double share) {
        double at = share * (FAMILY_COLORS.length - 1);
        int first = Math.min((int) at, FAMILY_COLORS.length - 2);
        return mix(FAMILY_COLORS[first], FAMILY_COLORS[first + 1], at - first);
    }

    private static int mix(int from, int to, double share) {
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            color |= (int) Math.round(a + (b - a) * share) << shift;
        }
        return color;
    }

    @Override
    List<Piece> readings(CurveResult result, Locale locale) {
        List<Piece> pieces = new ArrayList<>();
        if (!(result instanceof CurveResult.Sweep sweep)) {
            return pieces;
        }
        Optional<Stimulus> family = settings.family(design());
        cursorTrace(sweep).ifPresent(trace -> {
            pieces.add(piece(nameOf(settings.x(design())), trace.x()[cursorPoint], sweep.xUnit(), CURSOR, locale));
            settings.y(design()).ifPresent(y -> pieces.add(piece(nameOf(y), trace.y()[cursorPoint], sweep.yUnit(),
                    color(sweep, trace), locale)));
            if (!Double.isNaN(trace.familyValue())) {
                pieces.add(piece(family.map(Stimulus::name).orElse(""), trace.familyValue(), unit(family),
                        color(sweep, trace), locale));
            }
            if (trace.back()) {
                pieces.add(new Piece(text("way_back"), DIM_TEXT));
            }
        });
        if (sweep.truncated()) {
            pieces.add(new Piece(text("truncated"), NOTICE));
        } else if (sweep.missing() > 0) {
            pieces.add(new Piece(text("missing_points", sweep.missing()), NOTICE));
        }
        if (waysDiffer(sweep)) {
            pieces.add(new Piece(text("hysteresis"), TEXT));
        }
        if (cursorTrace(sweep).isPresent()) {
            return pieces; // la légende complète est dans l'infobulle de la courbe sans curseur
        }
        if (family.isPresent()) {
            pieces.add(new Piece(Component.literal(family.get().name()), DIM_TEXT));
            sweep.traces().stream().filter(trace -> !trace.back()).forEach(trace -> pieces.add(new Piece(
                    Component.literal(quantity(trace.familyValue(), unit(family), locale)), color(sweep, trace))));
        } else {
            settings.y(design()).ifPresent(y -> pieces.add(new Piece(text("extremes", nameOf(y),
                    quantity(lowest(sweep.traces(), Trace::y), sweep.yUnit(), locale),
                    quantity(highest(sweep.traces(), Trace::y), sweep.yUnit(), locale)), TEXT)));
        }
        return pieces;
    }

    private static Piece piece(String name, double value, String unit, int color, Locale locale) {
        return new Piece(Component.literal(name + " " + quantity(value, unit, locale)), color);
    }

    private static boolean waysDiffer(CurveResult.Sweep sweep) {
        double span = highest(sweep.traces(), Trace::y) - lowest(sweep.traces(), Trace::y);
        List<Trace> traces = sweep.traces();
        for (int i = 1; i < traces.size(); i++) {
            if (traces.get(i).back()) {
                double[] back = traces.get(i).y();
                double[] forward = traces.get(i - 1).y();
                for (int k = 0; k < back.length; k++) {
                    if (Math.abs(back[k] - forward[k]) > SAME_WAY * span) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    List<Component> notes(CurveResult result) {
        List<Component> notes = new ArrayList<>();
        if (result instanceof CurveResult.Sweep sweep) {
            if (waysDiffer(sweep)) {
                notes.add(text("note.hysteresis"));
            }
            if (sweep.truncated()) {
                notes.add(text("note.truncated"));
            } else if (sweep.missing() > 0) {
                notes.add(text("note.missing_points"));
            }
        }
        return notes;
    }

    // ---- Dessin -----------------------------------------------------------------------------

    /** @return la plus petite valeur ; 0 si tous les points manquent */
    private static double lowest(List<Trace> traces, Function<Trace, double[]> axis) {
        double lowest = Double.POSITIVE_INFINITY;
        for (Trace trace : traces) {
            for (double value : axis.apply(trace)) {
                if (value < lowest) { // jamais vrai pour un NaN
                    lowest = value;
                }
            }
        }
        return Double.isInfinite(lowest) ? 0.0 : lowest;
    }

    private static double highest(List<Trace> traces, Function<Trace, double[]> axis) {
        double highest = Double.NEGATIVE_INFINITY;
        for (Trace trace : traces) {
            for (double value : axis.apply(trace)) {
                if (value > highest) {
                    highest = value;
                }
            }
        }
        return Double.isInfinite(highest) ? 0.0 : highest;
    }

    @Override
    void draw(CanvasPainter painter, CurveResult result, Area area) {
        if (!(result instanceof CurveResult.Sweep sweep)) {
            return;
        }
        List<Trace> traces = sweep.traces();
        double left = lowest(traces, Trace::x);
        double right = highest(traces, Trace::x);
        // La grandeur balayée va exactement d'un bord à l'autre ; une sonde, elle, a des bornes quelconques.
        boolean swept = traces.getFirst().x() == traces.getFirst().variable();
        boolean logarithmic = swept && settings.variable(design()).filter(Stimulus::logarithmic).isPresent()
                && left > 0.0;
        PlotAxis x = !swept || !(right > left) ? PlotAxis.around(left, right, minSpan(sweep.xUnit()), area.columns())
                : logarithmic ? PlotAxis.logarithmic(left, right) : PlotAxis.linear(left, right);
        PlotAxis y = PlotAxis.around(lowest(traces, Trace::y), highest(traces, Trace::y), minSpan(sweep.yUnit()),
                area.rows());
        List<Double> columns = x.ticks(area.columns());
        List<Double> rows = y.ticks(area.rows());

        int scale = area.scale();
        double gutter = rows.stream().mapToInt(value -> painter.textWidth(tick(value, sweep.yUnit()), scale)).max()
                .orElse(0) + 3.0 * scale;
        Area inside = area.inside(gutter, 0.0);
        Plot plot = new Plot(inside.left(), inside.top(), inside.right(), inside.bottom(), x, y);
        plot.grid(painter, columns, rows, GRATICULE, AXIS);
        for (boolean back : new boolean[] {true, false}) { // l'aller passe par-dessus
            for (Trace trace : traces) {
                if (trace.back() == back) {
                    plot.path(painter, trace.x(), trace.y(), area.thick() + 1, color(sweep, trace));
                }
            }
        }
        plot.labelsBelow(painter, columns, value -> tick(value, sweep.xUnit()), scale, DIM_TEXT);
        plot.labelsBeside(painter, rows, value -> tick(value, sweep.yUnit()), false, scale, DIM_TEXT);
        cursorTrace(sweep).ifPresent(trace -> {
            plot.cursor(painter, x.fraction(trace.x()[cursorPoint]), area.thick(), AXIS);
            painter.disc(plot.pixelX(trace.x()[cursorPoint]), plot.pixelY(trace.y()[cursorPoint]), 2.5 * scale, CURSOR);
        });
        shown = plot;
        shownTraces = traces;
        guiScale = scale;
    }

    private static double minSpan(String unit) {
        return unit.equals("A") ? MIN_SPAN_A : MIN_SPAN_V;
    }
}
