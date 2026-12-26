package eu.teovidal.siliciumcraft.client.screen;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiConsumer;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.curves.CurveCalculation;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveSession;
import eu.teovidal.siliciumcraft.sim.schematic.AudioParts;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcChecker;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.ParamSpec;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSession;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Éditeur électronique : palette à gauche, feuille au centre, propriétés à droite, oscilloscope en
 * bas. L'écran ne fait que traduire la souris et le clavier en appels à {@link SchematicEditor} et
 * dessiner le résultat ; la simulation d'aperçu tourne sur le fil de {@link PreviewSession}.
 */
public class ElectronicEditorScreen extends SheetEditorScreen<SchematicDesign> {

    // ---- Disposition, en pixels d'interface ------------------------------------------
    /** Hauteur d'une ligne de légende, sur le haut de la feuille. */
    private static final int LEGEND_LINE = 13;
    /** Onglets qui choisissent l'instrument, posés sur le bas de la feuille. */
    private static final int INSTRUMENT_TAB_HEIGHT = 12;
    /** Largeur d'une infobulle, celle des boutons du jeu. */
    private static final int TOOLTIP_WIDTH = 170;
    /** Hauteur laissée à la feuille quand l'oscilloscope est agrandi. */
    private static final int SMALL_CANVAS = 60;
    /** Un cran de molette tourne un potentiomètre de cette part de sa course. */
    private static final double WIPER_NOTCH = 0.05;
    /** Largeur de la barre de l'échelle des couleurs. */
    private static final int VOLTAGE_BAR_WIDTH = 40;
    private static final int PALETTE_WIDTH = 46;
    private static final int CELL_WIDTH = 22;
    /** En dessous, les symboles de la palette sont illisibles : elle défile. */
    private static final int MIN_CELL_HEIGHT = 18;
    /** Ordonnée du premier paramètre, sous le titre (deux lignes au plus) et le repère. */
    private static final int FIELDS_TOP = TOP + 36;

    // ---- Couleurs ---------------------------------------------------------------
    private static final int LOW_VOLTS = 0x5B8CFF;
    private static final int HIGH_VOLTS = 0xFF6B4A;
    private static final int NEGATIVE_VOLTS = 0xC060FF;
    private static final int MIDDLE_VOLTS = 0xC9CDB4;
    /** Cathode d'un tube : grise à froid, orange à chaud. */
    private static final int COLD_CATHODE = 0x808890;
    private static final int HOT_CATHODE = 0xFF8A1F;

    /** Un composant sain est gris clair ; il rougit en chauffant. */
    private static final int WARM = 0xFFC24A;
    private static final int RED_HOT = 0xFF3B1F;

    private static final long UNDO_GRACE_MS = 1_500;

    /** Au-delà de ce multiple de la limite, la valeur exacte n'a plus de sens (sans unité). */
    private static final double ABSURD_RATIO = 1.0e3;

    /** Ce que montre le bas de l'écran. */
    private enum Instrument { SCOPE, BODE, SWEEP }

    private record ValueField(ParamSpec param, EditBox box, String initial) {
    }

    private final SchematicEditor editor;
    private final ScopePanel scope = new ScopePanel();
    private final ListenControl listening = new ListenControl(this::say);
    private final BodePanel bode = new BodePanel(new CurveEditor());
    private final SweepPanel sweep = new SweepPanel(new CurveEditor());
    private Instrument instrument = Instrument.SCOPE;
    /** Taille des panneaux de courbes ; l'oscilloscope retient la sienne. */
    private boolean curvesLarge;
    private PreviewSession session;
    private CurveSession curves;
    private TimeBase timeBase = TimeBase.DEFAULT;
    private boolean framed;

    // ---- État dérivé du schéma, recalculé par refresh() ----------------------------
    private SchematicDesign analysed;
    private TimeBase analysedTimeBase;
    private int revision;
    /** Première révision de la simulation en cours : un réglage changé ne la relance pas. */
    private int runRevision;
    private NetMap nets;
    private Map<GridPoint, Integer> branches = Map.of();
    private List<ErcIssue> issues = List.of();

    private String placeKind = "";
    /** Première rangée visible de la palette. */
    private int paletteScroll;
    /** Aucun composant n'est retiré avant cette heure. */
    private long burnsFromMs;
    /** Composants en train de brûler : déjà retirés du schéma, encore visibles un instant. */
    private final List<BurnEffect> burning = new ArrayList<>();

    // ---- Widgets --------------------------------------------------------------------
    private Button familyButton;
    private Button probeButton;
    /** Absent quand le bas de l'écran montre autre chose que l'oscilloscope : {@code null}. */
    private Button listenButton;
    /** Oscilloscope, Bode, courbes : posés sur le bas de la feuille, donc dessinés après elle. */
    private final List<Button> instrumentTabs = new ArrayList<>();
    /** Proposé tant que la feuille audio est vide : il ne recouvre donc jamais un dessin. */
    private Button examplesButton;
    private final List<AbstractWidget> propertyWidgets = new ArrayList<>();
    private final List<ValueField> fields = new ArrayList<>();
    private Part shownPart;

    /**
     * @param design le plan à modifier
     * @param pinout son brochage, vide s'il n'en a pas
     * @param onSave envoie le plan au serveur, qui répond par {@link #showSaveResult}
     */
    public ElectronicEditorScreen(SchematicDesign design, Pinout pinout,
                                  BiConsumer<SchematicDesign, Pinout> onSave) {
        this(new SchematicEditor(design), design, pinout, onSave);
    }

    private ElectronicEditorScreen(SchematicEditor editor, SchematicDesign design, Pinout pinout,
                                   BiConsumer<SchematicDesign, Pinout> onSave) {
        super(Component.translatable("screen.siliciumcraft.editor.title"), editor, design, pinout, onSave);
        this.editor = editor;
    }

    // ---- Cycle de vie ------------------------------------------------------------------

    @Override
    public void added() {
        session = new PreviewSession();
        curves = new CurveSession();
        analysed = null; // relance la simulation
    }

    @Override
    public void removed() {
        if (session != null) {
            session.close();
            session = null;
        }
        if (curves != null) {
            curvePanel().ifPresent(CurvePanel::suspend); // un calcul inachevé sera refait au retour
            curves.close();
            curves = null;
        }
        listening.close();
    }

    @Override
    protected void init() {
        propertyWidgets.clear();
        fields.clear();
        shownPart = null;

        addNameBox(ToolbarLayout.electronic(width), SchematicLimits.MAX_NAME_LENGTH, editor.design().name());
        familyButton = button(ToolbarLayout.Slot.FAMILY, technologyName(technology()),
                "screen.siliciumcraft.editor.tip.family", this::nextFamily);
        addToolButtons();
        probeButton = button(ToolbarLayout.Slot.PROBE, Component.translatable("screen.siliciumcraft.editor.probe"),
                "screen.siliciumcraft.editor.tip.probe", () -> setTool(Tool.PROBE));
        addHistoryButtons();
        addPinoutButton();

        curvePanel().ifPresentOrElse(panel -> {
            listenButton = null;
            panel.setBounds(PALETTE_WIDTH, canvasBottom(), canvasRight() - PALETTE_WIDTH, instrumentHeight());
            panel.init(font, this::addRenderableWidget);
        }, this::initScope);
        addInstrumentTabs();
        addExamplesButton();

        if (!framed) {
            frameDesign();
            framed = true;
        }
        refresh();
    }

    private void initScope() {
        scope.setBounds(PALETTE_WIDTH, canvasBottom(), canvasRight() - PALETTE_WIDTH, instrumentHeight());
        int listenLeft = scope.init(this::addRenderableWidget,
                () -> changeTimeBase(timeBase.faster()), () -> changeTimeBase(timeBase.slower()),
                this::restart, this::rebuild);
        addListenButton(listenLeft, canvasBottom() + 15);
    }

    /** Refait les boutons après un changement de taille ou d'instrument. */
    private void rebuild() {
        commitFields();
        rebuildWidgets();
    }

    private int instrumentHeight() {
        boolean large = instrument == Instrument.SCOPE ? scope.large() : curvesLarge;
        return large ? height - STATUS - TOP - SMALL_CANVAS : Math.clamp(height * 36 / 100, 84, 180);
    }

    // ---- Bode et courbes ----------------------------------------------------------------

    /** @return le panneau de courbes affiché ; vide quand c'est l'oscilloscope */
    private Optional<CurvePanel> curvePanel() {
        return switch (instrument) {
            case SCOPE -> Optional.empty();
            case BODE -> Optional.of(bode);
            case SWEEP -> Optional.of(sweep);
        };
    }

    private void addInstrumentTabs() {
        instrumentTabs.clear();
        int left = PALETTE_WIDTH + 2;
        for (Instrument each : Instrument.values()) {
            String name = each.name().toLowerCase(Locale.ROOT);
            Component label = Component.translatable("screen.siliciumcraft.curve.instrument." + name);
            Button tab = addWidget(Button.builder(label, pressed -> show(each))
                    .bounds(left, canvasBottom() - INSTRUMENT_TAB_HEIGHT, font.width(label) + 8, INSTRUMENT_TAB_HEIGHT)
                    .tooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.curve.tip.instrument." + name)))
                    .build());
            instrumentTabs.add(tab);
            left += tab.getWidth() + 1;
        }
    }

    private void show(Instrument next) {
        commitFields();
        listening.stop(); // son bouton d'arrêt disparaît avec l'oscilloscope
        curvePanel().ifPresentOrElse(CurvePanel::suspend, () -> curvesLarge = scope.large());
        instrument = next;
        rebuildWidgets();
    }

    /** Dessine les onglets des instruments par-dessus la feuille ; celui qu'on voit est souligné. */
    private void drawInstrumentTabs(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (Button tab : instrumentTabs) {
            tab.render(graphics, mouseX, mouseY, partialTick);
        }
        Button active = instrumentTabs.get(instrument.ordinal());
        graphics.fill(active.getX() + 1, canvasBottom() - 1, active.getX() + active.getWidth() - 1, canvasBottom() + 1,
                SELECTION);
    }

    @Override
    protected int footerHeight() {
        return INSTRUMENT_TAB_HEIGHT;
    }

    /** L'éditeur vu par les panneaux de courbes. */
    private final class CurveEditor implements CurvePanel.Editor {

        @Override
        public SchematicDesign design() {
            return analysed == null ? editor.design() : analysed;
        }

        @Override
        public boolean hasErrors() {
            return ElectronicEditorScreen.this.hasErrors();
        }

        @Override
        public boolean isSimulated() {
            return snapshot().isPresent();
        }

        @Override
        public Optional<Part> selection() {
            OptionalInt index = editor.singlePart();
            return index.isPresent() ? Optional.of(editor.design().parts().get(index.getAsInt())) : Optional.empty();
        }

        @Override
        public CurveCalculation calculation(CurveRequest request) {
            return new CurveCalculation(design(), request, circuit -> session.inPresentState(circuit, runRevision));
        }

        @Override
        public CurveSession session() {
            return curves;
        }

        @Override
        public void say(Component text, int color) {
            ElectronicEditorScreen.this.say(text, color);
        }

        @Override
        public boolean large() {
            return curvesLarge;
        }

        @Override
        public void toggleLarge() {
            curvesLarge = !curvesLarge;
            rebuild();
        }
    }

    private void changeTimeBase(TimeBase next) {
        timeBase = next;
        refresh();
    }

    /** Relance la simulation à t = 0. */
    private void restart() {
        analysed = null;
        refresh();
    }

    /** Ajoute « Écouter » à droite des réglages de base de l'oscilloscope. */
    private void addListenButton(int left, int y) {
        int room = canvasRight() - 2 - left;
        int wide = ListenControl.buttonWidth(font, true);
        int wanted = room >= wide ? wide : ListenControl.buttonWidth(font, false);
        listenButton = addRenderableWidget(Button.builder(Component.empty(), pressed -> {
            listen();
            setFocused(null);
        }).bounds(left, y, Math.min(wanted, room), 12).tooltip(Tooltip.create(
                Component.translatable("screen.siliciumcraft.editor.tip.listen"))).build());
        scope.addToBase(listenButton);
    }

    /** Ajoute « Montages d'exemple… » au milieu de la feuille. {@link #render} le dessine, par-dessus la grille. */
    private void addExamplesButton() {
        Component label = Component.translatable("screen.siliciumcraft.editor.examples");
        int buttonWidth = font.width(label) + 16;
        int x = (PALETTE_WIDTH + canvasRight() - buttonWidth) / 2;
        examplesButton = addWidget(Button.builder(label, pressed -> {
            // Au clavier, rien n'a encore validé le nom saisi ni oublié l'avertissement de fermeture.
            commitFields();
            closeConfirmed = false;
            minecraft.setScreen(new ExamplePlansScreen(this, this::drawExample));
        }).bounds(x, (TOP + canvasBottom()) / 2 - 8, buttonWidth, 16)
                .tooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.editor.tip.examples"))).build());
    }

    /** Dessine un montage d'exemple sur la feuille vide. Le plan prend son nom, sauf si le joueur en a donné un. */
    private void drawExample(ModuleExample example) {
        String name = editor.design().name();
        if (name.isBlank()) {
            name = ExamplePlansScreen.nameOf(example).getString();
            name = name.substring(0, Math.min(name.length(), SchematicLimits.MAX_NAME_LENGTH));
        }
        if (editor.replace(example.design().withName(name))) {
            framed = false; // l'éditeur se recadre en se rouvrant
            say(Component.translatable("screen.siliciumcraft.editor.example_drawn"), WIRE);
        }
    }

    @Override
    protected int paletteWidth() {
        return PALETTE_WIDTH;
    }

    @Override
    protected int canvasBottom() {
        return height - STATUS - instrumentHeight();
    }

    @Override
    protected SchematicDesign design() {
        return editor.design();
    }

    @Override
    protected List<BoardPort> ports(SchematicDesign design) {
        return BoardPort.of(design);
    }

    @Override
    protected List<WireSegment> wires() {
        return editor.design().wires();
    }

    private void frameDesign() {
        frame(SchematicEditor.boxes(editor.design()));
    }

    // ---- État dérivé ------------------------------------------------------------------

    /** Relance l'analyse et la simulation si le schéma a changé. */
    @Override
    protected void refresh() {
        SchematicDesign design = editor.design();
        boolean electrical = analysed == null || !timeBase.equals(analysedTimeBase)
                || !design.parts().equals(analysed.parts())
                || !design.wires().equals(analysed.wires())
                || !design.probes().equals(analysed.probes())
                || !design.family().equals(analysed.family());
        if (electrical) {
            if (analysed != null) {
                serverIssues = List.of();
                closeConfirmed = false;
            }
            SchematicDesign previous = analysed;
            analysed = design;
            analysedTimeBase = timeBase;
            revision++;
            simulate(previous, design);
        }
        familyButton.setMessage(technologyName(technology()));
        examplesButton.visible = technology() == Technology.AUDIO && tool == Tool.SELECT
                && design.parts().isEmpty() && design.wires().isEmpty();
        if (getFocused() != nameBox && !nameBox.getValue().equals(design.name())) {
            showName(design.name());
        }
        updateHistoryButtons();
        rebuildProperties();
    }

    /**
     * Si seuls des réglages ont changé, la simulation en cours les prend au vol ; sinon elle repart de t = 0.
     *
     * @param previous schéma simulé jusqu'ici ; {@code null} pour relancer
     */
    private void simulate(SchematicDesign previous, SchematicDesign design) {
        nets = CircuitExtractor.netsOf(design);
        branches = SchematicEditor.branches(design);
        List<ErcIssue> invalid = DesignValidator.validate(design);
        issues = invalid.isEmpty() ? ErcChecker.check(design) : invalid;
        if (session == null) {
            return;
        }
        if (hasErrors()) {
            session.stop();
            runRevision = revision;
            return;
        }
        ExtractedCircuit circuit = CircuitExtractor.forPreview(design);
        session.setTrigger(scope.trigger());
        if (previous == null || !SchematicEditor.sameLayout(previous, design)
                || !session.adjust(revision, circuit, design.probes(), timeBase)) {
            session.start(revision, circuit, design.probes(), timeBase);
            runRevision = revision;
        }
    }

    /** @return vrai si le dessin a un défaut qui empêche de le simuler */
    private boolean hasErrors() {
        return issues.stream().anyMatch(i -> i.code().severity() == ErcIssue.Severity.ERROR);
    }

    /** Écoute le circuit, ou arrête l'écoute en cours. */
    private void listen() {
        if (listening.isBusy()) {
            listening.stop();
            return;
        }
        if (hasErrors()) {
            say(Component.translatable("screen.siliciumcraft.editor.listen.errors"), ERROR);
            return;
        }
        SchematicDesign design = editor.design();
        listening.start(design, design.probes().stream().skip(scope.selected()).findFirst());
    }

    /**
     * Un claquage est immédiat : sans ce répit, le composant remis par Ctrl+Z disparaîtrait avant
     * qu'on puisse annuler aussi sa cause.
     */
    @Override
    protected void historyMoved() {
        burnsFromMs = Util.getMillis() + UNDO_GRACE_MS;
    }

    /** Vingt fois par seconde : suit l'écoute, et retire le composant que l'aperçu vient de voir griller. */
    @Override
    public void tick() {
        listening.tick();
        curvePanel().ifPresent(CurvePanel::tick);
        burning.removeIf(BurnEffect::isOver);
        if (Util.getMillis() < burnsFromMs) {
            return;
        }
        if (drag != Drag.NONE) {
            return; // on ne change pas le schéma sous un glissé : ce sera au relâchement
        }
        snapshot().flatMap(PreviewSnapshot::burn).filter(burn -> editor.burn(burn.part()))
                .ifPresent(burn -> {
                    burning.add(new BurnEffect(burn.part(), burn.excess().quantity().isBreakdown()));
                    burning.getLast().playSound();
                    say(burnText(burn), ERROR);
                    refresh();
                });
    }

    /** « R1 a grillé : 2,5 W pour 250 mW au plus. » */
    private static Component burnText(PreviewSnapshot.Burn burn) {
        var excess = burn.excess();
        String unit = excess.quantity().unit();
        // Une source idéale sur une diode donne des puissances absurdes : on borne ce qu'on écrit.
        boolean absurd = excess.value() > ABSURD_RATIO * excess.limit();
        String value = (absurd ? "> " : "") + EngineeringFormat.format(
                absurd ? ABSURD_RATIO * excess.limit() : excess.value(), unit, InventionReportScreen.locale());
        return Component.translatable(excess.quantity().isBreakdown()
                        ? "screen.siliciumcraft.editor.broke_down" : "screen.siliciumcraft.editor.burnt",
                burn.part().ref(), value,
                EngineeringFormat.format(excess.limit(), unit, InventionReportScreen.locale()));
    }

    private Optional<PreviewSnapshot> snapshot() {
        return Optional.ofNullable(session).map(PreviewSession::latest)
                // Une photo d'avant le dernier réglage reste bonne le temps que le calcul le prenne.
                .filter(photo -> photo.revision() >= runRevision && photo.revision() <= revision);
    }

    /** Défauts à montrer : dessin, serveur, puis simulation. */
    private List<ErcIssue> shownIssues() {
        Set<ErcIssue> all = new LinkedHashSet<>(issues);
        all.addAll(serverIssues);
        snapshot().flatMap(PreviewSnapshot::issue).ifPresent(all::add);
        return all.stream()
                .sorted(java.util.Comparator.comparing((ErcIssue i) -> i.code().severity()).reversed())
                .toList();
    }

    // ---- Actions ----------------------------------------------------------------------

    private void nextFamily() {
        Technology[] all = Technology.values();
        editor.setFamily(all[(technology().ordinal() + 1) % all.length].name());
        shownPart = null; // l'infobulle du convertisseur dit la référence de la technologie
    }

    private Technology technology() {
        return Technology.of(editor.design());
    }

    /** @return la référence du convertisseur : la tension d'un « 1 » sur une carte de cette technologie */
    private static Component referenceName(Technology technology) {
        BoardSupply supply = technology.supply();
        return supply == BoardSupply.RELAY_12V
                ? Component.translatable("screen.siliciumcraft.editor.vref_grid")
                : Component.literal(EngineeringFormat.format(supply.signalV(supply.nominalV()), "V",
                        InventionReportScreen.locale()));
    }

    /** « CMOS », « TTL » et « RTL » ne se traduisent pas. */
    private static Component technologyName(Technology technology) {
        return switch (technology) {
            case CMOS, TTL, RTL -> Component.literal(technology.name());
            case RELAY -> Component.translatable("screen.siliciumcraft.editor.technology.relay");
            case TUBE -> Component.translatable("screen.siliciumcraft.editor.technology.tube");
            case AUDIO -> Component.translatable("screen.siliciumcraft.editor.technology.audio");
        };
    }

    /**
     * La tension d'alimentation de la carte, en haut à gauche de la feuille ; les deux rails d'une carte audio.
     *
     * @param right abscisse à ne pas dépasser : au-delà, le texte passe sous l'échelle des couleurs
     */
    private void drawSupply(GuiGraphics graphics, int right) {
        Component supply = supplyText();
        int x = PALETTE_WIDTH + 6;
        int y = TOP + 4 + (supplyBelow(supply, right) ? LEGEND_LINE : 0);
        graphics.fill(x - 3, y - 2, x + font.width(supply) + 3, y + 10, 0xC0101418);
        graphics.drawString(font, supply, x, y, TEXT, false);
    }

    private Component supplyText() {
        String volts = EngineeringFormat.format(technology().supply().nominalV(), "V", InventionReportScreen.locale());
        return technology().supply().hasNegativeRail()
                ? Component.translatable("screen.siliciumcraft.editor.supply_dual", volts, volts)
                : Component.translatable("screen.siliciumcraft.editor.supply", volts);
    }

    /** @return vrai si la feuille est trop étroite pour la tension et l'échelle des couleurs sur la même ligne */
    private boolean supplyBelow(Component supply, int right) {
        return PALETTE_WIDTH + 6 + font.width(supply) + 6 > right;
    }

    @Override
    protected int legendHeight() {
        return LEGEND_LINE * (supplyBelow(supplyText(), voltageKeyLeft(technology().supply().nominalV())) ? 2 : 1);
    }

    /** Applique le nom et les valeurs saisis ; une valeur illisible ou hors bornes est signalée. */
    @Override
    protected void commitFields() {
        curvePanel().ifPresent(CurvePanel::commit);
        if (!nameBox.getValue().equals(editor.design().name())) {
            editor.setName(nameBox.getValue());
        }
        OptionalInt index = editor.singlePart();
        if (index.isEmpty()) {
            return;
        }
        for (ValueField field : fields) {
            String typed = field.box().getValue();
            if (typed.equals(field.initial())) {
                continue;
            }
            ParamSpec param = field.param();
            OptionalDouble value = SiValue.parse(typed, param.unit());
            if (value.isEmpty() || !editor.setValue(index.getAsInt(), param, value.getAsDouble())) {
                say(Component.translatable("screen.siliciumcraft.editor.bad_value",
                        InventionReportScreen.quantity(param.min(), param.unit()),
                        InventionReportScreen.quantity(param.editorMax(), param.unit())), ERROR);
                field.box().setValue(field.initial());
            }
        }
    }

    /** Reconstruit le panneau de droite quand le composant affiché change. */
    private void rebuildProperties() {
        OptionalInt index = editor.singlePart();
        Part part = index.isPresent() ? editor.design().parts().get(index.getAsInt()) : null;
        if (part == shownPart) {
            return;
        }
        shownPart = part;
        if (propertyWidgets.contains(getFocused())) {
            setFocused(null);
        }
        propertyWidgets.forEach(this::removeWidget);
        propertyWidgets.clear();
        fields.clear();
        ComponentKind kind = part == null ? null
                : ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null) {
            return;
        }
        int x = canvasRight() + 4;
        int y = FIELDS_TOP;
        for (ParamSpec param : kind.params()) {
            if (ComponentCatalog.positionsOf(param) > 0) {
                Button state = addRenderableWidget(Button.builder(
                        Component.translatable("screen.siliciumcraft.editor." + stateName(param, part)), b -> {
                            // Relu au clic : un composant grillé entre-temps a décalé les rangs.
                            editor.singlePart().ifPresent(selected -> editor.cycle(selected, param));
                            setFocused(null);
                            refresh();
                            if (param == ComponentCatalog.ADC) {
                                warnMovedPins();
                            }
                        }).bounds(x, y + 10, PROPERTIES_WIDTH - 8, 14).build());
                if (param == ComponentCatalog.ADC) {
                    state.setTooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.editor.tip.adc",
                            referenceName(technology()))));
                }
                propertyWidgets.add(state);
            } else {
                EditBox box = new EditBox(font, x, y + 10, PROPERTIES_WIDTH - 8, 12,
                        Component.translatable("param.siliciumcraft." + param.key()));
                String initial = InventionReportScreen.quantity(part.value(param), "").strip();
                // Une proportion s'écrit « 0.5 », pas « 500m » ; une température ne prend pas non plus de préfixe.
                if (param.unit().isEmpty() || param == SensorParts.CELSIUS) {
                    initial = BigDecimal.valueOf(part.value(param)).stripTrailingZeros().toPlainString();
                }
                box.setValue(initial);
                box.moveCursorToStart(false);
                if (param == ComponentCatalog.POSITION) {
                    box.setTooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.editor.tip.wiper")));
                }
                if (param == SensorParts.LUX || param == SensorParts.CELSIUS) {
                    box.setTooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.editor.tip.ambient")));
                }
                fields.add(new ValueField(param, box, initial));
                propertyWidgets.add(addRenderableWidget(box));
            }
            // 7 paramètres (générateur d'impulsions) doivent tenir sur un petit écran.
            y += Math.min(27, (height - STATUS - FIELDS_TOP) / kind.params().size());
        }
    }

    /** @return la fin de la clé de traduction de l'état d'un réglage à positions */
    private static String stateName(ParamSpec param, Part part) {
        boolean on = part.value(param) >= 0.5;
        if (param == ComponentCatalog.ADC) {
            return on ? "bits_eight" : "bits_one";
        }
        if (param == ComponentCatalog.LEVEL) {
            return on ? "high" : "low";
        }
        if (param == AudioParts.JACK_INPUT) {
            return on ? "jack_in" : "jack_out";
        }
        if (param == AudioParts.JACK_SIGNAL) {
            return "jack_" + AudioParts.signalOf(part).name().toLowerCase(Locale.ROOT);
        }
        return on ? "closed" : "open";
    }

    @Override
    protected void revertFields() {
        shownPart = null;
        nameBox.setValue(editor.design().name());
        curvePanel().ifPresent(CurvePanel::revert);
    }

    // ---- Souris -----------------------------------------------------------------------

    @Override
    protected boolean isPin(GridPoint point) {
        return SchematicEditor.pinPositions(editor.design()).contains(point);
    }

    @Override
    protected boolean placeAt(GridPoint point) {
        return editor.place(placeKind, point, placeOrientation);
    }

    @Override
    protected boolean doubleClickPart(int index) {
        return editor.toggle(index);
    }

    @Override
    protected void clickProbe(GridPoint point) {
        if (!editor.toggleProbe(point)) {
            refused("probe_refused");
        }
    }

    @Override
    protected void clickPanel(double mouseX, double mouseY) {
        if (!clickPalette(mouseX, mouseY)) {
            curvePanel().ifPresentOrElse(panel -> panel.click(mouseX, mouseY), () -> scope.click(mouseX, mouseY));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        curvePanel().ifPresent(panel -> panel.pressed(mouseX, mouseY));
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        curvePanel().ifPresent(panel -> panel.pressed(Double.NaN, Double.NaN));
        return handled;
    }

    private boolean clickPalette(double mouseX, double mouseY) {
        int index = paletteIndex(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        setTool(Tool.PLACE);
        placeKind = ComponentCatalog.all().get(index).id();
        placeOrientation = Orientation.R0;
        return true;
    }

    private static int paletteRows() {
        return (ComponentCatalog.all().size() + 1) / 2;
    }

    private int cellHeight() {
        return Math.clamp((height - TOP - STATUS) / paletteRows(), MIN_CELL_HEIGHT, CELL_WIDTH);
    }

    private int visibleRows() {
        return Math.min(paletteRows(), (height - TOP - STATUS) / cellHeight());
    }

    /** @return la première rangée affichée, ramenée dans les bornes après un redimensionnement */
    private int firstRow() {
        return Math.clamp(paletteScroll, 0, paletteRows() - visibleRows());
    }

    private int paletteIndex(double mouseX, double mouseY) {
        if (mouseX < 1 || mouseX >= 1 + 2 * CELL_WIDTH || mouseY < TOP
                || mouseY >= TOP + visibleRows() * cellHeight()) {
            return -1;
        }
        int row = firstRow() + (int) ((mouseY - TOP) / cellHeight());
        int index = row * 2 + (int) ((mouseX - 1) / CELL_WIDTH);
        return index < ComponentCatalog.all().size() ? index : -1;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return curvePanel().map(panel -> panel.drag(mouseX, mouseY)).orElseGet(() -> scope.drag(mouseX))
                || super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scope.release();
        curvePanel().ifPresent(CurvePanel::release);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Maj + molette sur un potentiomètre le tourne, pendant que la simulation continue. */
    private boolean turnPotentiometer(double mouseX, double mouseY, double notches) {
        if (!hasShiftDown() || !inCanvas(mouseX, mouseY) || notches == 0) {
            return false;
        }
        OptionalInt index = editor.partAt(gridX(mouseX), gridY(mouseY));
        if (index.isEmpty()) {
            return false;
        }
        Part part = editor.design().parts().get(index.getAsInt());
        if (!part.kind().equals("potentiometer")) {
            return false;
        }
        commitFields();
        double turned = part.value(ComponentCatalog.POSITION) + Math.signum(notches) * WIPER_NOTCH;
        // Arrondi au cran : on retombe ainsi exactement sur 0, 0,5 et 1.
        double position = Math.clamp(Math.round(turned / WIPER_NOTCH) * WIPER_NOTCH, 0.0, 1.0);
        editor.setValue(index.getAsInt(), ComponentCatalog.POSITION, position);
        refresh();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Avec Maj, certains systèmes rendent la molette sur l'axe horizontal.
        if (turnPotentiometer(mouseX, mouseY, scrollY != 0 ? scrollY : scrollX)) {
            return true;
        }
        if (mouseX < PALETTE_WIDTH && mouseY >= TOP && mouseY < height - STATUS) {
            paletteScroll = Math.clamp(firstRow() - (int) Math.signum(scrollY), 0,
                    paletteRows() - visibleRows());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean typed(char letter) {
        if (letter == 'p') {
            setTool(Tool.PROBE);
            return true;
        }
        return super.typed(letter);
    }

    @Override
    protected Button activeToolButton() {
        return tool == Tool.PROBE ? probeButton : super.activeToolButton();
    }

    // ---- Dessin ---------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (listenButton != null) {
            listenButton.setMessage(listening.label(font, listenButton.getWidth()));
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        CanvasPainter painter = new CanvasPainter(graphics, font, guiScale());
        if (session != null) {
            session.setTrigger(scope.trigger());
        }
        Optional<PreviewSnapshot> photo = snapshot();
        List<ErcIssue> found = shownIssues();
        double volts = fullScale(photo);

        graphics.enableScissor(PALETTE_WIDTH, TOP, canvasRight(), canvasBottom());
        List<Component> hover = drawSheet(painter, mouseX, mouseY, photo, found, volts);
        drawSupply(graphics, drawVoltageKey(graphics, photo, volts));
        examplesButton.render(graphics, mouseX, mouseY, partialTick);
        graphics.disableScissor();
        drawInstrumentTabs(graphics, mouseX, mouseY, partialTick);

        drawPalette(graphics, painter);
        drawProperties(graphics);
        Locale locale = InventionReportScreen.locale();
        curvePanel().ifPresentOrElse(panel -> panel.render(graphics, font, painter, guiScale(), locale), () -> {
            scope.render(graphics, font, painter, guiScale(), editor.design().probes().size(),
                    photo.map(PreviewSnapshot::scope), timeBase, locale);
            drawScopeHeader(graphics, photo);
        });
        drawStatus(graphics, found);
        drawToolMarker(graphics);

        int cell = paletteIndex(mouseX, mouseY);
        if (cell >= 0) {
            graphics.renderTooltip(font, Component.translatable(
                    "part.siliciumcraft." + ComponentCatalog.all().get(cell).id()), mouseX, mouseY);
        } else if (!hover.isEmpty() && drag == Drag.NONE
                && instrumentTabs.stream().noneMatch(tab -> tab.isMouseOver(mouseX, mouseY))) {
            graphics.renderComponentTooltip(font, hover, mouseX, mouseY);
        } else {
            List<Component> reading = curvePanel().map(panel -> panel.tooltip(mouseX, mouseY, locale))
                    .orElse(List.of());
            if (!reading.isEmpty()) {
                graphics.renderTooltip(font, reading.stream()
                        .flatMap(line -> font.split(line, TOOLTIP_WIDTH).stream()).toList(), mouseX, mouseY);
            }
        }
    }

    /** @return la tension qui correspond à la couleur la plus chaude, en volts */
    private double fullScale(Optional<PreviewSnapshot> photo) {
        double volts = technology().supply().nominalV();
        if (photo.isPresent()) {
            for (double v : photo.get().netVolts()) {
                if (!Double.isNaN(v)) {
                    volts = Math.max(volts, Math.abs(v));
                }
            }
        }
        return volts;
    }

    private static int voltageColor(double volts, double fullScale) {
        double ratio = Math.clamp(volts / fullScale, -1, 1);
        if (ratio < 0) {
            return 0xFF000000 | blend(LOW_VOLTS, NEGATIVE_VOLTS, -ratio);
        }
        return 0xFF000000 | (ratio < 0.5 ? blend(LOW_VOLTS, MIDDLE_VOLTS, ratio * 2)
                : blend(MIDDLE_VOLTS, HIGH_VOLTS, ratio * 2 - 1));
    }

    private static int heatColor(double heat) {
        return 0xFF000000 | (heat < 1 ? blend(SYMBOL & 0xFFFFFF, WARM, heat)
                : blend(WARM, RED_HOT, Math.min(1, heat - 1)));
    }

    private static int blend(int from, int to, double t) {
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            color |= (int) Math.round(a + (b - a) * t) << shift;
        }
        return color;
    }

    private static double netVolts(Optional<PreviewSnapshot> photo, int net) {
        return photo.map(p -> net < p.netVolts().length ? p.netVolts()[net] : Double.NaN)
                .orElse(Double.NaN);
    }

    /** Dessine la feuille. @return le texte de l'infobulle sous la souris */
    private List<Component> drawSheet(CanvasPainter painter, int mouseX, int mouseY,
                                      Optional<PreviewSnapshot> photo, List<ErcIssue> found,
                                      double volts) {
        double step = view.step();
        int thick = CanvasPainter.stroke(step);
        boolean over = inCanvas(mouseX, mouseY);
        double mx = gridX(mouseX);
        double my = gridY(mouseY);
        GridPoint cursor = snap(mx, my);

        // Pendant un glissé, on dessine le résultat prévu sans l'enregistrer.
        SchematicDesign design = editor.design();
        NetMap drawnNets = nets;
        Map<GridPoint, Integer> drawnBranches = branches;
        boolean moving = drag == Drag.MOVE && dragged;
        if (moving) {
            GridPoint delta = moveDelta(mouseX, mouseY);
            design = editor.moved(delta.x(), delta.y());
            drawnNets = CircuitExtractor.netsOf(design);
            drawnBranches = SchematicEditor.branches(design);
            photo = Optional.empty();
        }

        // Équipotentielle sous la souris.
        OptionalInt hovered = OptionalInt.empty();
        if (over && tool != Tool.PLACE && !moving && drag != Drag.PAN) {
            OptionalInt wire = editor.wireAt(mx, my);
            if (Math.hypot(mx - cursor.x(), my - cursor.y()) <= PIN_REACH && isPin(cursor)) {
                hovered = drawnNets.netAt(cursor);
            } else if (wire.isPresent()) {
                hovered = OptionalInt.of(drawnNets.netOfWire(wire.getAsInt()));
            }
        }

        SchematicDesign sheet = design;
        NetMap map = drawnNets;
        Map<GridPoint, Integer> ends = drawnBranches;
        OptionalInt lit = hovered;
        Optional<PreviewSnapshot> values = photo;
        Set<Integer> chosenParts = editor.selectedParts();
        Set<Integer> chosenWires = editor.selectedWires();
        painter.draw(() -> {
            drawGrid(painter);
            List<WireSegment> wires = sheet.wires();
            if (lit.isPresent()) {
                for (int i = 0; i < wires.size(); i++) {
                    if (map.netOfWire(i) == lit.getAsInt()) {
                        wire(painter, wires.get(i), thick * 4, HOVER);
                    }
                }
                for (GridPoint pin : SchematicEditor.pinPositions(sheet)) {
                    if (map.netAt(pin).equals(lit)) {
                        painter.disc(view.screenX(pin.x()), view.screenY(pin.y()), thick * 3, HOVER);
                    }
                }
            }
            for (int i = 0; i < wires.size(); i++) {
                double v = netVolts(values, map.netOfWire(i));
                wire(painter, wires.get(i), thick, chosenWires.contains(i) ? SELECTION
                        : Double.isNaN(v) ? WIRE : voltageColor(v, volts));
            }
            for (int i = 0; i < sheet.parts().size(); i++) {
                Part part = sheet.parts().get(i);
                boolean chosen = chosenParts.contains(i);
                double heat = values.map(p -> p.heat().getOrDefault(part, 0.0)).orElse(0.0);
                int tint = heat > 0 ? heatColor(heat) : chosen ? SELECTION : SYMBOL;
                Double motion = values.map(p -> p.motion().get(part)).orElse(null);
                // La lame d'un relais suit la simulation, sur une copie du composant jamais enregistrée.
                Part drawn = motion != null && part.kind().equals("relay")
                        ? part.withValue(ComponentCatalog.ARMATURE, motion) : part;
                painter.symbol(drawn, view.screenX(part.x()), view.screenY(part.y()), step, tint);
                if (motion != null && ComponentCatalog.isTube(part.kind())) {
                    painter.strokes(ComponentCatalog.cathodeStrokes(part.kind()), part.orientation(),
                            view.screenX(part.x()), view.screenY(part.y()), step, thick,
                            0xFF000000 | blend(COLD_CATHODE, HOT_CATHODE, motion));
                }
                if (heat > 1) { // au-delà de sa limite permanente
                    BurnEffect.drawSmoke(painter, view.screenX(part.x()), view.screenY(part.y()), step);
                }
                label(painter, part, chosen ? SELECTION : LABEL);
            }
            ends.forEach((point, count) -> {
                double v = map.netAt(point).isPresent()
                        ? netVolts(values, map.netAt(point).getAsInt()) : Double.NaN;
                drawEnd(painter, point, count, Double.isNaN(v) ? WIRE : voltageColor(v, volts));
            });
            burning.forEach(effect -> effect.draw(painter, view));
            drawProbes(painter, sheet);
            drawPreview(painter, mouseX, mouseY, cursor, over);
            for (ErcIssue issue : found) {
                if (issue.code().severity() == ErcIssue.Severity.ERROR) {
                    drawErrorMarker(painter, issue.at());
                }
            }
        });

        List<Component> tip = new ArrayList<>();
        if (!over) {
            return tip;
        }
        for (ErcIssue issue : found) {
            if (Math.hypot(mx - issue.at().x(), my - issue.at().y()) <= 1.0) {
                tip.add(InventionReportScreen.issueText(issue));
            }
        }
        if (hovered.isPresent()) {
            double v = netVolts(photo, hovered.getAsInt());
            tip.add(Double.isNaN(v) ? Component.translatable("screen.siliciumcraft.editor.net")
                    : Component.translatable("screen.siliciumcraft.editor.net_volts",
                            EngineeringFormat.format(v, "V", InventionReportScreen.locale())));
        }
        return tip;
    }

    /** Repère et valeur principale d'un composant. */
    private void label(CanvasPainter painter, Part part, int color) {
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null || view.step() < 8 || kind.role().isLabel()) {
            return; // les broches portent déjà leur nom dans leur symbole
        }
        String value = "";
        // Un interrupteur n'a pas de valeur, un jack de sortie non plus : seule une entrée a un signal d'essai.
        boolean silent = kind.params().isEmpty() || kind.params().getFirst() == ComponentCatalog.CLOSED
                || kind.params().getFirst() == AudioParts.JACK_INPUT && !AudioParts.isInput(part);
        if (!silent) {
            // Sans amplitude, un jack ou une source sinusoïdale donne une tension continue : on montre celle-ci.
            boolean constant = kind.params().stream()
                    .anyMatch(p -> p.key().equals("amplitude") && part.value(p) == 0.0);
            ParamSpec main = kind.params().stream()
                    .filter(p -> p.key().equals(constant ? "offset" : "frequency") || p.key().equals("period")
                            || p.key().equals("secondary_volts"))
                    .findFirst().orElse(kind.params().getFirst());
            value = InventionReportScreen.quantity(part.value(main), main.unit()).replace(" ", "");
        }
        label(painter, SchematicEditor.bounds(part), part.ref(), value, color);
    }

    private void drawProbes(CanvasPainter painter, SchematicDesign sheet) {
        double step = view.step();
        int s = (int) guiScale();
        for (int i = 0; i < sheet.probes().size(); i++) {
            GridPoint probe = sheet.probes().get(i);
            double px = view.screenX(probe.x());
            double py = view.screenY(probe.y());
            double r = Math.max(4.5 * s, step * 0.38);
            double cx = px + r * 1.3; // en haut à droite : laisse voir le symbole
            double cy = py - r * 1.3;
            int color = ScopePanel.CHANNEL_COLORS[i];
            painter.line(px, py, cx, cy, CanvasPainter.stroke(step), color);
            painter.disc(cx, cy, r, color);
            painter.text(Integer.toString(i + 1), cx + s / 2.0, cy, s, 0xFF101418);
        }
    }

    /** Ce qui n'est pas encore posé : composant fantôme, puis les gestes en cours. */
    private void drawPreview(CanvasPainter painter, int mouseX, int mouseY, GridPoint cursor,
                             boolean over) {
        if (tool == Tool.PLACE && over) {
            String ref = placeKind.equals("input") ? "A" : placeKind.equals("output") ? "Y" : "";
            Part ghost = new Part(placeKind, cursor.x(), cursor.y(), placeOrientation, ref, Map.of());
            painter.symbol(ghost, view.screenX(cursor.x()), view.screenY(cursor.y()), view.step(),
                    GHOST);
        }
        drawGesture(painter, mouseX, mouseY, cursor, over);
    }

    /**
     * Échelle des couleurs de fil, dans un coin de la feuille. Sur une carte audio, elle va d'un rail à l'autre, avec
     * un trait à 0 V.
     *
     * @return son bord gauche, même tant qu'elle n'est pas dessinée : rien ne bouge autour quand elle apparaît
     */
    private int drawVoltageKey(GuiGraphics graphics, Optional<PreviewSnapshot> photo, double volts) {
        int edge = voltageKeyLeft(volts);
        if (photo.isEmpty() || photo.get().netVolts().length == 0) {
            return edge;
        }
        boolean dual = technology().supply().hasNegativeRail();
        double lowVolts = lowVolts(volts);
        String low = EngineeringFormat.format(lowVolts, "V", InventionReportScreen.locale());
        String high = EngineeringFormat.format(volts, "V", InventionReportScreen.locale());
        int barWidth = VOLTAGE_BAR_WIDTH;
        int right = canvasRight() - 4;
        int left = edge + 3;
        int y = TOP + 4;
        graphics.fill(left - 3, y - 2, right + 2, y + 10, 0xC0101418);
        graphics.drawString(font, low, left, y, TEXT, false);
        int barLeft = left + font.width(low) + 4;
        for (int i = 0; i < barWidth; i++) {
            graphics.fill(barLeft + i, y + 2, barLeft + i + 1, y + 6,
                    voltageColor(lowVolts + (volts - lowVolts) * i / (barWidth - 1), volts));
        }
        if (dual) {
            graphics.fill(barLeft + barWidth / 2, y, barLeft + barWidth / 2 + 1, y + 8, TEXT);
        }
        graphics.drawString(font, high, barLeft + barWidth + 4, y, TEXT, false);
        return edge;
    }

    /** @return bord gauche de l'échelle des couleurs, qui va jusqu'à {@code volts} */
    private int voltageKeyLeft(double volts) {
        String low = EngineeringFormat.format(lowVolts(volts), "V", InventionReportScreen.locale());
        String high = EngineeringFormat.format(volts, "V", InventionReportScreen.locale());
        return canvasRight() - 4 - font.width(high) - 4 - VOLTAGE_BAR_WIDTH - 4 - font.width(low) - 3;
    }

    /** @return bas de l'échelle des couleurs : l'autre rail sur une carte audio, sinon la masse */
    private double lowVolts(double volts) {
        return technology().supply().hasNegativeRail() ? -volts : 0.0;
    }

    private void drawPalette(GuiGraphics graphics, CanvasPainter painter) {
        List<ComponentKind> kinds = ComponentCatalog.all();
        int cell = cellHeight();
        double s = guiScale();
        int first = firstRow() * 2;
        int end = Math.min(kinds.size(), first + visibleRows() * 2);
        for (int i = first; i < end; i++) {
            int x = 1 + i % 2 * CELL_WIDTH;
            int y = TOP + (i - first) / 2 * cell;
            boolean active = tool == Tool.PLACE && kinds.get(i).id().equals(placeKind);
            graphics.fill(x, y + 1, x + CELL_WIDTH - 1, y + cell, active ? 0xFF5A5130 : SHEET);
            if (active) {
                graphics.renderOutline(x, y + 1, CELL_WIDTH - 1, cell - 1, SELECTION);
            }
        }
        painter.draw(() -> {
            for (int i = first; i < end; i++) {
                String id = kinds.get(i).id();
                Part icon = kinds.get(i).create(
                        id.equals("input") ? "A" : id.equals("output") ? "Y" : "");
                SheetGeometry.Box box = SchematicEditor.bounds(icon);
                double step = Math.min((CELL_WIDTH - 3) * s / (box.maxX() - box.minX()),
                        (cell - 3) * s / (box.maxY() - box.minY()));
                step = Math.min(step, 6 * s);
                double centerX = (1 + i % 2 * CELL_WIDTH + (CELL_WIDTH - 1) / 2.0) * s;
                double centerY = (TOP + (i - first) / 2 * cell + (cell + 1) / 2.0) * s;
                painter.symbol(icon, centerX - (box.minX() + box.maxX()) / 2 * step,
                        centerY - (box.minY() + box.maxY()) / 2 * step, step, SYMBOL);
            }
        });
        // Barre de défilement, entre la palette et la feuille.
        if (visibleRows() < paletteRows()) {
            int track = visibleRows() * cell;
            int top = TOP + track * firstRow() / paletteRows();
            graphics.fill(PALETTE_WIDTH - 1, top, PALETTE_WIDTH, top + track * visibleRows() / paletteRows(),
                    SELECTION);
        }
    }

    private void drawProperties(GuiGraphics graphics) {
        int x = canvasRight() + 4;
        int y = TOP + 4;
        int wrap = PROPERTIES_WIDTH - 8;
        if (shownPart != null) {
            ComponentKind kind = ComponentCatalog.find(shownPart.kind()).orElse(null);
            Component title = Component.translatable("part.siliciumcraft." + shownPart.kind());
            List<FormattedCharSequence> titleLines = font.split(title, wrap);
            for (int i = 0; i < Math.min(2, titleLines.size()); i++) {
                graphics.drawString(font, titleLines.get(i), x, y + i * 9, SELECTION, false);
            }
            graphics.drawString(font, Component.translatable("screen.siliciumcraft.editor.ref",
                    shownPart.ref()), x, y + Math.min(2, titleLines.size()) * 9 + 2, DIM_TEXT, false);
            if (kind == null) {
                return;
            }
            for (int i = 0; i < propertyWidgets.size(); i++) {
                ParamSpec param = kind.params().get(i);
                Component name = Component.translatable("param.siliciumcraft." + param.key());
                String unit = param.unit().isEmpty() ? "" : " (" + param.unit() + ")";
                String text = name.getString() + unit;
                if (font.width(text) > wrap) { // trop long : on sacrifie l'unité avant le nom
                    text = font.plainSubstrByWidth(name.getString(), wrap);
                }
                graphics.drawString(font, text, x, propertyWidgets.get(i).getY() - 9, TEXT, false);
            }
            // Demandées pour cette pièce : la tension d'un condensateur polarisé se règle.
            drawRatings(graphics, kind.model().limitsOf(0, shownPart, kind.ratings()), x);
            return;
        }
        drawHelp(graphics, y, "screen.siliciumcraft.editor.help_text");
    }

    /** Limites du composant, en bas du panneau : au-delà, il grille. */
    private void drawRatings(GuiGraphics graphics, Ratings ratings, int x) {
        List<String> lines = new ArrayList<>();
        addRating(lines, "P", ratings.powerW(), "W");
        addRating(lines, "I", ratings.currentA(), "A");
        addRating(lines, "U", ratings.voltageV(), "V");
        String control = shownPart.kind().endsWith("mos") ? "|V_GS|"
                : shownPart.kind().equals("triode") ? "−V_GK" : "V_EB";
        addRating(lines, control, ratings.controlV(), "V");
        if (lines.isEmpty()) {
            return;
        }
        int y = height - STATUS - 4 - 9 * lines.size();
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.editor.ratings"), x, y - 10,
                SELECTION, false);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), x, y + 9 * i, DIM_TEXT, false);
        }
    }

    private static void addRating(List<String> lines, String symbol, double limit, String unit) {
        if (Double.isFinite(limit)) {
            lines.add(symbol + " ≤ " + EngineeringFormat.format(limit, unit, InventionReportScreen.locale()));
        }
    }

    /** La base de temps, et la vitesse de la simulation sur la ligne des onglets. */
    private void drawScopeHeader(GuiGraphics graphics, Optional<PreviewSnapshot> photo) {
        int y = canvasBottom() + 4;
        if (listenButton.visible) { // l'onglet de base est affiché
            graphics.drawCenteredString(font, ScopePanel.timeLabel(timeBase), PALETTE_WIDTH + 39, y + 14, TEXT);
        }
        double speed = photo.map(PreviewSnapshot::speed).orElse(0.0);
        if (speed > 0) {
            String factor = speed >= 0.95 ? "1" : "1/" + Math.round(1 / speed);
            int left = PALETTE_WIDTH + 2 + 3 * 35;
            int right = canvasRight() - 2 - 40;
            Component text = Component.translatable("screen.siliciumcraft.scope.speed", factor);
            if (font.width(text) > right - left) {
                text = Component.literal("×" + factor);
            }
            if (font.width(text) <= right - left) {
                graphics.drawString(font, text, right - font.width(text), y + 1, DIM_TEXT, false);
            }
        }
    }
}
