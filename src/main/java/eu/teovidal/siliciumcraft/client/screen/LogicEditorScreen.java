package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.item.InventionSheetItem;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.CombinationalLoopException;
import eu.teovidal.siliciumcraft.sim.logic.DesignWarning;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.NetlistChecker;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.TimingAnalyzer;
import eu.teovidal.siliciumcraft.sim.logic.TimingReport;
import eu.teovidal.siliciumcraft.sim.logicsheet.ChipLibrary;
import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicClip;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicEditor;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSession;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicValidator;
import eu.teovidal.siliciumcraft.sim.logicsheet.ParkedSessions;
import eu.teovidal.siliciumcraft.sim.logicsheet.PartPath;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicWiring;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Éditeur logique : palette à gauche, feuille au centre, propriétés à droite, commandes de simulation
 * en bas. Les gestes sont ceux de l'éditeur électronique ({@link SheetEditorScreen}) ; l'édition est
 * dans {@link LogicEditor} et la simulation dans {@link LogicSession}, avancée à chaque image avec un
 * budget.
 */
public class LogicEditorScreen extends SheetEditorScreen<LogicDesign> {

    private static final int PALETTE_WIDTH = 94;
    private static final int ROW = 14;
    private static final int ICON_WIDTH = 20;
    private static final int SIM_BAR = 32;

    private static final int LOW = 0xFF5B8CFF;
    private static final int HIGH = 0xFFFF9D3C;
    private static final int UNKNOWN = 0xFFE05AE0;
    private static final int FLOATING = 0xFF9098A4;
    private static final int CONFLICT = 0xFFFF3030;
    private static final int BUS = 0xFF4FD8B0;
    private static final int CRITICAL = 0xFF00E5FF;
    /** Une couleur de texte s'écrit sans opacité. */
    private static final int RGB = 0xFFFFFF;

    /** Événements traités au plus par image : au-delà, la simulation ralentit, pas le jeu. */
    private static final int EVENTS_PER_FRAME = 20_000;
    private static final double PS_PER_SECOND = 1.0e12;
    /** Vitesses réglables, en picosecondes simulées par seconde réelle : de 1 ns/s à 1 s/s. */
    private static final long[] SPEEDS_PS = {1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L,
            100_000_000L, 1_000_000_000L, 10_000_000_000L, 100_000_000_000L, 1_000_000_000_000L};
    private static final int DEFAULT_SPEED = 3;
    private static final long DEFAULT_HALF_PERIOD_PS = 500_000;
    /** 1 kHz : une carte suit sans peine, à vitesse réelle. */
    private static final long DEFAULT_QUARTZ_HALF_PERIOD_PS = 500_000_000;

    /**
     * Ligne de la palette : un élément à poser, un plan à importer, « nouvelle puce », ou un simple
     * titre si rien d'autre n'est donné.
     */
    private record Entry(Component label, LogicElement element, GateModel model, boolean newChip,
                         Importable source) {
        static Entry title(String key) {
            return new Entry(Component.translatable(key), null, null, false, null);
        }

        static Entry element(Component label, LogicElement element, GateModel model) {
            return new Entry(label, element, model, false, null);
        }
    }

    /**
     * Plan ou puce transporté par le joueur.
     *
     * @param tier gravure si c'est une puce de silicium ; vide pour un plan
     */
    public record Importable(LogicDesign plan, Optional<Lithography> tier) {
    }

    /** Saisie du panneau de droite ; {@code apply} rend {@code false} si la saisie est refusée. */
    private record Field(Component label, EditBox box, String initial, Predicate<String> apply,
                         String refusal) {
    }

    /** Gardé d'un plan à l'autre tant que le jeu tourne. */
    private static LogicClip clipboard;

    private final LogicEditor editor;
    private final List<GateModel> available;
    /** Plans logiques transportés, à importer comme puces. */
    private final List<Importable> importable;
    /** Portes que le serveur accepte : inventées, ou présentes dans un plan transporté. */
    private final List<GateModel> permitted;

    // ---- Palette et propriétés ------------------------------------------------------
    private int scroll;
    private LogicElement placeElement;
    private GateModel placeModel;
    private Entry lastEntry;
    private long lastEntryMs;
    private boolean namingChip;
    private final List<AbstractWidget> propertyWidgets = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();
    private final Map<AbstractWidget, Component> widgetLabels = new HashMap<>();
    private Object shownKey;
    private int infoTop;
    private EditBox testBox;
    private boolean focusTestBox;
    private Component sliceFault;
    /** Ordonnée du titre « Entrées communes », ou 0 ; et page des boutons. */
    private int commonTitle;
    private int commonPage;
    private EditBox labelBox;
    private boolean focusLabelBox;
    /** Dernière étiquette réglée : la suivante posée porte le même nom, donc s'y relie. */
    private LogicElement.Label labelTemplate;

    // ---- État dérivé ------------------------------------------------------------
    private LogicDesign analysed;
    private List<String> analysedPath;
    private List<String> framedPath;
    private NetMap nets;
    private Map<GridPoint, Integer> ends = Map.of();
    /** Largeur de chaque équipotentielle, d'après ses broches : connue même si le circuit est faux. */
    private Map<Integer, Integer> widths = Map.of();
    private CompiledLogic logic;
    private LogicSession session;
    private final ParkedSessions parked = new ParkedSessions();
    private List<ErcIssue> issues = List.of();
    private boolean incomplete;
    private List<LogicPart> lone = List.of();
    private TimingReport timing;
    private boolean loop;
    private final Map<String, List<Component>> partWarnings = new HashMap<>();
    /** Valeurs d'essai des entrées, rangées par « puce/entrée » : elles survivent aux retouches. */
    private final Map<String, Long> inputs = new HashMap<>();

    // ---- Simulation -------------------------------------------------------------
    private boolean running = true;
    private boolean showPath;
    private boolean late;
    private int speed = DEFAULT_SPEED;
    private long lastFrameMs;

    private Button upButton;
    private SimBarLayout simBar;
    private Button playButton;
    private Button pathButton;

    /**
     * @param design     le plan à modifier
     * @param pinout     son brochage, vide s'il n'en a pas
     * @param available  les portes inventées par le joueur
     * @param importable les autres plans logiques et les puces qu'il transporte
     * @param onSave     envoie le plan au serveur, qui répond par {@link #showSaveResult}
     */
    public LogicEditorScreen(LogicDesign design, Pinout pinout, List<GateModel> available,
                             List<Importable> importable, BiConsumer<LogicDesign, Pinout> onSave) {
        this(new LogicEditor(design), design, pinout, available, importable, onSave);
    }

    private LogicEditorScreen(LogicEditor editor, LogicDesign design, Pinout pinout, List<GateModel> available,
                              List<Importable> importable, BiConsumer<LogicDesign, Pinout> onSave) {
        super(Component.translatable("screen.siliciumcraft.logic.title"), editor, design, pinout, onSave);
        this.editor = editor;
        this.available = List.copyOf(available);
        this.importable = List.copyOf(importable);
        this.permitted = Stream.of(available.stream(), design.gateModels().stream(),
                importable.stream().flatMap(item -> item.plan().gateModels().stream()))
                .flatMap(Function.identity()).toList();
    }

    @Override
    protected List<BoardPort> ports(LogicDesign design) {
        return BoardPort.of(design);
    }

    /** Ajoute un plan transporté à la bibliothèque de puces, prêt à poser. Annulable. */
    private void importPlan(Importable item) {
        try {
            ChipLibrary.Import result = item.tier()
                    .map(tier -> ChipLibrary.importSilicon(editor.design(), item.plan(), tier))
                    .orElseGet(() -> ChipLibrary.importChip(editor.design(), item.plan()));
            LogicElement.Chip chip = new LogicElement.Chip(result.chipName());
            editor.replace(result.design());
            startPlacing(chip, null);
            say(Component.translatable("screen.siliciumcraft.logic.imported", result.chipName()), WIRE);
        } catch (ErcException impossible) {
            say(Component.translatable("screen.siliciumcraft.logic.import_failed",
                    issueText(impossible.issue())), ERROR);
        }
    }

    private void startPlacing(LogicElement element, GateModel model) {
        setTool(Tool.PLACE);
        namingChip = false;
        placeElement = element;
        placeModel = model;
        placeOrientation = Orientation.R0;
    }

    /** Le court-circuit entre broches ne se dit pas comme en électronique. */
    @Override
    protected Component issueText(ErcIssue issue) {
        return issue.code() == ErcIssue.Code.SHORTED_PORTS
                ? Component.translatable("screen.siliciumcraft.logic.shorted", issue.detail())
                : super.issueText(issue);
    }

    // ---- Disposition ------------------------------------------------------------------

    @Override
    protected int paletteWidth() {
        return PALETTE_WIDTH;
    }

    @Override
    protected int canvasBottom() {
        return height - STATUS - SIM_BAR;
    }

    @Override
    protected void init() {
        propertyWidgets.clear();
        fields.clear();
        shownKey = null;

        addNameBox(ToolbarLayout.logic(width), LogicLimits.MAX_NAME_LENGTH, editor.sheet().name());
        addToolButtons();
        addHistoryButtons();
        upButton = button(ToolbarLayout.Slot.UP, Component.literal("↑"), "screen.siliciumcraft.logic.up",
                editor::up);
        addPinoutButton();

        int bar = canvasBottom() + 3;
        simBar = SimBarLayout.of(canvasRight() - PALETTE_WIDTH);
        playButton = barButton(simBar.play(), bar, "||", "screen.siliciumcraft.logic.play", this::toggleRunning);
        barButton(simBar.step(), bar, "▶|", "screen.siliciumcraft.logic.step", this::step);
        barButton(simBar.slower(), bar, "−", "screen.siliciumcraft.logic.slower",
                () -> speed = Math.max(0, speed - 1));
        barButton(simBar.faster(), bar, "+", "screen.siliciumcraft.logic.faster",
                () -> speed = Math.min(SPEEDS_PS.length - 1, speed + 1));
        pathButton = addRenderableWidget(Button.builder(
                Component.translatable("screen.siliciumcraft.logic.path"), b -> {
                    showPath = !showPath;
                    setFocused(null);
                }).bounds(PALETTE_WIDTH + simBar.path().left(), bar + 14, simBar.path().width(), 13).tooltip(Tooltip.create(
                        Component.translatable("screen.siliciumcraft.logic.path_tip"))).build());

        analysed = null;
        framedPath = null;
        refresh();
    }

    private Button barButton(ToolbarLayout.Place place, int y, String label, String tooltipKey, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            action.run();
            refresh();
        }).bounds(PALETTE_WIDTH + place.left(), y, place.width(), 13)
                .tooltip(Tooltip.create(Component.translatable(tooltipKey))).build());
    }

    @Override
    protected LogicDesign design() {
        return editor.design();
    }

    @Override
    protected List<WireSegment> wires() {
        return editor.sheet().wires();
    }

    @Override
    protected boolean isPin(GridPoint point) {
        return LogicEditor.pinPositions(editor.sheet(), editor.design()).contains(point);
    }

    // ---- État dérivé ------------------------------------------------------------------

    @Override
    protected void refresh() {
        LogicDesign design = editor.design();
        if (!design.equals(analysed) || !editor.path().equals(analysedPath)) {
            if (analysed != null) {
                serverIssues = List.of();
                closeConfirmed = false;
            }
            if (session != null && design.equals(analysed)) { // seule la feuille affichée change
                parked.park(design, analysedPath, editor.path(), new ParkedSessions.Parked(logic, session));
            }
            analysed = design;
            analysedPath = editor.path();
            analyse();
        }
        if (!editor.path().equals(framedPath)) {
            framedPath = editor.path();
            frame(editor.sheet().parts().stream()
                    .map(part -> LogicEditor.bounds(part, editor.design())).toList());
        }
        if (tool == Tool.PLACE && placeElement instanceof LogicElement.Chip chip
                && !editor.canPlaceChip(chip.sheetName())) {
            setTool(Tool.SELECT);
        }
        if (getFocused() != nameBox && !nameBox.getValue().equals(editor.sheet().name())) {
            showName(editor.sheet().name());
        }
        nameBox.setEditable(!editor.isReadOnly());
        updateHistoryButtons();
        upButton.active = !editor.isTop();
        rebuildProperties();
    }

    /** Recompile la feuille affichée : connexions, simulation, défauts et chemin critique. */
    private void analyse() {
        LogicSheet sheet = editor.sheet();
        List<GridPoint> pins = LogicEditor.pinPositions(sheet, editor.design());
        nets = LogicWiring.netMap(sheet, editor.design());
        lone = LogicWiring.loneLabels(sheet);
        ends = SheetGeometry.branches(pins, sheet.wires());
        widths = netWidths(sheet, nets);

        logic = null;
        session = null;
        timing = null;
        loop = false;
        incomplete = false;
        partWarnings.clear();
        List<ErcIssue> found = new ArrayList<>();
        Optional<ParkedSessions.Parked> left = parked.resume(editor.design(), editor.path());
        try {
            logic = left.isPresent() ? left.get().logic()
                    : SheetCompiler.compile(editor.view(), editor.scale(), true);
        } catch (ErcException failure) {
            found.add(failure.issue());
        }
        CompiledLogic complete = null;
        try {
            complete = logic == null ? null : SheetCompiler.compile(editor.view(), editor.scale(), false);
        } catch (ErcException unfinished) {
            incomplete = true;
            mark(unfinished.issue()); // la barre d'état dit « inachevé », la pièce montre où
        }
        if (editor.isTop()) {
            LogicValidator.validate(editor.design()).stream()
                    .filter(issue -> !found.contains(issue)).forEach(found::add);
        }
        issues = found;
        if (logic == null) {
            return;
        }
        session = left.isPresent() ? left.get().session() : newSession(sheet);
        for (DesignWarning warning : NetlistChecker.check(logic.netlist())) {
            switch (warning) {
                case DesignWarning.CombinationalLoop found2 -> found2.gates().forEach(gate ->
                        warn(gate, Component.translatable("screen.siliciumcraft.logic.loop")));
                case DesignWarning.FanOutExceeded over -> warn(over.gate(),
                        Component.translatable("screen.siliciumcraft.logic.fanout", over.load(),
                                over.gate().specs().fanOut()));
            }
        }
        try {
            timing = complete == null ? null : TimingAnalyzer.analyze(complete.netlist());
        } catch (CombinationalLoopException looped) {
            loop = true;
        }
    }

    /** Démarre la simulation de la feuille, avec les valeurs d'essai déjà données à ses entrées. */
    private LogicSession newSession(LogicSheet sheet) {
        LogicSession fresh = new LogicSession(logic);
        for (LogicPart part : sheet.parts()) {
            if (part.element() instanceof LogicElement.Input input) {
                Long value = inputs.get(inputKey(part));
                if (value != null) {
                    fresh.setInput(part.ref(), input.width(), value.intValue());
                }
            }
        }
        if (!running) {
            fresh.settle(EVENTS_PER_FRAME);
        }
        return fresh;
    }

    private Map<Integer, Integer> netWidths(LogicSheet sheet, NetMap map) {
        Map<Integer, Integer> found = new HashMap<>();
        for (LogicPart part : sheet.parts()) {
            for (LogicPin pin : LogicSymbols.pins(part.element(), editor.design())) {
                map.netAt(part.positionOf(pin)).ifPresent(net -> found.merge(net, pin.width(), Math::max));
            }
        }
        return found;
    }

    /** Signale sur sa pièce le premier manque d'un circuit inachevé. */
    private void mark(ErcIssue issue) {
        // « U7 », « IC3 › U7 » ou « Y[2] » : la pièce de la feuille est au début du chemin.
        String path = issue.path();
        if (!path.isEmpty()) {
            partWarnings.computeIfAbsent(path.split("[ \\[]", 2)[0], ref -> new ArrayList<>()).add(issueText(issue));
        }
    }

    /** Range un avertissement sur l'élément de la feuille qui contient la porte. */
    private void warn(Gate gate, Component warning) {
        // Au fond d'un sous-circuit : « Sortance dépassée (dans IC3 › U7) ».
        Component text = gate.name().contains("/") ? warning.copy().append(" ")
                .append(Component.translatable("erc.siliciumcraft.in_path", PartPath.readable(gate.name())))
                : warning;
        List<Component> list = partWarnings.computeIfAbsent(topRef(gate), ref -> new ArrayList<>());
        if (!list.contains(text)) {
            list.add(text);
        }
    }

    private static String topRef(Gate gate) {
        // « IC3[2]/U1 » : la puce IC3 de la feuille, quelle que soit la copie.
        return gate.name().split("[/\\[]", 2)[0];
    }

    private String inputKey(LogicPart part) {
        return String.join("/", editor.path()) + "/" + part.ref();
    }

    private long inputValue(LogicPart part) {
        return inputs.getOrDefault(inputKey(part), 0L);
    }

    private void setInput(LogicPart part, int width, long value) {
        inputs.put(inputKey(part), value);
        if (session != null) {
            session.setInput(part.ref(), width, (int) value);
            if (!running) {
                session.settle(EVENTS_PER_FRAME);
            }
        }
    }

    private void toggleRunning() {
        running = !running;
        late = false;
    }

    /** Met en pause et avance d'un front d'horloge. */
    private void step() {
        running = false;
        if (session != null) {
            session.stepEdge(EVENTS_PER_FRAME);
        }
    }

    private void animate() {
        long now = Util.getMillis();
        double seconds = Math.min(0.1, (now - lastFrameMs) / 1000.0);
        lastFrameMs = now;
        if (running && session != null) {
            late = !session.advance(Math.round(SPEEDS_PS[speed] * seconds), EVENTS_PER_FRAME);
        }
    }

    // ---- Palette ------------------------------------------------------------------

    private LogicElement.Label label() {
        return labelTemplate != null ? labelTemplate : new LogicElement.Label(editor.freeLabelName(), 1);
    }

    /** @return les portes proposées : celles du joueur, et celles du plan */
    private List<GateModel> models() {
        Map<java.util.UUID, GateModel> models = new HashMap<>();
        available.forEach(model -> models.put(model.id(), model));
        editor.design().gateModels().forEach(model -> models.put(model.id(), model));
        return models.values().stream()
                .sorted(Comparator.comparing(GateModel::type).thenComparingInt(GateModel::inputCount)
                        .thenComparing(GateModel::name).thenComparing(GateModel::id))
                .toList();
    }

    private boolean owned(GateModel model) {
        return permitted.stream().anyMatch(model::isSameGate);
    }

    private static Component gateName(GateModel model) {
        if (!model.name().isBlank()) {
            return Component.literal(model.name());
        }
        Component type = Component.translatable(InventionSheetItem.gateKey(model.type()));
        return model.inputCount() > 2
                ? Component.empty().append(type).append(" " + model.inputCount()) : type;
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        Stream.of(new LogicElement.Input(1), new LogicElement.Output(1), new LogicElement.Constant(1, 1),
                        new LogicElement.Clock(DEFAULT_HALF_PERIOD_PS),
                        new LogicElement.Clock(DEFAULT_QUARTZ_HALF_PERIOD_PS, true), new LogicElement.Splitter(4),
                        label())
                .forEach(element -> entries.add(Entry.element(typeName(element), element, null)));
        entries.add(Entry.title("screen.siliciumcraft.logic.gates"));
        List<GateModel> models = models();
        models.forEach(model -> entries.add(Entry.element(gateName(model),
                new LogicElement.Gate(model.id()), model)));
        if (models.isEmpty()) {
            entries.add(Entry.title("screen.siliciumcraft.logic.no_gates"));
        }
        entries.add(Entry.title("screen.siliciumcraft.logic.chips"));
        LogicDesign design = editor.design();
        Set<String> etched = design.etchedChips();
        for (LogicSheet chip : design.chips()) {
            Lithography tier = design.silicon().get(chip.name());
            if (tier != null || !etched.contains(chip.name())) { // l'intérieur d'une puce ne se pose pas seul
                entries.add(Entry.element(Component.literal(chipLabel(chip.name(), tier)),
                        new LogicElement.Chip(chip.name()), null));
            }
        }
        entries.add(new Entry(Component.translatable("screen.siliciumcraft.logic.new_chip"), null, null,
                true, null));
        if (!importable.isEmpty()) {
            entries.add(Entry.title("screen.siliciumcraft.logic.imports"));
            importable.forEach(item -> entries.add(new Entry(Component.literal("+ "
                    + chipLabel(item.plan().sheet().name(), item.tier().orElse(null))),
                    null, null, false, item)));
        }
        return entries;
    }

    /** @param tier {@code null} pour un sous-circuit en transistors */
    private static String chipLabel(String name, @Nullable Lithography tier) {
        return tier == null ? name : tier.name() + " " + name; // devant : un long nom est coupé
    }

    /** Dans une puce de silicium, on regarde sans modifier. */
    @Override
    protected void setTool(Tool next) {
        boolean blocked = editor.isReadOnly() && next != Tool.SELECT;
        super.setTool(blocked ? Tool.SELECT : next);
        if (blocked) {
            refused("");
        }
    }

    @Override
    protected void refused(String key) {
        if (editor.isReadOnly()) {
            say(Component.translatable("screen.siliciumcraft.logic.read_only"), WARNING);
        } else {
            super.refused(key);
        }
    }

    private static String frequency(LogicElement.Clock clock) {
        return InventionReportScreen.quantity(PS_PER_SECOND / 2 / clock.halfPeriodPs(), "Hz");
    }

    private static Component typeName(LogicElement element) {
        return Component.translatable("screen.siliciumcraft.logic." + switch (element) {
            case LogicElement.Gate gate -> "gates";
            case LogicElement.Input input -> "input";
            case LogicElement.Output output -> "output";
            case LogicElement.Constant constant -> "constant";
            case LogicElement.Clock clock -> clock.quartz() ? "quartz" : "clock";
            case LogicElement.Splitter splitter -> "splitter";
            case LogicElement.Slicer slicer -> "splitter";
            case LogicElement.Label label -> "label";
            case LogicElement.Chip chip -> "chip";
        });
    }

    private int visibleRows() {
        return (height - STATUS - TOP) / ROW;
    }

    private Entry entryAt(double mouseX, double mouseY) {
        if (mouseX < 0 || mouseX >= PALETTE_WIDTH - 1 || mouseY < TOP
                || mouseY >= TOP + visibleRows() * ROW) {
            return null;
        }
        List<Entry> entries = entries();
        int index = scroll + (int) ((mouseY - TOP) / ROW);
        return index < entries.size() ? entries.get(index) : null;
    }

    @Override
    protected void clickPanel(double mouseX, double mouseY) {
        Entry entry = entryAt(mouseX, mouseY);
        if (entry == null) {
            return;
        }
        boolean twice = entry.equals(lastEntry) && Util.getMillis() - lastEntryMs < 350;
        lastEntry = entry;
        lastEntryMs = Util.getMillis();
        if (entry.newChip()) {
            setTool(Tool.SELECT);
            editor.clearSelection();
            namingChip = true;
        } else if (entry.source() != null) {
            importPlan(entry.source());
        } else if (entry.element() instanceof LogicElement.Chip chip && twice) {
            setTool(Tool.SELECT);
            editor.openChip(chip.sheetName());
        } else if (entry.element() instanceof LogicElement.Chip chip
                && !editor.canPlaceChip(chip.sheetName())) {
            setTool(Tool.SELECT);
            say(Component.translatable("screen.siliciumcraft.logic.recursion"), WARNING);
        } else if (entry.element() instanceof LogicElement.Clock && !editor.isTop()) {
            say(Component.translatable("screen.siliciumcraft.logic.clock_top"), WARNING);
        } else if (entry.element() != null) {
            startPlacing(entry.element(), entry.model());
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < PALETTE_WIDTH) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, entries().size() - visibleRows()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean placeAt(GridPoint point) {
        return placeElement instanceof LogicElement.Gate
                ? editor.placeGate(placeModel, point, placeOrientation)
                : editor.place(placeElement, point, placeOrientation);
    }

    @Override
    protected boolean doubleClickPart(int index) {
        LogicPart part = editor.sheet().parts().get(index);
        switch (part.element()) {
            case LogicElement.Input input when input.width() == 1 ->
                    setInput(part, 1, inputValue(part) ^ 1);
            case LogicElement.Input input -> focusTestBox = true;
            case LogicElement.Chip chip -> editor.openChip(chip.sheetName());
            case LogicElement.Label label -> focusLabelBox = true;
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    protected boolean supportsGrab() {
        return !editor.isReadOnly();
    }

    @Override
    protected boolean applyMove(int dx, int dy) {
        if (detached) {
            return editor.move(dx, dy);
        }
        boolean same = editor.dragged(dx, dy).sameConnections();
        if (!editor.drag(dx, dy)) {
            return false;
        }
        if (!same) {
            say(Component.translatable("screen.siliciumcraft.logic.reconnected"), WARNING);
        }
        return true;
    }

    /** Ctrl+C, Ctrl+X et Ctrl+V. @return {@code true} si la touche est l'une d'elles */
    private boolean clipboardKey(char letter) {
        if (letter != 'c' && letter != 'x' && letter != 'v') {
            return false;
        }
        if (letter == 'v') {
            if (clipboard != null) {
                editor.paste(clipboard, pasteTarget(), this::owned).ifPresentOrElse(this::refusedPaste,
                        () -> {
                            // Sans passer par setTool, qui viderait la sélection fraîchement collée.
                            tool = Tool.SELECT;
                            wireStart = null;
                        });
            }
        } else {
            editor.copy().ifPresent(clip -> {
                clipboard = clip;
                if (letter == 'x' && !editor.delete()) {
                    refused("limit");
                } else if (letter == 'c') {
                    say(Component.translatable("screen.siliciumcraft.logic.copied",
                            clip.parts().size(), clip.wires().size()), WIRE);
                }
            });
        }
        refresh();
        return true;
    }

    private void refusedPaste(LogicClip.Refusal refusal) {
        say(Component.translatable(switch (refusal) {
            case READ_ONLY -> "screen.siliciumcraft.logic.read_only";
            case RECURSION -> "screen.siliciumcraft.logic.recursion";
            case CLOCK -> "screen.siliciumcraft.logic.clock_top";
            case GATE -> "screen.siliciumcraft.logic.paste_gate";
            case CONFLICT -> "screen.siliciumcraft.logic.paste_conflict";
            case LIMIT -> "screen.siliciumcraft.editor.limit";
        }), ERROR);
    }

    @Override
    protected boolean leaveLevel() {
        return editor.up();
    }

    @Override
    protected boolean typed(char letter) {
        if (letter == ' ') {
            toggleRunning();
        } else if (letter == 'n') {
            step();
        } else if (letter == 'l') {
            startPlacing(label(), null);
        } else {
            return super.typed(letter);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (namingChip && getFocused() instanceof EditBox box && box != nameBox
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            createChip(box.getValue());
            refresh();
            return true;
        }
        if (namingChip && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            namingChip = false;
            setFocused(null);
            refresh();
            return true;
        }
        if (!(getFocused() instanceof EditBox) && drag == Drag.NONE
                && (hasControlDown() || (modifiers & GLFW.GLFW_MOD_CONTROL) != 0)
                && clipboardKey(layoutLetter(keyCode, scanCode))) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void createChip(String name) {
        if (editor.createChip(name.strip())) {
            namingChip = false;
            setFocused(null);
            editor.openChip(name.strip());
        } else {
            say(Component.translatable("screen.siliciumcraft.logic.bad_chip_name"), ERROR);
        }
    }

    // ---- Propriétés -------------------------------------------------------------------

    @Override
    protected void commitFields() {
        if (!nameBox.getValue().equals(editor.sheet().name()) && !editor.setName(nameBox.getValue())) {
            say(Component.translatable("screen.siliciumcraft.logic.bad_chip_name"), ERROR);
            nameBox.setValue(editor.sheet().name());
        }
        for (Field field : List.copyOf(fields)) {
            String typed = field.box().getValue();
            if (typed.equals(field.initial())) {
                continue;
            }
            if (field.apply().test(typed)) {
                shownKey = null; // le panneau reprend la valeur telle qu'enregistrée
                return;
            }
            // Une liste de tranches dit précisément quel morceau est faux.
            say(sliceFault != null ? sliceFault : Component.translatable(field.refusal()), ERROR);
            sliceFault = null;
            field.box().setValue(field.initial());
        }
    }

    @Override
    protected void revertFields() {
        shownKey = null;
        namingChip = false;
        nameBox.setValue(editor.sheet().name());
    }

    private void rebuildProperties() {
        OptionalInt single = editor.singlePart();
        if (single.isPresent() || tool == Tool.PLACE) {
            namingChip = false;
        }
        LogicPart part = single.isPresent() ? editor.sheet().parts().get(single.getAsInt()) : null;
        Object key = part != null ? List.of(part, inputKey(part), inputValue(part))
                : namingChip ? "naming" : "";
        if (!key.equals(shownKey)) {
            shownKey = key;
            if (propertyWidgets.contains(getFocused())) {
                setFocused(null);
            }
            propertyWidgets.forEach(this::removeWidget);
            propertyWidgets.clear();
            fields.clear();
            widgetLabels.clear();
            testBox = null;
            labelBox = null;
            commonTitle = 0;
            infoTop = TOP + 26;
            if (part != null) {
                buildProperties(single.getAsInt(), part);
            } else if (namingChip) {
                buildChipNaming();
            }
        }
        if (focusTestBox && testBox != null) {
            setFocused(testBox);
            testBox.moveCursorToEnd(false);
            testBox.setHighlightPos(0);
        }
        focusTestBox = false;
        if (focusLabelBox && labelBox != null) {
            setFocused(labelBox);
            labelBox.moveCursorToEnd(false);
            labelBox.setHighlightPos(0);
        }
        focusLabelBox = false;
    }

    private void buildChipNaming() {
        EditBox box = new EditBox(font, canvasRight() + 4, TOP + 16, PROPERTIES_WIDTH - 8, 12,
                Component.translatable("screen.siliciumcraft.logic.chip_name"));
        box.setMaxLength(LogicLimits.MAX_NAME_LENGTH);
        add(box, null);
        add(Button.builder(Component.translatable("screen.siliciumcraft.logic.create"), b -> {
            createChip(box.getValue());
            refresh();
        }).bounds(canvasRight() + 4, TOP + 32, PROPERTIES_WIDTH - 8, 14).build(), null);
        setFocused(box);
    }

    private <T extends AbstractWidget> T add(T widget, Component label) {
        propertyWidgets.add(addRenderableWidget(widget));
        if (label != null) {
            widgetLabels.put(widget, label);
        }
        return widget;
    }

    private EditBox field(String labelKey, String initial, String refusalKey,
                          Predicate<String> apply) {
        Component label = Component.translatable(labelKey);
        EditBox box = new EditBox(font, canvasRight() + 4, infoTop + 9, PROPERTIES_WIDTH - 8, 12,
                label);
        box.setMaxLength(LogicLimits.MAX_NAME_LENGTH + 4);
        box.setValue(initial);
        box.moveCursorToStart(false);
        fields.add(new Field(label, box, initial, apply, refusalKey));
        infoTop += 25;
        return add(box, label);
    }

    private void buildProperties(int index, LogicPart part) {
        boolean port = part.element() instanceof LogicElement.Input
                || part.element() instanceof LogicElement.Output;
        if (!(part.element() instanceof LogicElement.Label)) { // son repère ne sert à rien au joueur
            field(port ? "screen.siliciumcraft.logic.port_name" : "screen.siliciumcraft.logic.part_ref",
                    part.ref(), "screen.siliciumcraft.logic.bad_ref", text -> editor.setRef(index, text));
        }
        switch (part.element()) {
            case LogicElement.Input input -> {
                widthField(index, input.width(), LogicElement.Input::new);
                if (input.width() == 1) {
                    add(Button.builder(Component.translatable("screen.siliciumcraft.logic.level",
                            inputValue(part)), b -> {
                                setInput(part, 1, inputValue(part) ^ 1);
                                setFocused(null);
                                refresh();
                            }).bounds(canvasRight() + 4, infoTop + 2, PROPERTIES_WIDTH - 8, 14)
                            .build(), null);
                    infoTop += 20;
                } else {
                    testBox = field("screen.siliciumcraft.logic.test_value",
                            hex(inputValue(part), input.width()), "screen.siliciumcraft.logic.bad_number",
                            text -> {
                                OptionalLong value = number(text, input.width());
                                value.ifPresent(v -> setInput(part, input.width(), v));
                                return value.isPresent();
                            });
                }
            }
            case LogicElement.Output output ->
                    widthField(index, output.width(), LogicElement.Output::new);
            case LogicElement.Constant constant -> {
                widthField(index, constant.width(), w -> new LogicElement.Constant(w, constant.value()));
                field("screen.siliciumcraft.logic.value",
                        Integer.toUnsignedString(constant.value()),
                        "screen.siliciumcraft.logic.bad_number", text -> {
                            OptionalLong value = number(text, constant.width());
                            return value.isPresent() && editor.setElement(index,
                                    new LogicElement.Constant(constant.width(), (int) value.getAsLong()));
                        });
            }
            case LogicElement.Clock clock when clock.quartz() -> field("screen.siliciumcraft.logic.frequency",
                    frequency(clock), "screen.siliciumcraft.logic.bad_frequency", text -> {
                        var hertz = SiValue.parse(text, "Hz");
                        return hertz.isPresent() && hertz.getAsDouble() > 0
                                && editor.setElement(index, new LogicElement.Clock(
                                        Math.round(PS_PER_SECOND / 2 / hertz.getAsDouble()), true));
                    });
            case LogicElement.Clock clock -> field("screen.siliciumcraft.logic.period",
                    InventionReportScreen.quantity(2 * clock.halfPeriodPs() / PS_PER_SECOND, "s"),
                    "screen.siliciumcraft.logic.bad_period", text -> {
                        var seconds = SiValue.parse(text, "s");
                        return seconds.isPresent() && editor.setElement(index, new LogicElement.Clock(
                                Math.round(seconds.getAsDouble() * PS_PER_SECOND / 2)));
                    });
            case LogicElement.Splitter splitter -> {
                widthField(index, splitter.width(), LogicElement.Splitter::new);
                sliceField(index, splitter.width(), List.of());
            }
            case LogicElement.Slicer slicer -> {
                widthField(index, slicer.width(), w -> new LogicElement.Slicer(w, slicer.slices()));
                sliceField(index, slicer.width(), slicer.slices());
            }
            case LogicElement.Label label -> {
                labelBox = field("screen.siliciumcraft.logic.net_name", label.name(),
                        "screen.siliciumcraft.logic.bad_net_name",
                        text -> setLabel(index, new LogicElement.Label(text.strip(), label.width())));
                widthField(index, label.width(), w -> new LogicElement.Label(label.name(), w));
            }
            case LogicElement.Chip chip -> {
                repeatFields(index, chip, repeat -> new LogicElement.Chip(chip.sheetName(), repeat));
                add(Button.builder(Component.translatable("screen.siliciumcraft.logic.open_chip"), b -> {
                    editor.openChip(chip.sheetName());
                    setFocused(null);
                    refresh();
                }).bounds(canvasRight() + 4, infoTop + 2, PROPERTIES_WIDTH - 8, 14).build(), null);
                infoTop += 20;
            }
            case LogicElement.Gate gate ->
                    repeatFields(index, gate, repeat -> new LogicElement.Gate(gate.modelId(), repeat));
        }
    }

    /** Nombre de copies, puis un bouton par entrée pour la dire commune à toutes les copies. */
    private void repeatFields(int index, LogicElement element, Function<Repeat, LogicElement> with) {
        Repeat repeat = element.repeat();
        field("screen.siliciumcraft.logic.copies", Integer.toString(repeat.copies()),
                "screen.siliciumcraft.logic.bad_copies", text -> {
                    OptionalLong copies = number(text, 6);
                    return copies.isPresent() && copies.getAsLong() >= 1
                            && editor.setElement(index, with.apply(new Repeat((int) copies.getAsLong(),
                                    repeat.common())));
                });
        if (repeat.copies() == 1) {
            return;
        }
        List<LogicPin> base = LogicSymbols.basePins(element, editor.design());
        List<String> pins = new ArrayList<>();
        for (int i = 0; i < base.size(); i++) {
            if (LogicSymbols.isInput(base.get(i))) {
                pins.add(LogicSymbols.pinKey(base.get(i), i));
            }
        }
        commonTitle = infoTop;
        infoTop += 10;
        // Deux colonnes, et des pages si les entrées dépassent la hauteur du panneau.
        int rows = Math.max(1, (height - STATUS - infoTop - 50) / 14);
        int perPage = rows * 2;
        int pages = Math.max(1, (pins.size() + perPage - 1) / perPage);
        commonPage = Math.floorMod(commonPage, pages);
        List<String> shown = pins.subList(commonPage * perPage, Math.min(pins.size(), (commonPage + 1) * perPage));
        int width = (PROPERTIES_WIDTH - 10) / 2;
        for (int i = 0; i < shown.size(); i++) {
            String pin = shown.get(i);
            boolean common = repeat.common().contains(pin);
            Component label = Component.literal((common ? "◆ " : "◇ ") + pin);
            add(Button.builder(label, b -> {
                List<String> next = new ArrayList<>(repeat.common());
                if (!next.remove(pin)) {
                    next.add(pin);
                }
                if (!editor.setElement(index, with.apply(new Repeat(repeat.copies(), next)))) {
                    say(Component.translatable("screen.siliciumcraft.logic.bad_copies"), ERROR);
                }
                setFocused(null);
                refresh();
            }).bounds(canvasRight() + 4 + (i % 2) * (width + 2), infoTop + (i / 2) * 14, width, 13)
                    .tooltip(Tooltip.create(Component.translatable(common
                            ? "screen.siliciumcraft.logic.pin_common" : "screen.siliciumcraft.logic.pin_per_copy", pin)))
                    .build(), null);
        }
        infoTop += (shown.size() + 1) / 2 * 14 + 2;
        if (pages > 1) {
            add(Button.builder(Component.literal((commonPage + 1) + "/" + pages + " ▶"), b -> {
                commonPage++;
                shownKey = null;
                setFocused(null);
                refresh();
            }).bounds(canvasRight() + 4, infoTop, PROPERTIES_WIDTH - 8, 13).build(), null);
            infoTop += 15;
        }
    }

    /** Tranches saisies en texte ; un champ vidé rend l'éclateur bit à bit. */
    private void sliceField(int index, int width, List<Slice> slices) {
        EditBox box = field("screen.siliciumcraft.logic.slices", "", "screen.siliciumcraft.logic.bad_slices",
                text -> setSlices(index, width, text));
        box.setMaxLength(Slice.MAX_TEXT);
        box.setValue(Slice.format(slices));
        box.moveCursorToStart(false);
        box.setTooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.logic.slices_tip")));
        fields.set(fields.size() - 1, new Field(fields.getLast().label(), box, box.getValue(),
                fields.getLast().apply(), fields.getLast().refusal()));
    }

    private boolean setSlices(int index, int width, String text) {
        Slice.Parsed parsed = Slice.parse(text, width);
        sliceFault = parsed.fault() == null ? null : Component.translatable(switch (parsed.fault()) {
            case SYNTAX -> "screen.siliciumcraft.logic.slice_syntax";
            case ORDER -> "screen.siliciumcraft.logic.slice_order";
            case RANGE -> "screen.siliciumcraft.logic.slice_range";
            case TOO_MANY -> "screen.siliciumcraft.logic.slice_too_many";
        }, parsed.token(), width - 1);
        return sliceFault == null && editor.setElement(index, parsed.slices().isEmpty()
                ? new LogicElement.Splitter(width) : new LogicElement.Slicer(width, parsed.slices()));
    }

    private boolean setLabel(int index, LogicElement.Label label) {
        if (!editor.setElement(index, label)) {
            return false;
        }
        labelTemplate = label;
        return true;
    }

    private void widthField(int index, int width,
                            java.util.function.IntFunction<LogicElement> element) {
        field("screen.siliciumcraft.logic.width", Integer.toString(width),
                "screen.siliciumcraft.logic.bad_width", text -> {
                    OptionalLong value = number(text, 6);
                    return value.isPresent()
                            && editor.setElement(index, element.apply((int) value.getAsLong()));
                });
    }

    /** @return un entier décimal, {@code 0x…} ou {@code 0b…} qui tient sur {@code width} bits */
    private static OptionalLong number(String text, int width) {
        String body = text.strip().toLowerCase(java.util.Locale.ROOT);
        int radix = body.startsWith("0x") ? 16 : body.startsWith("0b") ? 2 : 10;
        try {
            long value = Long.parseLong(radix == 10 ? body : body.substring(2), radix);
            return value >= 0 && value >>> width == 0 ? OptionalLong.of(value) : OptionalLong.empty();
        } catch (NumberFormatException unreadable) {
            return OptionalLong.empty();
        }
    }

    private static String hex(long value, int width) {
        String digits = Long.toHexString(value).toUpperCase(java.util.Locale.ROOT);
        return "0x" + "0".repeat(Math.max(0, (width + 3) / 4 - digits.length())) + digits;
    }

    // ---- Dessin ---------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        animate();
        super.render(graphics, mouseX, mouseY, partialTick);
        CanvasPainter painter = new CanvasPainter(graphics, font, guiScale());

        graphics.enableScissor(PALETTE_WIDTH, TOP, canvasRight(), canvasBottom());
        List<Component> tip = drawSheet(painter, mouseX, mouseY);
        graphics.disableScissor();

        drawPalette(graphics, painter);
        drawProperties(graphics);
        drawSimBar(graphics);
        drawPath(graphics);
        drawStatus(graphics, shownIssues());
        drawToolMarker(graphics);

        Entry entry = entryAt(mouseX, mouseY);
        if (entry != null && entry.element() != null) {
            graphics.renderComponentTooltip(font, entryTip(entry), mouseX, mouseY);
        } else if (!tip.isEmpty() && drag == Drag.NONE) {
            graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    private List<ErcIssue> shownIssues() {
        List<ErcIssue> all = new ArrayList<>(issues);
        serverIssues.stream().filter(i -> !all.contains(i)).forEach(all::add);
        return all;
    }

    @Override
    protected Component statusWarning() {
        if (editor.isReadOnly()) {
            return Component.translatable("screen.siliciumcraft.logic.read_only");
        }
        return incomplete && tool == Tool.SELECT
                ? Component.translatable("screen.siliciumcraft.logic.incomplete") : null;
    }

    private List<Component> entryTip(Entry entry) {
        List<Component> tip = new ArrayList<>();
        tip.add(entry.label());
        if (entry.model() != null) {
            tip.addAll(gateInfo(entry.model()));
        } else if (entry.element() instanceof LogicElement.Chip chip) {
            if (editor.design().silicon().containsKey(chip.sheetName())) {
                tip.add(Component.translatable("screen.siliciumcraft.logic.silicon_hint"));
            }
            tip.add(Component.translatable("screen.siliciumcraft.logic.chip_hint"));
        } else if (entry.source() != null) {
            tip.add(Component.translatable(entry.source().tier().isPresent()
                    ? "screen.siliciumcraft.logic.import_chip_tip" : "screen.siliciumcraft.logic.import_tip"));
        }
        return tip;
    }

    private List<Component> gateInfo(GateModel model) {
        List<Component> info = new ArrayList<>();
        info.add(Component.translatable("screen.siliciumcraft.logic.gate_info",
                Component.translatable(InventionSheetItem.gateKey(model.type())), model.inputCount()));
        var specs = model.specs();
        if (specs.clockToOutputPs() > 0) {
            info.add(time("t_clk_q", specs.clockToOutputPs()));
            info.add(time("t_setup", specs.setupTimePs()));
        } else {
            info.add(time("t_pd", specs.propagationDelayPs()));
        }
        info.add(Component.translatable("screen.siliciumcraft.logic.fan_out", specs.fanOut()));
        if (!owned(model)) {
            info.add(Component.translatable("screen.siliciumcraft.logic.not_owned")
                    .withColor(WARNING));
        }
        return info;
    }

    private static Component time(String key, long ps) {
        return Component.translatable("screen.siliciumcraft.logic." + key,
                InventionReportScreen.quantity(ps / PS_PER_SECOND, "s"));
    }

    private static String engineering(double value, String unit) {
        return EngineeringFormat.format(value, unit, InventionReportScreen.locale());
    }

    /** État d'une équipotentielle, tel qu'il se dessine : une couleur, un style et un caractère. */
    private record NetState(int color, String text, int width, boolean conflict) {
    }

    private NetState state(int net) {
        if (session == null || net >= logic.wires().size()) {
            return new NetState(WIRE, "", 1, false);
        }
        List<Signal> signals = session.signals(net);
        int width = signals.size();
        boolean conflict = session.isInConflict(net);
        if (width == 1) {
            Signal signal = signals.getFirst();
            int color = switch (signal) {
                case LOW -> LOW;
                case HIGH -> HIGH;
                case X -> UNKNOWN;
                case Z -> FLOATING;
            };
            return new NetState(conflict ? CONFLICT : color, conflict ? "X!" : signal.toString(), 1,
                    conflict);
        }
        long value = session.value(logic.wires().get(net));
        boolean floating = signals.stream().allMatch(signal -> signal == Signal.Z);
        String text = value >= 0 ? hex(value, width) : floating ? "Z" : "X";
        int color = value >= 0 ? BUS : floating ? FLOATING : UNKNOWN;
        return new NetState(conflict ? CONFLICT : color, conflict ? "X!" : text, width, conflict);
    }

    /** 0 : trait fin ; 1 : trait épais ; X : tirets ; Z : pointillés ; conflit : halo et croix. */
    private void drawWire(CanvasPainter painter, WireSegment wire, NetState state) {
        double step = view.step();
        int thick = CanvasPainter.stroke(step);
        boolean bus = state.width() > 1;
        if (state.conflict()) {
            wire(painter, wire, thick * 6, 0x66FF3030);
        }
        double size = bus ? thick * 3 : state.text().equals("1") || state.conflict() ? thick * 2.2 : thick;
        double dash = state.color() == UNKNOWN ? step * 0.45 : state.color() == FLOATING ? thick : 0;
        double gap = state.color() == UNKNOWN ? step * 0.3 : thick * 3;
        double x0 = view.screenX(wire.x1());
        double y0 = view.screenY(wire.y1());
        double length = Math.hypot(view.screenX(wire.x2()) - x0, view.screenY(wire.y2()) - y0);
        double ux = wire.y1() == wire.y2() ? 1 : 0;
        double uy = 1 - ux;
        if (dash == 0) {
            wire(painter, wire, size, state.color());
        } else {
            for (double at = 0; at < length; at += dash + gap) {
                double end = Math.min(length, at + dash);
                painter.line(x0 + ux * at, y0 + uy * at, x0 + ux * end, y0 + uy * end, size,
                        state.color());
            }
        }
        if (state.conflict()) {
            double r = thick * 2.5;
            for (double at = step / 2.0; at < length; at += step) {
                double x = x0 + ux * at;
                double y = y0 + uy * at;
                painter.line(x - r, y - r, x + r, y + r, thick, 0xFFFFFFFF);
                painter.line(x - r, y + r, x + r, y - r, thick, 0xFFFFFFFF);
            }
        }
    }

    /** Les valeurs sont le résultat attendu : à la taille du texte de l'interface si la place y est. */
    private int textScale() {
        return view.step() < 12 ? 1 : (int) Math.max(1, guiScale());
    }

    /** Petite étiquette sur fond sombre, centrée sur un point en pixels. */
    private void badge(CanvasPainter painter, String text, double cx, double cy, int color) {
        int scale = textScale();
        double halfWidth = font.width(text) * scale / 2.0 + scale;
        double halfHeight = 4.5 * scale;
        painter.rect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight, 0xF0101418);
        painter.frame(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight,
                Math.max(1, scale / 2.0), color);
        painter.text(text, cx + scale / 2.0, cy, scale, color);
    }

    /** L'état de chaque équipotentielle, écrit au milieu de son plus long fil. */
    private void drawNetLabels(CanvasPainter painter, LogicSheet sheet, NetMap map) {
        longestWires(sheet, map).forEach((net, wire) -> {
            NetState state = state(net);
            if (state.text().isEmpty() || length(wire) * view.step()
                    < (font.width(state.text()) + 6) * textScale()) {
                return;
            }
            badge(painter, state.text(), view.screenX((wire.x1() + wire.x2()) / 2.0),
                    view.screenY((wire.y1() + wire.y2()) / 2.0), state.color());
        });
    }

    /** Comme dans un vrai schéma : une barre oblique sur le bus, et son nombre de bits. */
    private void drawBusWidths(CanvasPainter painter, LogicSheet sheet, NetMap map, Map<Integer, Integer> bits) {
        double step = view.step();
        if (step < 8) {
            return;
        }
        Map<Integer, WireSegment> longest = longestWires(sheet, map);
        longest.forEach((net, wire) -> {
            int width = bits.getOrDefault(net, 1);
            if (width == 1 || length(wire) < 2) {
                return;
            }
            double x = view.screenX(wire.x1() + (wire.x2() - wire.x1()) * 0.2);
            double y = view.screenY(wire.y1() + (wire.y2() - wire.y1()) * 0.2);
            double r = step * 0.35;
            painter.line(x - r, y + r, x + r, y - r, CanvasPainter.stroke(step), LABEL);
            boolean flat = wire.y1() == wire.y2();
            painter.text(Integer.toString(width), x + (flat ? r : r * 2.6), y - (flat ? r * 2 : 0), textScale(),
                    LABEL);
        });
    }

    private static Map<Integer, WireSegment> longestWires(LogicSheet sheet, NetMap map) {
        Map<Integer, WireSegment> longest = new HashMap<>();
        for (int i = 0; i < sheet.wires().size(); i++) {
            longest.merge(map.netOfWire(i), sheet.wires().get(i), (a, b) -> length(a) >= length(b) ? a : b);
        }
        return longest;
    }

    private static int length(WireSegment wire) {
        return wire.x2() - wire.x1() + wire.y2() - wire.y1();
    }

    private Set<Integer> criticalNets(Set<String> refs) {
        Set<Integer> lit = new HashSet<>();
        if (!showPath || timing == null || logic == null) {
            return lit;
        }
        Stream.concat(Stream.concat(timing.launch().stream(), timing.criticalPath().stream()),
                timing.capture().stream()).forEach(gate -> refs.add(topRef(gate)));
        Stream.concat(timing.launch().stream(), timing.criticalPath().stream()).forEach(gate -> {
            var output = logic.netlist().gate(gate.name()).output();
            for (int net = 0; net < logic.wires().size(); net++) {
                if (logic.wires().get(net).contains(output)) {
                    lit.add(net);
                }
            }
        });
        return lit;
    }

    /** Dessine la feuille. @return le texte de l'infobulle sous la souris */
    private List<Component> drawSheet(CanvasPainter painter, int mouseX, int mouseY) {
        double step = view.step();
        int thick = CanvasPainter.stroke(step);
        boolean over = inCanvas(mouseX, mouseY);
        double mx = gridX(mouseX);
        double my = gridY(mouseY);
        GridPoint cursor = snap(mx, my);
        LogicDesign design = editor.design();

        // Pendant un glissé, on dessine le résultat prévu sans l'enregistrer.
        LogicSheet sheet = editor.sheet();
        NetMap map = nets;
        Map<GridPoint, Integer> points = ends;
        boolean moving = drag == Drag.MOVE && dragged;
        if (moving) {
            GridPoint delta = moveDelta(mouseX, mouseY);
            sheet = detached ? editor.moved(delta.x(), delta.y())
                    : editor.dragged(delta.x(), delta.y()).sheet();
            List<GridPoint> pins = LogicEditor.pinPositions(sheet, design);
            map = LogicWiring.netMap(sheet, design);
            points = SheetGeometry.branches(pins, sheet.wires());
        }

        OptionalInt hovered = OptionalInt.empty();
        if (over && tool != Tool.PLACE && !moving && drag != Drag.PAN) {
            OptionalInt wire = editor.wireAt(mx, my);
            if (Math.hypot(mx - cursor.x(), my - cursor.y()) <= PIN_REACH && isPin(cursor)) {
                hovered = map.netAt(cursor);
            } else if (wire.isPresent()) {
                hovered = OptionalInt.of(map.netOfWire(wire.getAsInt()));
            }
        }

        LogicSheet drawn = sheet;
        NetMap netsDrawn = map;
        Map<GridPoint, Integer> endsDrawn = points;
        OptionalInt lit = hovered;
        boolean live = !moving;
        Map<Integer, Integer> drawnWidths = moving ? netWidths(drawn, netsDrawn) : widths;
        Set<String> criticalRefs = new HashSet<>();
        Set<Integer> critical = criticalNets(criticalRefs);
        Set<Integer> chosenParts = editor.selectedParts();
        // Pendant un déplacement avec les fils, leurs numéros changent : on ne surligne que les pièces.
        Set<Integer> chosenWires = moving && !detached ? Set.of() : editor.selectedWires();
        painter.draw(() -> {
            drawGrid(painter);
            List<WireSegment> segments = drawn.wires();
            for (int i = 0; i < segments.size(); i++) {
                int net = netsDrawn.netOfWire(i);
                if (live && critical.contains(net)) {
                    wire(painter, segments.get(i), thick * 6, 0x7000E5FF);
                }
                if (lit.isPresent() && net == lit.getAsInt()) {
                    wire(painter, segments.get(i), thick * 4, HOVER);
                }
                if (chosenWires.contains(i)) {
                    wire(painter, segments.get(i), thick * 5, 0x80FFD54A);
                }
                drawWire(painter, segments.get(i), live && session != null ? state(net)
                        : new NetState(WIRE, "", drawnWidths.getOrDefault(net, 1), false));
            }
            for (int i = 0; i < drawn.parts().size(); i++) {
                drawPart(painter, drawn.parts().get(i), chosenParts.contains(i),
                        criticalRefs.contains(drawn.parts().get(i).ref()));
            }
            endsDrawn.forEach((point, count) -> drawEnd(painter, point, count,
                    live && netsDrawn.netAt(point).isPresent()
                            ? state(netsDrawn.netAt(point).getAsInt()).color() : WIRE));
            drawBusWidths(painter, drawn, netsDrawn, drawnWidths);
            if (live) {
                drawNetLabels(painter, drawn, netsDrawn);
                drawPortValues(painter, drawn);
            }
            drawGhost(painter, cursor, over);
            drawGesture(painter, mouseX, mouseY, cursor, over);
            for (ErcIssue issue : shownIssues()) {
                // Les positions sont celles de la feuille affichée, même pour un défaut enfoui.
                if (issue.code().severity() == ErcIssue.Severity.ERROR) {
                    drawErrorMarker(painter, issue.at());
                }
            }
        });

        List<Component> tip = new ArrayList<>();
        if (!over) {
            return tip;
        }
        for (ErcIssue issue : shownIssues()) {
            if (Math.hypot(mx - issue.at().x(), my - issue.at().y()) <= 1.0) {
                tip.add(issueText(issue));
            }
        }
        if (hovered.isPresent() && session != null) {
            NetState state = state(hovered.getAsInt());
            tip.add(state.width() == 1
                    ? Component.translatable("screen.siliciumcraft.logic.wire", state.text())
                    : Component.translatable("screen.siliciumcraft.logic.bus", state.width(),
                            state.text()));
            if (state.conflict()) {
                tip.add(Component.translatable("screen.siliciumcraft.logic.conflict").withColor(ERROR));
            }
        }
        OptionalInt under = editor.partAt(mx, my);
        if (under.isPresent() && hovered.isEmpty()) {
            LogicPart part = editor.sheet().parts().get(under.getAsInt());
            if (part.element() instanceof LogicElement.Gate gate) {
                design.gateModel(gate.modelId()).ifPresent(model -> {
                    tip.add(gateName(model));
                    tip.addAll(gateInfo(model));
                });
            }
            partWarnings.getOrDefault(part.ref(), List.of())
                    .forEach(warning -> tip.add(warning.copy().withColor(WARNING)));
        }
        if (under.isPresent() && lone.contains(editor.sheet().parts().get(under.getAsInt()))) {
            tip.add(Component.translatable("screen.siliciumcraft.logic.lone_label").withColor(WARNING));
        }
        return tip;
    }

    private void drawPart(CanvasPainter painter, LogicPart part, boolean chosen, boolean critical) {
        double step = view.step();
        LogicDesign design = editor.design();
        List<Stroke> strokes = LogicSymbols.symbol(part, design);
        double x = view.screenX(part.x());
        double y = view.screenY(part.y());
        boolean unowned = part.element() instanceof LogicElement.Gate gate
                && design.gateModel(gate.modelId()).map(model -> !owned(model)).orElse(true);
        if (critical) {
            painter.strokes(strokes, part.orientation(), x, y, step, CanvasPainter.stroke(step) * 4,
                    0x7000E5FF);
        }
        int color = chosen ? SELECTION : unowned || lone.contains(part) ? WARNING
                : critical ? CRITICAL : SYMBOL;
        painter.strokes(strokes, part.orientation(), x, y, step, CanvasPainter.stroke(step), color);
        // Les broches de plusieurs bits d'une porte, d'une puce ou d'un éclateur : épaisses comme leur bus.
        for (LogicPin pin : LogicSymbols.pins(part.element(), design)) {
            int side = Integer.signum(pin.position().x());
            boolean bus = part.element() instanceof LogicElement.Splitter
                    || part.element() instanceof LogicElement.Slicer;
            if (pin.width() == 1 || side == 0 && !bus) {
                continue;
            }
            GridPoint from = part.positionOf(pin);
            double dx = part.orientation().applyX(side == 0 ? 1 : -side, 0);
            double dy = part.orientation().applyY(side == 0 ? 1 : -side, 0);
            painter.line(view.screenX(from.x()), view.screenY(from.y()), view.screenX(from.x() + dx),
                    view.screenY(from.y() + dy), CanvasPainter.stroke(step) * 3, color);
        }

        SheetGeometry.Box box = LogicEditor.bounds(part, design);
        if (step >= 8) {
            String value = !(part.element() instanceof LogicElement.Clock clock) ? ""
                    : (clock.quartz() ? frequency(clock) : InventionReportScreen
                            .quantity(2 * clock.halfPeriodPs() / PS_PER_SECOND, "s")).replace(" ", "");
            if (part.element() instanceof LogicElement.Chip chip) {
                // Sous la boîte : à côté, le repère tomberait sur les fils des sorties.
                int scale = step < 12 ? 1 : (int) Math.max(1, Math.round(guiScale() * step / 24));
                painter.text(chipLabel(part.ref(), design.silicon().get(chip.sheetName())),
                        view.screenX((box.minX() + box.maxX()) / 2),
                        view.screenY(box.maxY()) + font.lineHeight * scale / 2.0, scale,
                        chosen ? SELECTION : LABEL);
            } else if (part.element() instanceof LogicElement.Gate
                    || part.element() instanceof LogicElement.Clock) {
                label(painter, box, part.ref(), value, chosen ? SELECTION : LABEL);
            }
        }
        if (unowned || partWarnings.containsKey(part.ref())) {
            double r = Math.max(5 * guiScale(), step * 0.4);
            double px = view.screenX(box.maxX());
            double py = view.screenY(box.minY());
            painter.disc(px, py, r, WARNING);
            painter.text(unowned ? "?" : "!", px + guiScale() / 2, py, (int) guiScale(), 0xFF101418);
        }
    }

    /** La valeur de chaque entrée et de chaque sortie, à côté de son étiquette. */
    private void drawPortValues(CanvasPainter painter, LogicSheet sheet) {
        for (LogicPart part : sheet.parts()) {
            boolean input = part.element() instanceof LogicElement.Input;
            if (!input && !(part.element() instanceof LogicElement.Output)) {
                continue;
            }
            OptionalInt net = nets.netAt(part.origin());
            if (session == null || net.isEmpty()) {
                continue;
            }
            NetState state = state(net.getAsInt());
            double dx = part.orientation().applyX(input ? -1 : 1, 0);
            double dy = part.orientation().applyY(input ? -1 : 1, 0);
            double half = font.width(state.text()) * textScale() / 2.0 + textScale();
            double away = 2.6 * view.step() + (dx != 0 ? half : 4.5 * textScale());
            badge(painter, state.text(), view.screenX(part.x()) + dx * away,
                    view.screenY(part.y()) + dy * away, state.color());
        }
    }

    private void drawGhost(CanvasPainter painter, GridPoint cursor, boolean over) {
        if (tool != Tool.PLACE || !over) {
            return;
        }
        LogicPart ghost = new LogicPart(placeElement, cursor.x(), cursor.y(), placeOrientation, "");
        painter.strokes(LogicSymbols.symbol(ghost, withPlacedModel()), placeOrientation,
                view.screenX(cursor.x()), view.screenY(cursor.y()), view.step(),
                CanvasPainter.stroke(view.step()), GHOST);
    }

    private LogicDesign withPlacedModel() {
        LogicDesign design = editor.design();
        return placeModel == null ? design
                : design.withGateModels(List.of(placeModel));
    }

    private void drawPalette(GuiGraphics graphics, CanvasPainter painter) {
        List<Entry> entries = entries();
        scroll = Math.clamp(scroll, 0, Math.max(0, entries.size() - visibleRows()));
        List<Entry> shown = entries.subList(scroll, Math.min(entries.size(), scroll + visibleRows()));
        for (int i = 0; i < shown.size(); i++) {
            Entry entry = shown.get(i);
            int y = TOP + i * ROW;
            int color = TEXT;
            int left = 3;
            if (entry.element() != null) {
                boolean active = tool == Tool.PLACE && entry.element().equals(placeElement);
                graphics.fill(1, y + 1, PALETTE_WIDTH - 2, y + ROW, active ? 0xFF5A5130 : SHEET);
                if (active) {
                    graphics.renderOutline(1, y + 1, PALETTE_WIDTH - 3, ROW - 1, SELECTION);
                }
                left = ICON_WIDTH + 2;
                boolean disabled = entry.element() instanceof LogicElement.Clock && !editor.isTop()
                        || entry.element() instanceof LogicElement.Chip chip
                        && !editor.canPlaceChip(chip.sheetName());
                color = disabled ? DIM_TEXT
                        : entry.model() != null && !owned(entry.model()) ? WARNING : TEXT;
            } else {
                color = entry.newChip() || entry.source() != null ? BUS : SELECTION;
            }
            String text = (entry.model() != null && !owned(entry.model()) ? "? " : "")
                    + entry.label().getString();
            graphics.drawString(font, font.plainSubstrByWidth(text, PALETTE_WIDTH - left - 3), left,
                    y + 3, color, false);
        }
        if (entries.size() > visibleRows()) { // barre de défilement
            int track = visibleRows() * ROW;
            int from = TOP + track * scroll / entries.size();
            graphics.fill(PALETTE_WIDTH - 2, from, PALETTE_WIDTH - 1,
                    from + track * visibleRows() / entries.size(), LABEL);
        }
        painter.draw(() -> {
            for (int i = 0; i < shown.size(); i++) {
                if (shown.get(i).element() != null) {
                    drawIcon(painter, shown.get(i), TOP + i * ROW);
                }
            }
        });
    }

    private void drawIcon(CanvasPainter painter, Entry entry, int y) {
        double s = guiScale();
        LogicDesign design = entry.model() == null ? LogicDesign.EMPTY
                : LogicDesign.EMPTY.withGateModels(List.of(entry.model()));
        LogicElement element = entry.element() instanceof LogicElement.Splitter
                ? new LogicElement.Splitter(3) : entry.element();
        LogicPart icon = new LogicPart(element, 0, 0, Orientation.R0, "");
        List<Stroke> strokes = element instanceof LogicElement.Chip
                ? List.of(Stroke.line(-1, -1.5, 1, -1.5, 1, 1.5, -1, 1.5, -1, -1.5),
                        Stroke.line(-2, -0.7, -1, -0.7), Stroke.line(-2, 0.7, -1, 0.7),
                        Stroke.line(1, 0, 2, 0))
                : LogicSymbols.symbol(icon, design).stream()
                        .filter(stroke -> !(stroke instanceof Stroke.Text)).toList();
        SheetGeometry.Box box = SheetGeometry.bounds(strokes, List.of(), Orientation.R0, 0, 0);
        double step = Math.min((ICON_WIDTH - 3) * s / (box.maxX() - box.minX()),
                (ROW - 3) * s / (box.maxY() - box.minY()));
        painter.strokes(strokes, Orientation.R0,
                (1 + ICON_WIDTH / 2.0) * s - (box.minX() + box.maxX()) / 2 * step,
                (y + (ROW + 1) / 2.0) * s - (box.minY() + box.maxY()) / 2 * step, step,
                Math.max(1, s / 2), SYMBOL);
    }

    private void drawProperties(GuiGraphics graphics) {
        int x = canvasRight() + 4;
        int wrap = PROPERTIES_WIDTH - 8;
        OptionalInt single = editor.singlePart();
        for (AbstractWidget widget : propertyWidgets) {
            Component label = widgetLabels.get(widget);
            if (label != null && widget.getY() > TOP + 10) {
                graphics.drawString(font, font.plainSubstrByWidth(label.getString(), wrap), x,
                        widget.getY() - 9, TEXT, false);
            }
        }
        if (commonTitle > 0) {
            graphics.drawString(font, font.plainSubstrByWidth(
                    Component.translatable("screen.siliciumcraft.logic.common").getString(), wrap), x, commonTitle,
                    TEXT, false);
        }
        if (namingChip) {
            graphics.drawString(font, Component.translatable("screen.siliciumcraft.logic.chip_name"), x,
                    TOP + 4, SELECTION, false);
            return;
        }
        if (single.isEmpty()) {
            drawHelp(graphics, TOP + 4, "screen.siliciumcraft.logic.help_text");
            return;
        }
        LogicPart part = editor.sheet().parts().get(single.getAsInt());
        List<Component> lines = new ArrayList<>();
        Component title = typeName(part.element());
        if (part.element() instanceof LogicElement.Gate gate) {
            var model = editor.design().gateModel(gate.modelId());
            title = model.map(LogicEditorScreen::gateName).orElse(title);
            model.ifPresent(m -> lines.addAll(gateInfo(m)));
        } else if (part.element() instanceof LogicElement.Chip chip) {
            title = Component.literal(chip.sheetName());
        }
        if (part.element() instanceof LogicElement.Output output && session != null) {
            nets.netAt(part.origin()).ifPresent(net -> lines.add(Component.translatable(
                    "screen.siliciumcraft.logic.reads", state(net).text())));
        }
        partWarnings.getOrDefault(part.ref(), List.of())
                .forEach(warning -> lines.add(warning.copy().withColor(WARNING)));
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), wrap), x, TOP + 4,
                SELECTION, false);
        int y = infoTop + 4;
        for (Component line : lines) {
            for (var row : font.split(line, wrap)) {
                if (y + 9 <= height - STATUS) {
                    graphics.drawString(font, row, x, y, DIM_TEXT, false);
                    y += 10;
                }
            }
        }
    }

    private void drawSimBar(GuiGraphics graphics) {
        playButton.setMessage(Component.literal(running ? "||" : "▶"));
        int y = canvasBottom() + 6;
        boolean overloaded = session != null && late && running;
        ToolbarLayout.Place room = simBar.speed();
        graphics.drawCenteredString(font, Component.translatable("screen.siliciumcraft.logic.speed",
                engineering(SPEEDS_PS[speed] / PS_PER_SECOND, "s")), PALETTE_WIDTH + room.left() + room.width() / 2, y,
                overloaded ? WARNING : TEXT);
        if (session == null) {
            return;
        }
        Component clock = overloaded
                ? Component.translatable("screen.siliciumcraft.logic.late")
                : Component.translatable("screen.siliciumcraft.logic.time",
                        engineering(session.timePs() / PS_PER_SECOND, "s"));
        if (font.width(clock) <= simBar.clock().width()) { // un temps coupé se lirait comme un autre
            graphics.drawString(font, clock, PALETTE_WIDTH + simBar.clock().left(), y,
                    overloaded ? WARNING : DIM_TEXT, false);
        }
    }

    private void drawPath(GuiGraphics graphics) {
        pathButton.active = timing != null;
        if (showPath) {
            graphics.fill(pathButton.getX() + 1, pathButton.getY() + 12,
                    pathButton.getX() + pathButton.getWidth() - 1, pathButton.getY() + 13, CRITICAL);
        }
        MutableComponent limit = loop ? Component.translatable("screen.siliciumcraft.logic.loop_short")
                : timing == null || timing.minPeriodPs() == 0
                ? Component.translatable("screen.siliciumcraft.logic.no_fmax")
                : Component.translatable("screen.siliciumcraft.logic.fmax",
                        engineering(timing.maxFrequencyHz(), "Hz"));
        if (loop) {
            limit.withStyle(style -> style.withColor(WARNING & RGB));
        }
        if (simBar.compact()) {
            pathButton.setMessage(limit);
        } else {
            graphics.drawString(font, limit, PALETTE_WIDTH + simBar.limit().left(), canvasBottom() + 20, TEXT, false);
        }
    }
}
