package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.client.plot.Plot;
import eu.teovidal.siliciumcraft.client.plot.PlotAxis;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.BodeMeasures;
import eu.teovidal.siliciumcraft.sim.analog.FrequencyGrid;
import eu.teovidal.siliciumcraft.sim.curves.BodeSettings;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult;
import eu.teovidal.siliciumcraft.sim.curves.ModelLimit;
import eu.teovidal.siliciumcraft.sim.curves.Range;
import eu.teovidal.siliciumcraft.sim.curves.Stimulus;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Diagramme de Bode : gain à gauche, phase à droite, fréquence en bas. Les calculs sont dans {@code sim.curves}. */
final class BodePanel extends CurvePanel {

    // ---- Disposition, en pixels d'interface ------------------------------------------
    static final int INPUT_WIDTH = 60;
    static final int PROBE_WIDTH = 50;
    static final int FIELD_WIDTH = 44;
    /** Place du « ? » en plus des boutons de droite. */
    static final int HELP_WIDTH = 13;

    /** Pas des axes, en décibels et en degrés. */
    private static final double[] GAIN_STEPS_DB = {5, 10, 20, 30, 40, 60, 80};
    private static final double[] PHASE_STEPS_DEG = {15, 30, 45, 90, 180, 360};
    /** Un gain plus bas que ceci sous le maximum sort de l'écran : il écraserait le reste. */
    private static final double GAIN_SPAN_DB = 120.0;
    /** Une pente plus faible est un plateau, en décibels par décade. */
    private static final double FLAT_DB_PER_DEC = 1.0;
    /** Violet : aucune voie n'a cette couleur. */
    private static final int PHASE_COLOR = 0xFFB49CFF;
    private static final double CUTOFF_DB = 10.0 * Math.log10(2.0);

    private final BodeSettings settings = new BodeSettings();
    /** Fréquence du curseur, en hertz ; NaN sans curseur. */
    private double cursorHz = Double.NaN;
    /** Zone de la dernière image, pour la souris ; {@code null} avant. */
    private Plot shown;
    private double guiScale = 1.0;

    BodePanel(Editor editor) {
        super(editor);
    }

    @Override
    void addControls(Font font, Consumer<AbstractWidget> add, int left, int firstRow, int secondRow) {
        button(add, left, firstRow, INPUT_WIDTH, this::inputLabel, () -> text("tip.input"),
                () -> settings.nextInput(editor.design(), editor.selection()));
        Button probe = button(add, left + INPUT_WIDTH + 1, firstRow, PROBE_WIDTH, this::probeLabel,
                () -> text("tip.output"), () -> settings.nextProbe(editor.design()));
        Button help = button(add, x + width - RIGHT_BUTTONS - HELP_WIDTH, firstRow, 12, () -> Component.literal("?"),
                this::limits, () -> { });
        onUpdate(() -> {
            probe.active = settings.probe(editor.design()).isPresent();
            help.visible = !ModelLimit.of(editor.design()).isEmpty();
        });
        new RangeFields(font, add, left, secondRow, FIELD_WIDTH,
                () -> Optional.of(new Range(settings.startHz(), settings.stopHz())),
                () -> new Range(FrequencyGrid.MIN_HZ, FrequencyGrid.MAX_HZ),
                range -> settings.setRange(range.from(), range.to()), () -> "Hz");
    }

    private Component inputLabel() {
        Optional<Stimulus> input = settings.input(editor.design());
        return text(input.filter(each -> each.kind() == Stimulus.Kind.LOOP).isPresent() ? "loop" : "input",
                input.map(Stimulus::name).orElse("—"));
    }

    private Component probeLabel() {
        SchematicDesign design = editor.design();
        return text("output", settings.probe(design).map(probe -> channelName(design, probe)).orElse("—"));
    }

    /** Ce que les modèles ne savent pas faire, dit à l'endroit où ça compte. */
    private Component limits() {
        MutableComponent all = text("model.title").copy();
        for (ModelLimit limit : ModelLimit.of(editor.design())) {
            all.append("\n").append(text("model." + limit.name().toLowerCase(Locale.ROOT)));
        }
        return all;
    }

    @Override
    Optional<CurveRequest.Missing> missing(SchematicDesign design) {
        return settings.missing(design);
    }

    @Override
    CurveRequest request(SchematicDesign design) {
        return settings.request(design);
    }

    // ---- Curseur --------------------------------------------------------------------------

    @Override
    void moveCursor(double mouseX, double mouseY) {
        if (shown != null) {
            double share = (mouseX * guiScale - shown.left()) / (shown.right() - shown.left());
            // Un arrondi ne doit pas faire sortir le curseur de la plage, aux deux bords.
            cursorHz = Math.clamp(shown.x().value(Math.clamp(share, 0.0, 1.0)), shown.x().min(), shown.x().max());
        }
    }

    @Override
    void clearCursor() {
        cursorHz = Double.NaN;
    }

    /** @return le rang du point tracé le plus proche du curseur ; −1 sans curseur, ou s'il est hors de la plage */
    private int cursorPoint(BodeCurve curve) {
        double[] hertz = curve.hertz();
        if (!(cursorHz >= hertz[0] && cursorHz <= hertz[hertz.length - 1])) {
            return -1;
        }
        int after = Arrays.binarySearch(hertz, cursorHz);
        if (after >= 0) {
            return after;
        }
        int next = -after - 1;
        return cursorHz / hertz[next - 1] < hertz[next] / cursorHz ? next - 1 : next;
    }

    // ---- Lecture ----------------------------------------------------------------------------

    private int gainColor() {
        SchematicDesign design = editor.design();
        return settings.probe(design).map(probe -> channelColor(design, probe)).orElse(ScopePanel.CHANNEL_COLORS[0]);
    }

    private static String decibels(double value, String ratioUnit, Locale locale) {
        // Arrondi par un entier, qui n'a pas de zéro négatif : jamais « -0,0 dB ».
        return String.format(locale, "%.1f dB%s", Math.round(value * 10.0) / 10.0, ratioUnit);
    }

    private static String degrees(double value, Locale locale) {
        return String.format(locale, "%d°", Math.round(value));
    }

    private static String hertz(double value, Locale locale) {
        return EngineeringFormat.format(value, "Hz", locale);
    }

    @Override
    List<Piece> readings(CurveResult result, Locale locale) {
        List<Piece> pieces = new ArrayList<>();
        if (!(result instanceof CurveResult.Bode bode)) {
            return pieces;
        }
        BodeMeasures measures = bode.measures();
        int point = cursorPoint(bode.curve());
        if (point >= 0) {
            pieces.add(new Piece(Component.literal(hertz(bode.curve().hertz()[point], locale)), CURSOR));
            double phaseDeg = bode.curve().phaseDeg()[point];
            if (Double.isNaN(phaseDeg)) {
                pieces.add(new Piece(text("no_output"), DIM_TEXT));
            } else {
                pieces.add(new Piece(Component.literal(decibels(bode.curve().gainDb()[point], bode.ratioUnit(),
                        locale)), gainColor()));
                pieces.add(new Piece(Component.literal(degrees(phaseDeg, locale)), PHASE_COLOR));
            }
        }
        if (bode.severalStates()) {
            pieces.add(new Piece(text("several_states"), NOTICE));
        }
        if (bode.loop()) {
            measures.unityGain().ifPresent(unity -> pieces.add(
                    new Piece(text("margin", degrees(unity.phaseMarginDeg(), locale)), TEXT)));
        }
        if (missesPlateau(bode)) {
            pieces.add(new Piece(text("no_plateau"), NOTICE));
        }
        measures.cutoffs().forEach(cutoff -> pieces.add(new Piece(text("cutoff", hertz(cutoff.hertz(), locale)), TEXT)));
        pieces.add(new Piece(text("maximum", decibels(measures.maxGainDb(), bode.ratioUnit(), locale)), TEXT));
        measures.bandwidthHz().ifPresent(band -> pieces.add(new Piece(text("bandwidth", hertz(band, locale)), TEXT)));
        // Sans rapport de deux tensions, un gain de 1 n'a pas de sens.
        if (bode.ratioUnit().isEmpty()) {
            measures.unityGain().ifPresent(unity -> pieces.add(
                    new Piece(text("unity", hertz(unity.hertz(), locale)), TEXT)));
        }
        slope(pieces, "end_slope", measures.endSlopeDbPerDec());
        slope(pieces, "start_slope", measures.startSlopeDbPerDec());
        return pieces;
    }

    /** Une boucle se juge à sa marge : l'absence de plateau n'y gêne rien. */
    private static boolean missesPlateau(CurveResult.Bode bode) {
        return bode.measures().missesPlateau() && !bode.loop();
    }

    private static void slope(List<Piece> pieces, String key, double decibelsPerDecade) {
        if (Math.abs(decibelsPerDecade) > FLAT_DB_PER_DEC) {
            pieces.add(new Piece(text(key, Math.round(decibelsPerDecade)), TEXT));
        }
    }

    @Override
    List<Component> notes(CurveResult result) {
        List<Component> notes = new ArrayList<>();
        if (result instanceof CurveResult.Bode bode) {
            if (bode.severalStates()) {
                notes.add(text("note.several_states"));
            }
            if (missesPlateau(bode)) {
                notes.add(text("note.no_plateau"));
            }
            if (bode.loop()) {
                notes.add(text("note.loop"));
            }
            if (bode.reversedMeter()) {
                notes.add(text("note.reversed_meter"));
            }
        }
        return notes;
    }

    // ---- Dessin -----------------------------------------------------------------------------

    @Override
    void draw(CanvasPainter painter, CurveResult result, Area area) {
        if (!(result instanceof CurveResult.Bode bode)) {
            return;
        }
        BodeCurve curve = bode.curve();
        double highest = Arrays.stream(curve.gainDb()).max().orElseThrow();
        double lowest = Math.max(highest - GAIN_SPAN_DB, Arrays.stream(curve.gainDb()).min().orElseThrow());
        PlotAxis gain = PlotAxis.stepped(lowest, highest, area.rows(), GAIN_STEPS_DB);
        // Une courbe a toujours au moins un point au-dessus du plancher, et donc une phase.
        DoubleSummaryStatistics turned = Arrays.stream(curve.phaseDeg()).filter(Double::isFinite).summaryStatistics();
        PlotAxis phase = PlotAxis.stepped(turned.getMin(), turned.getMax(), area.rows(), PHASE_STEPS_DEG);
        PlotAxis frequency = PlotAxis.logarithmic(curve.hertz()[0], curve.hertz()[curve.size() - 1]);
        List<Double> gains = gain.divisions(area.rows());
        List<Double> phases = phase.divisions(area.rows());
        List<Double> hertz = frequency.ticks(area.columns());

        int scale = area.scale();
        Area plot = area.inside(widest(painter, gains, scale, ""), widest(painter, phases, scale, "°"));
        Plot gainPlot = new Plot(plot.left(), plot.top(), plot.right(), plot.bottom(), frequency, gain);
        Plot phasePlot = new Plot(plot.left(), plot.top(), plot.right(), plot.bottom(), frequency, phase);
        gainPlot.grid(painter, hertz, gains, GRATICULE, AXIS);
        phasePlot.envelope(painter, curve.hertz(), curve.phaseDeg(), area.thick(), PHASE_COLOR);
        gainPlot.envelope(painter, curve.hertz(), Plot.croppedBelow(curve.gainDb(), gain.min()), area.thick() + 1, gainColor());
        double levelDb = bode.measures().plateauDb() - CUTOFF_DB;
        if (levelDb > gain.min()) {
            for (BodeMeasures.Cutoff cutoff : bode.measures().cutoffs()) {
                painter.disc(gainPlot.pixelX(cutoff.hertz()), gainPlot.pixelY(levelDb), 2.0 * scale, gainColor());
            }
        }
        gainPlot.labelsBelow(painter, hertz, SiValue::format, scale, DIM_TEXT);
        gainPlot.labelsBeside(painter, gains, value -> tick(value, ""), false, scale, gainColor());
        phasePlot.labelsBeside(painter, phases, value -> tick(value, "") + "°", true, scale, PHASE_COLOR);
        int point = cursorPoint(curve);
        if (point >= 0) {
            gainPlot.cursor(painter, frequency.fraction(curve.hertz()[point]), area.thick(), CURSOR);
        }
        shown = gainPlot;
        guiScale = scale;
    }

    private static double widest(CanvasPainter painter, List<Double> ticks, int scale, String suffix) {
        return ticks.stream().mapToInt(value -> painter.textWidth(tick(value, "") + suffix, scale)).max().orElse(0)
                + 3.0 * scale;
    }
}
