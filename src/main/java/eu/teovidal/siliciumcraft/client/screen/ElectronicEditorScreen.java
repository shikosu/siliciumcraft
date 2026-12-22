package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.client.canvas.Viewport;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcChecker;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ParamSpec;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSession;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Éditeur électronique : palette à gauche, feuille au centre, propriétés à droite, oscilloscope en
 * bas. L'écran ne fait que traduire la souris et le clavier en appels à {@link SchematicEditor} et
 * dessiner le résultat ; la simulation d'aperçu tourne sur le fil de {@link PreviewSession}.
 */
public class ElectronicEditorScreen extends Screen {

    // ---- Disposition, en pixels d'interface ------------------------------------------
    private static final int TOP = 20;
    private static final int STATUS = 13;
    private static final int PALETTE_WIDTH = 46;
    private static final int PROPERTIES_WIDTH = 112;
    private static final int CELL_WIDTH = 22;
    /** Ordonnée du premier paramètre, sous le titre (deux lignes au plus) et le repère. */
    private static final int FIELDS_TOP = TOP + 36;

    // ---- Couleurs ---------------------------------------------------------------
    private static final int PANEL = 0xFF23272F;
    private static final int PANEL_EDGE = 0xFF3A414D;
    private static final int SHEET = 0xFF14181E;
    private static final int GRID = 0xFF333A46;
    private static final int GRID_MAJOR = 0xFF59657A;
    private static final int SYMBOL = 0xFFE8E8E8;
    private static final int LABEL = 0xFF9FB0C4;
    private static final int WIRE = 0xFF7FD08A;
    private static final int SELECTION = 0xFFFFD54A;
    private static final int HOVER = 0x8840E0FF;
    private static final int GHOST = 0x99E8E8E8;
    private static final int ERROR = 0xFFFF5A52;
    private static final int WARNING = 0xFFFFA726;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int LOW_VOLTS = 0x5B8CFF;
    private static final int HIGH_VOLTS = 0xFF6B4A;
    private static final int NEGATIVE_VOLTS = 0xC060FF;
    private static final int MIDDLE_VOLTS = 0xC9CDB4;

    /** Distance à une broche en dessous de laquelle on la vise, en pas de grille. */
    private static final double PIN_REACH = 0.45;
    private static final long DOUBLE_CLICK_MS = 350;
    private static final long MESSAGE_MS = 4000;

    private enum Tool { SELECT, PLACE, WIRE, PROBE }

    private enum Drag { NONE, MOVE, RECT, PAN, WIRE }

    private record ValueField(ParamSpec param, EditBox box, String initial) {
    }

    private final SchematicEditor editor;
    private final Consumer<SchematicDesign> onSave;
    private final Viewport view = new Viewport();
    private final ScopePanel scope = new ScopePanel();
    private PreviewSession session;
    private TimeBase timeBase = TimeBase.DEFAULT;
    private boolean framed;

    // ---- État dérivé du schéma, recalculé par refresh() ----------------------------
    private SchematicDesign analysed;
    private TimeBase analysedTimeBase;
    private int revision;
    private NetMap nets;
    private Map<GridPoint, Integer> branches = Map.of();
    private List<ErcIssue> issues = List.of();

    // ---- Interaction ------------------------------------------------------------
    private Tool tool = Tool.SELECT;
    private String placeKind = "";
    private Orientation placeOrientation = Orientation.R0;
    private GridPoint wireStart;
    /** Fil commencé sur une broche avec l'outil de sélection : on y revient une fois le fil posé. */
    private boolean quickWire;
    private boolean horizontalFirst = true;
    private boolean cornerForced;
    private Drag drag = Drag.NONE;
    private double pressX;
    private double pressY;
    private boolean dragged;
    private int lastClickedPart = -1;
    private long lastClickMs;
    private double lastMouseX;
    private double lastMouseY;

    // ---- Enregistrement -------------------------------------------------------------
    private SchematicDesign savedDesign;
    private SchematicDesign pendingSave;
    private List<ErcIssue> serverIssues = List.of();
    private Component message = Component.empty();
    private int messageColor = TEXT;
    private long messageUntilMs;
    private boolean closeConfirmed;

    // ---- Widgets --------------------------------------------------------------------
    private EditBox nameBox;
    private Button familyButton;
    private Button selectButton;
    private Button wireButton;
    private Button probeButton;
    private Button undoButton;
    private Button redoButton;
    private final List<AbstractWidget> propertyWidgets = new ArrayList<>();
    private final List<ValueField> fields = new ArrayList<>();
    private Part shownPart;

    public ElectronicEditorScreen(SchematicDesign design, Consumer<SchematicDesign> onSave) {
        super(Component.translatable("screen.siliciumcraft.editor.title"));
        this.editor = new SchematicEditor(design);
        this.onSave = onSave;
        this.savedDesign = design;
    }

    /** Réponse du serveur à un enregistrement. */
    public void showSaveResult(boolean saved, List<ErcIssue> found) {
        serverIssues = List.copyOf(found);
        if (saved) {
            savedDesign = pendingSave != null ? pendingSave : savedDesign;
            say(Component.translatable("screen.siliciumcraft.editor.saved"), WIRE);
        } else {
            say(Component.translatable("screen.siliciumcraft.editor.refused"), ERROR);
        }
        pendingSave = null;
    }

    // ---- Cycle de vie ------------------------------------------------------------------

    @Override
    public void added() {
        session = new PreviewSession();
        analysed = null; // relance la simulation
    }

    @Override
    public void removed() {
        if (session != null) {
            session.close();
            session = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        propertyWidgets.clear();
        fields.clear();
        shownPart = null;

        nameBox = new EditBox(font, 4, 3, 84, 14,
                Component.translatable("screen.siliciumcraft.editor.name"));
        nameBox.setMaxLength(SchematicLimits.MAX_NAME_LENGTH);
        nameBox.setHint(Component.translatable("screen.siliciumcraft.editor.name"));
        nameBox.setValue(editor.design().name());
        addRenderableWidget(nameBox);

        int x = 92;
        familyButton = button(x, 36, Component.literal(editor.design().family()), "family",
                this::nextFamily);
        x += 40;
        selectButton = button(x, 30, Component.translatable("screen.siliciumcraft.editor.select"),
                "select", () -> setTool(Tool.SELECT));
        x += 31;
        wireButton = button(x, 30, Component.translatable("screen.siliciumcraft.editor.wire"),
                "wire", () -> setTool(Tool.WIRE));
        x += 31;
        probeButton = button(x, 38, Component.translatable("screen.siliciumcraft.editor.probe"),
                "probe", () -> setTool(Tool.PROBE));
        x += 42;
        undoButton = button(x, 16, Component.literal("↶"), "undo", editor::undo);
        x += 17;
        redoButton = button(x, 16, Component.literal("↷"), "redo", editor::redo);
        button(width - 76, 72, Component.translatable("screen.siliciumcraft.editor.save"), "save",
                this::save);

        int scopeHeight = Math.clamp(height * 36 / 100, 84, 180);
        scope.setBounds(PALETTE_WIDTH, height - STATUS - scopeHeight,
                width - PALETTE_WIDTH - PROPERTIES_WIDTH, scopeHeight);
        int scopeX = PALETTE_WIDTH + 2;
        int scopeY = height - STATUS - scopeHeight + 2;
        scopeButton(scopeX, scopeY, "−", "faster", () -> timeBase = timeBase.faster());
        scopeButton(scopeX + 62, scopeY, "+", "slower", () -> timeBase = timeBase.slower());
        scopeButton(scopeX + 80, scopeY, "−", "scale_down", () -> scope.changeScale(-1));
        scopeButton(scopeX + 94, scopeY, "+", "scale_up", () -> scope.changeScale(1));
        addRenderableWidget(Button.builder(Component.literal("auto"), b -> {
            scope.autoScale();
            setFocused(null);
        }).bounds(scopeX + 108, scopeY, 28, 12).build());

        if (!framed) {
            frameDesign();
            framed = true;
        }
        analysed = null;
        refresh();
    }

    private Button button(int x, int w, Component label, String tooltipKey, Runnable action) {
        return addRenderableWidget(Button.builder(label, pressed -> {
            action.run();
            refresh();
        }).bounds(x, 2, w, 16).tooltip(Tooltip.create(
                Component.translatable("screen.siliciumcraft.editor.tip." + tooltipKey))).build());
    }

    private void scopeButton(int x, int y, String label, String tooltipKey, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), pressed -> {
            action.run();
            refresh();
        }).bounds(x, y, 12, 12).tooltip(Tooltip.create(
                Component.translatable("screen.siliciumcraft.scope.tip." + tooltipKey))).build());
    }

    private double guiScale() {
        return minecraft.getWindow().getGuiScale();
    }

    private int canvasRight() {
        return width - PROPERTIES_WIDTH;
    }

    private int canvasBottom() {
        return height - STATUS - Math.clamp(height * 36 / 100, 84, 180);
    }

    private boolean inCanvas(double x, double y) {
        return x >= PALETTE_WIDTH && x < canvasRight() && y >= TOP && y < canvasBottom();
    }

    private void frameDesign() {
        double minX = -10;
        double minY = -6;
        double maxX = 10;
        double maxY = 6;
        List<Part> parts = editor.design().parts();
        if (!parts.isEmpty()) {
            minX = minY = Double.MAX_VALUE;
            maxX = maxY = -Double.MAX_VALUE;
            for (Part part : parts) {
                SchematicEditor.Box box = SchematicEditor.bounds(part);
                minX = Math.min(minX, box.minX());
                minY = Math.min(minY, box.minY());
                maxX = Math.max(maxX, box.maxX());
                maxY = Math.max(maxY, box.maxY());
            }
        }
        double s = guiScale();
        view.fit(minX, minY, maxX, maxY, PALETTE_WIDTH * s, TOP * s,
                (canvasRight() - PALETTE_WIDTH) * s, (canvasBottom() - TOP) * s, (int) (8 * s));
    }

    // ---- État dérivé ------------------------------------------------------------------

    /** À appeler après toute action : relance l'analyse et la simulation si le schéma a changé. */
    private void refresh() {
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
            analysed = design;
            analysedTimeBase = timeBase;
            revision++;
            simulate(design);
        }
        familyButton.setMessage(Component.literal(design.family()));
        if (getFocused() != nameBox && !nameBox.getValue().equals(design.name())) {
            nameBox.setValue(design.name());
        }
        undoButton.active = editor.canUndo();
        redoButton.active = editor.canRedo();
        rebuildProperties();
    }

    private void simulate(SchematicDesign design) {
        nets = CircuitExtractor.netsOf(design);
        branches = SchematicEditor.branches(design);
        List<ErcIssue> invalid = DesignValidator.validate(design);
        issues = invalid.isEmpty() ? ErcChecker.check(design) : invalid;
        if (session == null) {
            return;
        }
        if (issues.stream().anyMatch(i -> i.code().severity() == ErcIssue.Severity.ERROR)) {
            session.stop();
        } else {
            session.start(revision, CircuitExtractor.forPreview(design), design.probes(), timeBase);
        }
    }

    private Optional<PreviewSnapshot> snapshot() {
        return Optional.ofNullable(session).map(PreviewSession::latest)
                .filter(photo -> photo.revision() == revision);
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

    private void setTool(Tool next) {
        tool = next;
        wireStart = null;
        quickWire = false;
        if (next != Tool.SELECT) {
            editor.clearSelection();
        }
    }

    private void nextFamily() {
        List<LogicFamily> all = LogicFamily.ALL;
        int current = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).name().equals(editor.design().family())) {
                current = i;
            }
        }
        editor.setFamily(all.get((current + 1) % all.size()).name());
    }

    private void save() {
        commitFields();
        pendingSave = editor.design();
        closeConfirmed = false;
        say(Component.translatable("screen.siliciumcraft.editor.saving"), TEXT);
        onSave.accept(pendingSave);
    }

    private void say(Component text, int color) {
        message = text;
        messageColor = color;
        messageUntilMs = Util.getMillis() + MESSAGE_MS;
    }

    private void refused(String key) {
        say(Component.translatable("screen.siliciumcraft.editor." + key), WARNING);
    }

    /** Applique le nom et les valeurs saisis ; une valeur illisible ou hors bornes est signalée. */
    private void commitFields() {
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
                        InventionReportScreen.quantity(param.max(), param.unit())), ERROR);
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
            if (param == ComponentCatalog.CLOSED || param == ComponentCatalog.LEVEL) {
                String state = param == ComponentCatalog.CLOSED
                        ? part.value(param) >= 0.5 ? "closed" : "open"
                        : part.value(param) >= 0.5 ? "high" : "low";
                propertyWidgets.add(addRenderableWidget(Button.builder(
                        Component.translatable("screen.siliciumcraft.editor." + state), b -> {
                            editor.toggle(index.getAsInt());
                            setFocused(null);
                            refresh();
                        }).bounds(x, y + 10, PROPERTIES_WIDTH - 8, 14).build()));
            } else {
                EditBox box = new EditBox(font, x, y + 10, PROPERTIES_WIDTH - 8, 12,
                        Component.translatable("param.siliciumcraft." + param.key()));
                String initial = InventionReportScreen.quantity(part.value(param), "").strip();
                box.setValue(initial);
                box.moveCursorToStart(false);
                fields.add(new ValueField(param, box, initial));
                propertyWidgets.add(addRenderableWidget(box));
            }
            // 7 paramètres (générateur d'impulsions) doivent tenir sur un petit écran.
            y += Math.min(27, (height - STATUS - FIELDS_TOP) / kind.params().size());
        }
    }

    // ---- Souris -----------------------------------------------------------------------

    private double gridX(double mouseX) {
        return view.gridX(mouseX * guiScale());
    }

    private double gridY(double mouseY) {
        return view.gridY(mouseY * guiScale());
    }

    private static GridPoint snap(double x, double y) {
        return new GridPoint((int) Math.round(x), (int) Math.round(y));
    }

    private boolean isPin(GridPoint point) {
        return SchematicEditor.pinPositions(editor.design()).contains(point);
    }

    private boolean isConnectionPoint(GridPoint point) {
        return isPin(point)
                || editor.design().wires().stream().anyMatch(wire -> wire.contains(point));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        closeConfirmed = false;
        if (!(getFocused() instanceof EditBox box && box.isMouseOver(mouseX, mouseY))) {
            commitFields();
            refresh();
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            if (!(getFocused() instanceof EditBox)) {
                setFocused(null); // sinon Entrée ou Espace réappuierait sur le bouton
            }
            return true;
        }
        setFocused(null);
        pressX = mouseX;
        pressY = mouseY;
        dragged = false;
        if (inCanvas(mouseX, mouseY)) {
            if (button == 0) {
                clickSheet(gridX(mouseX), gridY(mouseY));
            } else {
                drag = Drag.PAN;
            }
        } else if (button == 0 && !clickPalette(mouseX, mouseY)) {
            scope.click(mouseX, mouseY, editor.design().probes().size());
        }
        refresh();
        return true;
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

    private int cellHeight() {
        int rows = (ComponentCatalog.all().size() + 1) / 2;
        return Math.min(CELL_WIDTH, (height - TOP - STATUS) / rows);
    }

    private int paletteIndex(double mouseX, double mouseY) {
        if (mouseX < 1 || mouseX >= 1 + 2 * CELL_WIDTH || mouseY < TOP) {
            return -1;
        }
        int index = (int) ((mouseY - TOP) / cellHeight()) * 2 + (int) ((mouseX - 1) / CELL_WIDTH);
        return index < ComponentCatalog.all().size() ? index : -1;
    }

    private void clickSheet(double x, double y) {
        GridPoint point = snap(x, y);
        switch (tool) {
            case PLACE -> {
                if (!editor.place(placeKind, point, placeOrientation)) {
                    refused("limit");
                }
                editor.clearSelection();
            }
            case PROBE -> {
                if (!editor.toggleProbe(point)) {
                    refused("probe_refused");
                }
            }
            case WIRE -> {
                if (wireStart == null) {
                    startWire(point);
                } else {
                    endWire(point);
                }
                drag = Drag.WIRE;
            }
            case SELECT -> select(x, y, point);
        }
    }

    private void select(double x, double y, GridPoint point) {
        if (!hasShiftDown() && isPin(point)
                && Math.hypot(x - point.x(), y - point.y()) <= PIN_REACH) {
            editor.clearSelection();
            tool = Tool.WIRE;
            quickWire = true;
            startWire(point);
            drag = Drag.WIRE;
            return;
        }
        OptionalInt part = editor.partAt(x, y);
        if (part.isPresent()) {
            int index = part.getAsInt();
            boolean twice = index == lastClickedPart
                    && Util.getMillis() - lastClickMs < DOUBLE_CLICK_MS;
            lastClickedPart = index;
            lastClickMs = Util.getMillis();
            if (hasShiftDown()) {
                editor.togglePartSelection(index);
                return;
            }
            if (!editor.selectedParts().contains(index)) {
                editor.selectPart(index);
            }
            if (twice && editor.toggle(index)) {
                lastClickedPart = -1;
                return;
            }
            drag = Drag.MOVE;
            return;
        }
        OptionalInt wire = editor.wireAt(x, y);
        if (wire.isPresent()) {
            if (!editor.selectedWires().contains(wire.getAsInt())) {
                editor.selectWire(wire.getAsInt());
            }
            drag = Drag.MOVE;
            return;
        }
        editor.clearSelection();
        drag = Drag.RECT;
    }

    private void startWire(GridPoint point) {
        wireStart = point;
        cornerForced = false;
    }

    private void endWire(GridPoint point) {
        if (point.equals(wireStart)) {
            cancelWire();
            return;
        }
        boolean connects = isConnectionPoint(point);
        if (!editor.addWire(wireStart, point, corner(point))) {
            refused("limit");
            cancelWire();
        } else if (connects) {
            cancelWire();
        } else {
            startWire(point); // fil en l'air : on continue depuis son bout
        }
    }

    private void cancelWire() {
        wireStart = null;
        if (quickWire) {
            quickWire = false;
            tool = Tool.SELECT;
        }
    }

    /** Sens du coude : le plus long côté d'abord, sauf si le joueur l'a choisi avec F. */
    private boolean corner(GridPoint end) {
        return cornerForced ? horizontalFirst
                : Math.abs(end.x() - wireStart.x()) >= Math.abs(end.y() - wireStart.y());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (drag == Drag.NONE) {
            return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        dragged |= Math.hypot(mouseX - pressX, mouseY - pressY) > 3;
        if (drag == Drag.PAN && dragged) {
            view.pan(dx * guiScale(), dy * guiScale());
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        Drag finished = drag;
        drag = Drag.NONE;
        switch (finished) {
            case MOVE -> {
                GridPoint delta = moveDelta(mouseX, mouseY);
                if (dragged && (delta.x() != 0 || delta.y() != 0)
                        && !editor.move(delta.x(), delta.y())) {
                    refused("limit");
                }
            }
            case RECT -> {
                if (dragged) {
                    editor.selectRect(gridX(pressX), gridY(pressY), gridX(mouseX), gridY(mouseY));
                }
            }
            case WIRE -> {
                if (dragged && wireStart != null && inCanvas(mouseX, mouseY)) {
                    endWire(snap(gridX(mouseX), gridY(mouseY)));
                }
            }
            case PAN -> {
                if (!dragged && button == 1) { // clic droit sans glisser : quitte l'outil
                    escapeTool();
                }
            }
            case NONE -> {
                return super.mouseReleased(mouseX, mouseY, button);
            }
        }
        refresh();
        return true;
    }

    private GridPoint moveDelta(double mouseX, double mouseY) {
        return snap(gridX(mouseX) - gridX(pressX), gridY(mouseY) - gridY(pressY));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inCanvas(mouseX, mouseY)) {
            view.zoom(scrollY, mouseX * guiScale(), mouseY * guiScale());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---- Clavier ------------------------------------------------------------------------

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        char letter = hasControlDown() || (modifiers & GLFW.GLFW_MOD_CONTROL) != 0
                ? layoutLetter(keyCode, scanCode) : 0;
        if (letter == 's') {
            save();
            refresh();
            return true;
        }
        if (getFocused() instanceof EditBox) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitFields();
                setFocused(null);
                refresh();
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                setFocused(null);
                shownPart = null;
                nameBox.setValue(editor.design().name());
                refresh();
            } else {
                super.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            escape();
        } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            editor.delete();
        } else if (letter == 'z') {
            editor.undo();
        } else if (letter == 'y') {
            editor.redo();
        } else if (letter == 'd') {
            editor.duplicate();
        } else {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        refresh();
        return true;
    }

    /** Lettre gravée sur la touche : les codes GLFW, eux, suivent la disposition américaine. */
    private static char layoutLetter(int keyCode, int scanCode) {
        String name = GLFW.glfwGetKeyName(keyCode, scanCode);
        if (name != null && name.length() == 1) {
            return Character.toLowerCase(name.charAt(0));
        }
        return keyCode >= GLFW.GLFW_KEY_A && keyCode <= GLFW.GLFW_KEY_Z
                ? (char) ('a' + keyCode - GLFW.GLFW_KEY_A) : 0;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (getFocused() instanceof EditBox) {
            return super.charTyped(codePoint, modifiers);
        }
        boolean placing = tool == Tool.PLACE;
        switch (Character.toLowerCase(codePoint)) {
            case 'r' -> {
                if (placing) {
                    placeOrientation = placeOrientation.rotated();
                } else {
                    editor.rotate();
                }
            }
            case 'f' -> {
                if (placing) {
                    placeOrientation = placeOrientation.flipped();
                } else if (wireStart != null) {
                    horizontalFirst = !corner(snap(gridX(lastMouseX), gridY(lastMouseY)));
                    cornerForced = true;
                } else {
                    editor.flip();
                }
            }
            case 'w' -> setTool(Tool.WIRE);
            case 'p' -> setTool(Tool.PROBE);
            default -> {
                return false;
            }
        }
        refresh();
        return true;
    }

    private void escapeTool() {
        if (wireStart != null) {
            cancelWire();
        } else {
            setTool(Tool.SELECT);
        }
    }

    private void escape() {
        if (tool != Tool.SELECT) {
            escapeTool();
        } else if (editor.hasSelection()) {
            editor.clearSelection();
        } else if (!editor.design().equals(savedDesign) && !closeConfirmed) {
            closeConfirmed = true;
            say(Component.translatable("screen.siliciumcraft.editor.unsaved"), WARNING);
        } else {
            onClose();
        }
    }

    // ---- Dessin ---------------------------------------------------------------------

    /** Fond uni : le flou de Minecraft rendrait la feuille illisible. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, PANEL);
        graphics.fill(PALETTE_WIDTH, TOP, canvasRight(), canvasBottom(), SHEET);
        graphics.fill(0, TOP - 1, width, TOP, PANEL_EDGE);
        graphics.fill(PALETTE_WIDTH - 1, TOP, PALETTE_WIDTH, height - STATUS, PANEL_EDGE);
        graphics.fill(canvasRight(), TOP, canvasRight() + 1, height - STATUS, PANEL_EDGE);
        graphics.fill(PALETTE_WIDTH, canvasBottom(), canvasRight(), canvasBottom() + 1, PANEL_EDGE);
        graphics.fill(0, height - STATUS, width, height - STATUS + 1, PANEL_EDGE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        super.render(graphics, mouseX, mouseY, partialTick);
        CanvasPainter painter = new CanvasPainter(graphics, font, guiScale());
        Optional<PreviewSnapshot> photo = snapshot();
        List<ErcIssue> found = shownIssues();
        double volts = fullScale(photo);

        graphics.enableScissor(PALETTE_WIDTH, TOP, canvasRight(), canvasBottom());
        List<Component> hover = drawSheet(painter, mouseX, mouseY, photo, found, volts);
        drawVoltageKey(graphics, photo, volts);
        graphics.disableScissor();

        drawPalette(graphics, painter);
        drawProperties(graphics);
        scope.render(graphics, font, painter, guiScale(), editor.design().probes().size(), photo,
                timeBase, InventionReportScreen.locale());
        drawScopeHeader(graphics, photo);
        drawStatus(graphics, found);
        drawToolMarker(graphics);

        int cell = paletteIndex(mouseX, mouseY);
        if (cell >= 0) {
            graphics.renderTooltip(font, Component.translatable(
                    "part.siliciumcraft." + ComponentCatalog.all().get(cell).id()), mouseX, mouseY);
        } else if (!hover.isEmpty() && drag == Drag.NONE) {
            graphics.renderComponentTooltip(font, hover, mouseX, mouseY);
        }
    }

    private void drawToolMarker(GuiGraphics graphics) {
        Button active = switch (tool) {
            case SELECT -> selectButton;
            case WIRE -> wireButton;
            case PROBE -> probeButton;
            case PLACE -> null;
        };
        if (active != null) {
            graphics.fill(active.getX() + 1, 17, active.getX() + active.getWidth() - 1, 19, SELECTION);
        }
    }

    /** @return la tension qui correspond à la couleur la plus chaude, en volts */
    private double fullScale(Optional<PreviewSnapshot> photo) {
        double volts = LogicFamily.byName(editor.design().family()).orElse(LogicFamily.CMOS_5V)
                .supplyV();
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
        double s = guiScale();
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
            painter.grid(view, PALETTE_WIDTH * s, TOP * s, canvasRight() * s, canvasBottom() * s,
                    GRID, GRID_MAJOR);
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
                painter.symbol(part, view.screenX(part.x()), view.screenY(part.y()), step,
                        chosen ? SELECTION : SYMBOL);
                label(painter, part, chosen ? SELECTION : LABEL);
            }
            ends.forEach((point, count) -> {
                double px = view.screenX(point.x());
                double py = view.screenY(point.y());
                if (count >= 3) {
                    double v = map.netAt(point).isPresent()
                            ? netVolts(values, map.netAt(point).getAsInt()) : Double.NaN;
                    painter.disc(px, py, thick * 2.2,
                            Double.isNaN(v) ? WIRE : voltageColor(v, volts));
                } else if (count == 1) { // bout libre
                    double r = thick * 2;
                    painter.frame(px - r, py - r, px + r, py + r, Math.max(1, thick / 2.0), WARNING);
                }
            });
            drawProbes(painter, sheet);
            drawPreview(painter, mouseX, mouseY, cursor, over);
            for (ErcIssue issue : found) {
                if (issue.code().severity() == ErcIssue.Severity.ERROR) {
                    double px = view.screenX(issue.at().x()) - step * 0.7;
                    double py = view.screenY(issue.at().y()) - step * 0.7;
                    double r = Math.max(5 * s, step * 0.45);
                    painter.disc(px, py, r, ERROR);
                    painter.text("!", px + s / 2, py, (int) s, 0xFFFFFFFF);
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

    private void wire(CanvasPainter painter, WireSegment wire, double width, int color) {
        painter.line(view.screenX(wire.x1()), view.screenY(wire.y1()),
                view.screenX(wire.x2()), view.screenY(wire.y2()), width, color);
    }

    /** Repère et valeur principale, au-dessus d'un composant couché ou à droite d'un debout. */
    private void label(CanvasPainter painter, Part part, int color) {
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        double step = view.step();
        if (kind == null || step < 8 || kind.role().isLabel()) {
            return; // les broches portent déjà leur nom dans leur symbole
        }
        String value = "";
        if (!kind.params().isEmpty() && kind.params().getFirst() != ComponentCatalog.CLOSED) {
            ParamSpec main = kind.params().stream()
                    .filter(p -> p.key().equals("frequency") || p.key().equals("period"))
                    .findFirst().orElse(kind.params().getFirst());
            value = InventionReportScreen.quantity(part.value(main), main.unit()).replace(" ", "");
        }
        int scale = step < 12 ? 1 : (int) Math.max(1, Math.round(guiScale() * step / 24));
        SchematicEditor.Box box = SchematicEditor.bounds(part);
        if (box.maxX() - box.minX() >= box.maxY() - box.minY()) {
            painter.text((part.ref() + " " + value).strip(),
                    view.screenX((box.minX() + box.maxX()) / 2),
                    view.screenY(box.minY()) - font.lineHeight * scale / 2.0, scale, color);
        } else {
            double left = view.screenX(box.maxX()) + 2 * scale;
            double middle = view.screenY((box.minY() + box.maxY()) / 2);
            painter.textAt(part.ref(), left,
                    middle - (value.isEmpty() ? 4 : font.lineHeight) * scale, scale, color);
            if (!value.isEmpty()) {
                painter.textAt(value, left, middle + scale, scale, color);
            }
        }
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

    /** Ce qui n'est pas encore posé : composant fantôme, fil en cours, rectangle de sélection. */
    private void drawPreview(CanvasPainter painter, int mouseX, int mouseY, GridPoint cursor,
                             boolean over) {
        double s = guiScale();
        double step = view.step();
        int thick = CanvasPainter.stroke(step);
        if (tool == Tool.PLACE && over) {
            String ref = placeKind.equals("input") ? "A" : placeKind.equals("output") ? "Y" : "";
            Part ghost = new Part(placeKind, cursor.x(), cursor.y(), placeOrientation, ref, Map.of());
            painter.symbol(ghost, view.screenX(cursor.x()), view.screenY(cursor.y()), step, GHOST);
        }
        if ((tool == Tool.WIRE || tool == Tool.PROBE) && over) {
            double r = thick * 2.5;
            painter.frame(view.screenX(cursor.x()) - r, view.screenY(cursor.y()) - r,
                    view.screenX(cursor.x()) + r, view.screenY(cursor.y()) + r, thick, SELECTION);
        }
        if (wireStart != null && over) {
            SchematicEditor.route(wireStart, cursor, corner(cursor))
                    .forEach(segment -> wire(painter, segment, thick, SELECTION));
        }
        if (drag == Drag.RECT && dragged) {
            double x0 = Math.min(pressX, mouseX) * s;
            double y0 = Math.min(pressY, mouseY) * s;
            double x1 = Math.max(pressX, mouseX) * s;
            double y1 = Math.max(pressY, mouseY) * s;
            painter.rect(x0, y0, x1, y1, 0x30FFD54A);
            painter.frame(x0, y0, x1, y1, s, SELECTION);
        }
    }

    /** Échelle des couleurs de fil, dans un coin de la feuille. */
    private void drawVoltageKey(GuiGraphics graphics, Optional<PreviewSnapshot> photo,
                                double volts) {
        if (photo.isEmpty() || photo.get().netVolts().length == 0) {
            return;
        }
        String high = EngineeringFormat.format(volts, "V", InventionReportScreen.locale());
        int barWidth = 40;
        int right = canvasRight() - 4;
        int left = right - font.width(high) - 4 - barWidth - 4 - font.width("0 V");
        int y = TOP + 4;
        graphics.fill(left - 3, y - 2, right + 2, y + 10, 0xC0101418);
        graphics.drawString(font, "0 V", left, y, TEXT, false);
        int barLeft = left + font.width("0 V") + 4;
        for (int i = 0; i < barWidth; i++) {
            graphics.fill(barLeft + i, y + 2, barLeft + i + 1, y + 6,
                    voltageColor(volts * i / (barWidth - 1), volts));
        }
        graphics.drawString(font, high, barLeft + barWidth + 4, y, TEXT, false);
    }

    private void drawPalette(GuiGraphics graphics, CanvasPainter painter) {
        List<ComponentKind> kinds = ComponentCatalog.all();
        int cell = cellHeight();
        double s = guiScale();
        for (int i = 0; i < kinds.size(); i++) {
            int x = 1 + i % 2 * CELL_WIDTH;
            int y = TOP + i / 2 * cell;
            boolean active = tool == Tool.PLACE && kinds.get(i).id().equals(placeKind);
            graphics.fill(x, y + 1, x + CELL_WIDTH - 1, y + cell, active ? 0xFF5A5130 : SHEET);
            if (active) {
                graphics.renderOutline(x, y + 1, CELL_WIDTH - 1, cell - 1, SELECTION);
            }
        }
        painter.draw(() -> {
            for (int i = 0; i < kinds.size(); i++) {
                String id = kinds.get(i).id();
                Part icon = kinds.get(i).create(
                        id.equals("input") ? "A" : id.equals("output") ? "Y" : "");
                SchematicEditor.Box box = SchematicEditor.bounds(icon);
                double step = Math.min((CELL_WIDTH - 3) * s / (box.maxX() - box.minX()),
                        (cell - 3) * s / (box.maxY() - box.minY()));
                step = Math.min(step, 6 * s);
                double centerX = (1 + i % 2 * CELL_WIDTH + (CELL_WIDTH - 1) / 2.0) * s;
                double centerY = (TOP + i / 2 * cell + (cell + 1) / 2.0) * s;
                painter.symbol(icon, centerX - (box.minX() + box.maxX()) / 2 * step,
                        centerY - (box.minY() + box.maxY()) / 2 * step, step, SYMBOL);
            }
        });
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
            return;
        }
        int count = editor.selectedParts().size() + editor.selectedWires().size();
        Component title = count > 0
                ? Component.translatable("screen.siliciumcraft.editor.selection", count)
                : Component.translatable("screen.siliciumcraft.editor.help");
        graphics.drawString(font, title, x, y, SELECTION, false);
        y += 14;
        for (FormattedCharSequence line : font.split(
                Component.translatable("screen.siliciumcraft.editor.help_text"), wrap)) {
            if (y + 9 > height - STATUS) {
                break;
            }
            graphics.drawString(font, line, x, y, DIM_TEXT, false);
            y += 10;
        }
    }

    private void drawScopeHeader(GuiGraphics graphics, Optional<PreviewSnapshot> photo) {
        int y = canvasBottom() + 4;
        graphics.drawCenteredString(font, ScopePanel.timeLabel(timeBase), PALETTE_WIDTH + 39, y + 1,
                TEXT);
        int x = PALETTE_WIDTH + 142;
        if (!editor.design().probes().isEmpty()) {
            graphics.drawString(font, Component.translatable("screen.siliciumcraft.scope.selected",
                    scope.selected() + 1), x, y + 1,
                    ScopePanel.CHANNEL_COLORS[scope.selected()], false);
        }
        double speed = photo.map(PreviewSnapshot::speed).orElse(0.0);
        if (speed > 0) {
            String factor = speed >= 0.95 ? "1" : "1/" + Math.round(1 / speed);
            Component text = Component.translatable("screen.siliciumcraft.scope.speed", factor);
            graphics.drawString(font, text, canvasRight() - 4 - font.width(text), y + 1, DIM_TEXT,
                    false);
        }
    }

    private void drawStatus(GuiGraphics graphics, List<ErcIssue> found) {
        Component text;
        int color;
        if (Util.getMillis() < messageUntilMs) {
            text = message;
            color = messageColor;
        } else if (!found.isEmpty()) {
            ErcIssue first = found.getFirst();
            text = found.size() == 1 ? InventionReportScreen.issueText(first)
                    : Component.translatable("screen.siliciumcraft.editor.more",
                            InventionReportScreen.issueText(first), found.size() - 1);
            color = first.code().severity() == ErcIssue.Severity.ERROR ? ERROR : WARNING;
        } else {
            text = Component.translatable("screen.siliciumcraft.editor.tool."
                    + tool.name().toLowerCase(Locale.ROOT));
            color = DIM_TEXT;
        }
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width - 8), 4,
                height - STATUS + 3, color, false);
    }
}
