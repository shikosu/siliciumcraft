package eu.teovidal.siliciumcraft.client.screen;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;

import org.lwjgl.glfw.GLFW;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.Viewport;
import eu.teovidal.siliciumcraft.client.screen.ToolbarLayout.Slot;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.board.PinoutEditor;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.SheetEditing;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Ce que les éditeurs de schéma ont en commun : la vue, la barre d'outils, les gestes de la souris et
 * du clavier, l'enregistrement, le brochage et la barre d'état. Chaque éditeur dessine sa feuille et ses
 * panneaux.
 *
 * @param <D> plan édité, <b>immuable</b>
 */
public abstract class SheetEditorScreen<D> extends Screen {

    // ---- Disposition, en pixels d'interface ------------------------------------------
    protected static final int TOP = 20;
    protected static final int STATUS = 13;
    protected static final int PROPERTIES_WIDTH = 112;

    // ---- Couleurs ---------------------------------------------------------------
    protected static final int PANEL = 0xFF23272F;
    protected static final int PANEL_EDGE = 0xFF3A414D;
    protected static final int SHEET = 0xFF14181E;
    protected static final int GRID = 0xFF333A46;
    protected static final int GRID_MAJOR = 0xFF59657A;
    protected static final int SYMBOL = 0xFFE8E8E8;
    protected static final int LABEL = 0xFF9FB0C4;
    protected static final int WIRE = 0xFF7FD08A;
    protected static final int SELECTION = 0xFFFFD54A;
    protected static final int HOVER = 0x8840E0FF;
    protected static final int GHOST = 0x99E8E8E8;
    protected static final int ERROR = 0xFFFF5A52;
    protected static final int WARNING = 0xFFFFA726;
    protected static final int TEXT = 0xFFE0E4EA;
    protected static final int DIM_TEXT = 0xFF9098A4;

    /** Distance à une broche en dessous de laquelle on la vise, en pas de grille. */
    protected static final double PIN_REACH = 0.45;
    /** Une boîte carrée, comme celle d'un AOP, l'est à cet arrondi près, en pas de grille. */
    private static final double ROUNDING = 1.0e-6;
    private static final long DOUBLE_CLICK_MS = 350;
    private static final long MESSAGE_MS = 4000;

    protected enum Tool { SELECT, PLACE, WIRE, PROBE }

    protected enum Drag { NONE, MOVE, RECT, PAN, WIRE }

    private final SheetEditing editing;
    private final BiConsumer<D, Pinout> onSave;
    protected final Viewport view = new Viewport();

    // ---- Interaction ------------------------------------------------------------
    protected Tool tool = Tool.SELECT;
    protected Orientation placeOrientation = Orientation.R0;
    protected GridPoint wireStart;
    /** Fil commencé sur une broche avec l'outil de sélection : on y revient une fois le fil posé. */
    private boolean quickWire;
    private boolean horizontalFirst = true;
    private boolean cornerForced;
    protected Drag drag = Drag.NONE;
    protected double pressX;
    protected double pressY;
    protected boolean dragged;
    /** Sélection prise au clavier : elle suit la souris jusqu'au clic suivant. */
    private boolean grabbed;
    /** Vrai pour déplacer la sélection sans ses fils (touche M). */
    protected boolean detached;
    private int lastClickedPart = -1;
    private long lastClickMs;
    private double lastMouseX;
    private double lastMouseY;

    // ---- Enregistrement -------------------------------------------------------------
    private D savedDesign;
    private D pendingSave;
    /** Brochage : celui que le joueur modifie, celui du plan enregistré et celui en cours d'envoi. */
    private Pinout chosenPinout;
    private Pinout savedPinout;
    private Pinout sentPinout;
    /** Broches changées de face par l'enregistrement en cours. */
    private List<String> movedPins = List.of();
    protected List<ErcIssue> serverIssues = List.of();
    private Component message = Component.empty();
    private int messageColor = TEXT;
    private long messageUntilMs;
    protected boolean closeConfirmed;

    // ---- Widgets --------------------------------------------------------------------
    private ToolbarLayout toolbar;
    protected EditBox nameBox;
    private Button selectButton;
    private Button wireButton;
    private Button undoButton;
    private Button redoButton;

    /**
     * @param pinout brochage du plan, vide s'il n'en a pas
     * @param onSave envoie le plan et son brochage au serveur, qui répond par {@link #showSaveResult}
     */
    protected SheetEditorScreen(Component title, SheetEditing editing, D design, Pinout pinout,
                                BiConsumer<D, Pinout> onSave) {
        super(title);
        this.editing = editing;
        this.onSave = onSave;
        this.savedDesign = design;
        this.chosenPinout = pinout;
        this.savedPinout = pinout;
    }

    // ---- Ce que chaque éditeur fournit -----------------------------------------

    protected abstract D design();

    /** @return les entrées et sorties de ce plan, à placer sur les faces de sa carte */
    protected abstract List<BoardPort> ports(D design);

    /** À appeler après toute action : met à jour ce qui dépend du plan. */
    protected abstract void refresh();

    protected abstract int paletteWidth();

    protected abstract int canvasBottom();

    protected abstract boolean isPin(GridPoint point);

    protected abstract List<WireSegment> wires();

    /** Pose l'élément choisi dans la palette. @return {@code false} si une limite l'interdit */
    protected abstract boolean placeAt(GridPoint point);

    /** @return {@code true} si le double clic a fait quelque chose */
    protected abstract boolean doubleClickPart(int index);

    /** Clic gauche hors de la feuille et des boutons. */
    protected abstract void clickPanel(double mouseX, double mouseY);

    /** Applique les saisies en cours. */
    protected abstract void commitFields();

    private void undo() {
        editing.undo();
        historyMoved();
    }

    private void redo() {
        editing.redo();
        historyMoved();
    }

    /** Le joueur vient d'annuler ou de refaire. */
    protected void historyMoved() {
    }

    /** Oublie les saisies en cours (Échap). */
    protected abstract void revertFields();

    /** @return un avertissement permanent pour la barre d'état, ou {@code null} */
    protected Component statusWarning() {
        return null;
    }

    protected Component issueText(ErcIssue issue) {
        return InventionReportScreen.issueText(issue);
    }

    /** @return {@code true} si M et G prennent la sélection */
    protected boolean supportsGrab() {
        return false;
    }

    /** Déplace la sélection d'un pas donné. */
    protected boolean applyMove(int dx, int dy) {
        return editing.move(dx, dy);
    }

    /** Prend la sélection : elle suit la souris, sans bouton enfoncé. */
    private void grab(boolean withoutWires) {
        if (tool != Tool.SELECT || !editing.hasSelection() || drag != Drag.NONE) {
            return;
        }
        detached = withoutWires;
        grabbed = true;
        drag = Drag.MOVE;
        dragged = true;
        pressX = lastMouseX;
        pressY = lastMouseY;
    }

    /** Repose la sélection prise au clavier, là où elle est ou là où elle était. */
    private void release(boolean keep, double mouseX, double mouseY) {
        GridPoint delta = moveDelta(mouseX, mouseY);
        grabbed = false;
        drag = Drag.NONE;
        if (keep && (delta.x() != 0 || delta.y() != 0) && !applyMove(delta.x(), delta.y())) {
            refused("limit");
        }
        detached = false;
        refresh();
    }

    protected void clickProbe(GridPoint point) {
    }

    /** @return {@code true} si Échap a fait remonter d'un niveau au lieu de fermer */
    protected boolean leaveLevel() {
        return false;
    }

    // ---- Enregistrement ----------------------------------------------------------

    /** Réponse du serveur à un enregistrement. */
    public void showSaveResult(boolean saved, List<ErcIssue> found) {
        serverIssues = List.copyOf(found);
        if (saved) {
            if (pendingSave != null) {
                savedDesign = pendingSave;
                savedPinout = sentPinout;
            }
            if (movedPins.isEmpty()) {
                say(Component.translatable("screen.siliciumcraft.editor.saved"), WIRE);
            } else {
                sayMovedPins(movedPins);
            }
        } else {
            say(Component.translatable("screen.siliciumcraft.editor.refused"), ERROR);
        }
        pendingSave = null;
    }

    protected void save() {
        commitFields();
        pendingSave = design();
        closeConfirmed = false;
        say(Component.translatable("screen.siliciumcraft.editor.saving"), TEXT);
        // Seuls les ports du plan partent : un port supprimé ou renommé n'alourdit pas le paquet.
        sentPinout = wantedPinout().complete(ports(pendingSave)).orElse(Pinout.EMPTY);
        movedPins = wantedPinout().changedFaces(sentPinout);
        onSave.accept(pendingSave, sentPinout);
    }

    protected void say(Component text, int color) {
        message = text;
        messageColor = color;
        messageUntilMs = Util.getMillis() + MESSAGE_MS;
    }

    protected void refused(String key) {
        say(Component.translatable("screen.siliciumcraft.editor." + key), WARNING);
    }

    /** @return {@code true} si quelque chose reste à enregistrer */
    protected boolean unsaved() {
        if (!design().equals(savedDesign)) {
            return true;
        }
        List<BoardPort> ports = ports(design());
        return !wantedPinout().complete(ports).equals(savedPinout.complete(ports));
    }

    // ---- Brochage --------------------------------------------------------------------

    /** Ce qu'on essaie de garder : les places enregistrées, puis celles que le joueur a changées depuis. */
    private Pinout wantedPinout() {
        return savedPinout.overlaid(chosenPinout);
    }

    /** Prévient si le plan, tel qu'il est, envoie une broche déjà placée sur une autre face. */
    protected void warnMovedPins() {
        Pinout wanted = wantedPinout();
        wanted.complete(ports(design())).map(wanted::changedFaces).filter(moved -> !moved.isEmpty())
                .ifPresent(this::sayMovedPins);
    }

    private void sayMovedPins(List<String> names) {
        say(Component.translatable("screen.siliciumcraft.editor.pins_moved", String.join(", ", names)), WARNING);
    }

    /** Ajoute le bouton « Broches ». */
    protected void addPinoutButton() {
        button(Slot.PINOUT, Component.translatable(toolbar.isCompact() ? "screen.siliciumcraft.pinout.button_short"
                : "screen.siliciumcraft.pinout.button"), "screen.siliciumcraft.pinout.button_tip", this::openPinout);
    }

    private void openPinout() {
        Optional<PinoutEditor> pinout = PinoutEditor.of(wantedPinout(), ports(design()));
        if (pinout.isEmpty()) {
            say(Component.translatable("screen.siliciumcraft.pinout.too_many"), ERROR);
            return;
        }
        minecraft.setScreen(new PinoutScreen(this, pinout.get(), changed -> {
            chosenPinout = changed;
            closeConfirmed = false;
        }));
    }

    // ---- Barre d'outils -----------------------------------------------------------

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Commence la barre d'outils par le champ du nom. */
    protected void addNameBox(ToolbarLayout layout, int maxLength, String value) {
        toolbar = layout;
        ToolbarLayout.Place place = layout.at(Slot.NAME);
        nameBox = new EditBox(font, place.left(), 3, place.width(), 14,
                Component.translatable("screen.siliciumcraft.editor.name"));
        nameBox.setMaxLength(maxLength);
        // L'invite n'est pas coupée au bord du champ.
        nameBox.setHint(Component.translatable(layout.isCompact() ? "screen.siliciumcraft.editor.name_short"
                : "screen.siliciumcraft.editor.name"));
        showName(value);
        addRenderableWidget(nameBox);
    }

    /** Écrit le nom dans son champ ; s'il est trop long, c'est son début qu'on voit. */
    protected void showName(String name) {
        nameBox.setValue(name);
        nameBox.moveCursorToStart(false);
    }

    /** Ajoute un bouton à sa place dans la barre d'outils. */
    protected Button button(Slot slot, Component label, String tooltipKey, Runnable action) {
        ToolbarLayout.Place place = toolbar.at(slot);
        return addRenderableWidget(Button.builder(label, pressed -> {
            action.run();
            refresh();
        }).bounds(place.left(), 2, place.width(), 16).tooltip(Tooltip.create(Component.translatable(tooltipKey)))
                .build());
    }

    /** Ajoute « Sél. » et « Fil ». */
    protected void addToolButtons() {
        selectButton = button(Slot.SELECT, Component.translatable("screen.siliciumcraft.editor.select"),
                "screen.siliciumcraft.editor.tip.select", () -> setTool(Tool.SELECT));
        wireButton = button(Slot.WIRE, Component.translatable("screen.siliciumcraft.editor.wire"),
                "screen.siliciumcraft.editor.tip.wire", () -> setTool(Tool.WIRE));
    }

    /** Ajoute annuler, refaire et « Enregistrer ». */
    protected void addHistoryButtons() {
        undoButton = button(Slot.UNDO, Component.literal("↶"), "screen.siliciumcraft.editor.tip.undo",
                this::undo);
        redoButton = button(Slot.REDO, Component.literal("↷"), "screen.siliciumcraft.editor.tip.redo",
                this::redo);
        button(Slot.SAVE, Component.translatable(toolbar.isCompact() ? "screen.siliciumcraft.editor.save_short"
                : "screen.siliciumcraft.editor.save"), "screen.siliciumcraft.editor.tip.save", this::save);
    }

    protected void updateHistoryButtons() {
        undoButton.active = editing.canUndo();
        redoButton.active = editing.canRedo();
    }

    /** @return le bouton de l'outil actif, à souligner ; {@code null} s'il n'y en a pas */
    protected Button activeToolButton() {
        return switch (tool) {
            case SELECT -> selectButton;
            case WIRE -> wireButton;
            case PLACE, PROBE -> null;
        };
    }

    protected void setTool(Tool next) {
        tool = next;
        wireStart = null;
        quickWire = false;
        if (next != Tool.SELECT) {
            editing.clearSelection();
        }
    }

    // ---- Vue ------------------------------------------------------------------------

    protected double guiScale() {
        return minecraft.getWindow().getGuiScale();
    }

    protected int canvasRight() {
        return width - PROPERTIES_WIDTH;
    }

    protected boolean inCanvas(double x, double y) {
        return x >= paletteWidth() && x < canvasRight() && y >= TOP && y < canvasBottom();
    }

    /** @return hauteur de la légende posée sur le haut de la feuille : le cadrage la laisse libre */
    protected int legendHeight() {
        return 0;
    }

    /** @return hauteur des boutons posés sur le bas de la feuille : le cadrage la laisse libre */
    protected int footerHeight() {
        return 0;
    }

    /** Cadre le dessin ; une feuille vide est cadrée autour de l'origine. */
    protected void frame(List<SheetGeometry.Box> boxes) {
        double minX = -10;
        double minY = -6;
        double maxX = 10;
        double maxY = 6;
        if (!boxes.isEmpty()) {
            minX = minY = Double.MAX_VALUE;
            maxX = maxY = -Double.MAX_VALUE;
            for (SheetGeometry.Box box : boxes) {
                minX = Math.min(minX, box.minX());
                minY = Math.min(minY, box.minY());
                maxX = Math.max(maxX, box.maxX());
                maxY = Math.max(maxY, box.maxY());
            }
        }
        double s = guiScale();
        int top = TOP + legendHeight();
        view.fit(minX, minY, maxX, maxY, paletteWidth() * s, top * s,
                (canvasRight() - paletteWidth()) * s, (canvasBottom() - footerHeight() - top) * s, (int) (8 * s));
    }

    protected double gridX(double mouseX) {
        return view.gridX(mouseX * guiScale());
    }

    protected double gridY(double mouseY) {
        return view.gridY(mouseY * guiScale());
    }

    protected static GridPoint snap(double x, double y) {
        return new GridPoint((int) Math.round(x), (int) Math.round(y));
    }

    // ---- Souris -----------------------------------------------------------------------

    private boolean isConnectionPoint(GridPoint point) {
        return isPin(point) || wires().stream().anyMatch(wire -> wire.contains(point));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        closeConfirmed = false;
        if (grabbed) {
            release(button == 0, mouseX, mouseY);
            return true;
        }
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
        } else if (button == 0) {
            clickPanel(mouseX, mouseY);
        }
        refresh();
        return true;
    }

    private void clickSheet(double x, double y) {
        GridPoint point = snap(x, y);
        switch (tool) {
            case PLACE -> {
                if (!placeAt(point)) {
                    refused("limit");
                }
                editing.clearSelection();
            }
            case PROBE -> clickProbe(point);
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
            editing.clearSelection();
            tool = Tool.WIRE;
            quickWire = true;
            startWire(point);
            drag = Drag.WIRE;
            return;
        }
        OptionalInt part = editing.partAt(x, y);
        if (part.isPresent()) {
            int index = part.getAsInt();
            boolean twice = index == lastClickedPart
                    && Util.getMillis() - lastClickMs < DOUBLE_CLICK_MS;
            lastClickedPart = index;
            lastClickMs = Util.getMillis();
            if (hasShiftDown()) {
                editing.togglePartSelection(index);
                return;
            }
            if (!editing.selectedParts().contains(index)) {
                editing.selectPart(index);
            }
            if (twice && doubleClickPart(index)) {
                lastClickedPart = -1;
                return;
            }
            drag = Drag.MOVE;
            return;
        }
        OptionalInt wire = editing.wireAt(x, y);
        if (wire.isPresent()) {
            if (!editing.selectedWires().contains(wire.getAsInt())) {
                editing.selectWire(wire.getAsInt());
            }
            drag = Drag.MOVE;
            return;
        }
        editing.clearSelection();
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
        if (!editing.addWire(wireStart, point, corner(point))) {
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
        if (grabbed) {
            return true;
        }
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
        if (grabbed) {
            return true;
        }
        Drag finished = drag;
        drag = Drag.NONE;
        switch (finished) {
            case MOVE -> {
                GridPoint delta = moveDelta(mouseX, mouseY);
                if (dragged && (delta.x() != 0 || delta.y() != 0)
                        && !applyMove(delta.x(), delta.y())) {
                    refused("limit");
                }
            }
            case RECT -> {
                if (dragged) {
                    editing.selectRect(gridX(pressX), gridY(pressY), gridX(mouseX), gridY(mouseY));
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

    /** @return le point de grille sous la souris, ou le centre de la feuille si elle est ailleurs */
    protected GridPoint pasteTarget() {
        boolean inside = inCanvas(lastMouseX, lastMouseY);
        double x = inside ? lastMouseX : (paletteWidth() + canvasRight()) / 2.0;
        double y = inside ? lastMouseY : (TOP + canvasBottom()) / 2.0;
        return snap(gridX(x), gridY(y));
    }

    protected GridPoint moveDelta(double mouseX, double mouseY) {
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
        if (grabbed) { // tant que la sélection est en main, seul Échap agit sur le clavier
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                release(false, lastMouseX, lastMouseY);
            }
            return true;
        }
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
                revertFields();
                refresh();
            } else {
                super.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            escape();
        } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            editing.delete();
        } else if (letter == 'z') {
            undo();
        } else if (letter == 'y') {
            redo();
        } else if (letter == 'd') {
            editing.duplicate();
        } else {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        refresh();
        return true;
    }

    /** Lettre gravée sur la touche : les codes GLFW, eux, suivent la disposition américaine. */
    protected static char layoutLetter(int keyCode, int scanCode) {
        String name = GLFW.glfwGetKeyName(keyCode, scanCode);
        if (name != null && name.length() == 1) {
            return Character.toLowerCase(name.charAt(0));
        }
        return keyCode >= GLFW.GLFW_KEY_A && keyCode <= GLFW.GLFW_KEY_Z
                ? (char) ('a' + keyCode - GLFW.GLFW_KEY_A) : 0;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (grabbed) {
            return true;
        }
        if (getFocused() instanceof EditBox) {
            return super.charTyped(codePoint, modifiers);
        }
        if (!typed(Character.toLowerCase(codePoint))) {
            return false;
        }
        refresh();
        return true;
    }

    /** Raccourci d'une lettre. @return {@code false} s'il n'y en a pas pour elle */
    protected boolean typed(char letter) {
        boolean placing = tool == Tool.PLACE;
        switch (letter) {
            case 'r' -> {
                if (placing) {
                    placeOrientation = placeOrientation.rotated();
                } else {
                    editing.rotate();
                }
            }
            case 'f' -> {
                if (placing) {
                    placeOrientation = placeOrientation.flipped();
                } else if (wireStart != null) {
                    horizontalFirst = !corner(snap(gridX(lastMouseX), gridY(lastMouseY)));
                    cornerForced = true;
                } else {
                    editing.flip();
                }
            }
            case 'w' -> setTool(Tool.WIRE);
            case 'm', 'g' -> {
                if (!supportsGrab()) {
                    return false;
                }
                grab(letter == 'm');
            }
            default -> {
                return false;
            }
        }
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
        } else if (editing.hasSelection()) {
            editing.clearSelection();
        } else if (leaveLevel()) {
            return;
        } else if (unsaved() && !closeConfirmed) {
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
        int palette = paletteWidth();
        graphics.fill(0, 0, width, height, PANEL);
        graphics.fill(palette, TOP, canvasRight(), canvasBottom(), SHEET);
        graphics.fill(0, TOP - 1, width, TOP, PANEL_EDGE);
        graphics.fill(palette - 1, TOP, palette, height - STATUS, PANEL_EDGE);
        graphics.fill(canvasRight(), TOP, canvasRight() + 1, height - STATUS, PANEL_EDGE);
        graphics.fill(palette, canvasBottom(), canvasRight(), canvasBottom() + 1, PANEL_EDGE);
        graphics.fill(0, height - STATUS, width, height - STATUS + 1, PANEL_EDGE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    protected void drawToolMarker(GuiGraphics graphics) {
        Button active = activeToolButton();
        if (active != null) {
            graphics.fill(active.getX() + 1, 17, active.getX() + active.getWidth() - 1, 19, SELECTION);
        }
    }

    protected void drawGrid(CanvasPainter painter) {
        double s = guiScale();
        painter.grid(view, paletteWidth() * s, TOP * s, canvasRight() * s, canvasBottom() * s,
                GRID, GRID_MAJOR);
    }

    protected void wire(CanvasPainter painter, WireSegment wire, double width, int color) {
        painter.line(view.screenX(wire.x1()), view.screenY(wire.y1()),
                view.screenX(wire.x2()), view.screenY(wire.y2()), width, color);
    }

    /** Point de jonction (3 branches ou plus) ou bout libre (1 branche). */
    protected void drawEnd(CanvasPainter painter, GridPoint point, int branches, int junctionColor) {
        int thick = CanvasPainter.stroke(view.step());
        double px = view.screenX(point.x());
        double py = view.screenY(point.y());
        if (branches >= 3) {
            painter.disc(px, py, thick * 2.2, junctionColor);
        } else if (branches == 1) {
            double r = thick * 2;
            painter.frame(px - r, py - r, px + r, py + r, Math.max(1, thick / 2.0), WARNING);
        }
    }

    /** Repère et valeur, au-dessus d'un composant couché ou carré, à droite d'un composant debout. */
    protected void label(CanvasPainter painter, SheetGeometry.Box box, String ref, String value,
                         int color) {
        double step = view.step();
        int scale = step < 12 ? 1 : (int) Math.max(1, Math.round(guiScale() * step / 24));
        if (box.maxX() - box.minX() >= box.maxY() - box.minY() - ROUNDING) {
            painter.text((ref + " " + value).strip(),
                    view.screenX((box.minX() + box.maxX()) / 2),
                    view.screenY(box.minY()) - font.lineHeight * scale / 2.0, scale, color);
        } else {
            double left = view.screenX(box.maxX()) + 2 * scale;
            double middle = view.screenY((box.minY() + box.maxY()) / 2);
            painter.textAt(ref, left, middle - (value.isEmpty() ? 4 : font.lineHeight) * scale, scale,
                    color);
            if (!value.isEmpty()) {
                painter.textAt(value, left, middle + scale, scale, color);
            }
        }
    }

    /** Ce qui n'est pas encore posé : curseur, fil en cours, rectangle de sélection. */
    protected void drawGesture(CanvasPainter painter, int mouseX, int mouseY, GridPoint cursor,
                               boolean over) {
        double s = guiScale();
        int thick = CanvasPainter.stroke(view.step());
        if ((tool == Tool.WIRE || tool == Tool.PROBE) && over) {
            double r = thick * 2.5;
            painter.frame(view.screenX(cursor.x()) - r, view.screenY(cursor.y()) - r,
                    view.screenX(cursor.x()) + r, view.screenY(cursor.y()) + r, thick, SELECTION);
        }
        if (wireStart != null && over) {
            SheetGeometry.route(wireStart, cursor, corner(cursor))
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

    /** Pastille « ! » sur un défaut. */
    protected void drawErrorMarker(CanvasPainter painter, GridPoint at) {
        double s = guiScale();
        double step = view.step();
        double px = view.screenX(at.x()) - step * 0.7;
        double py = view.screenY(at.y()) - step * 0.7;
        painter.disc(px, py, Math.max(5 * s, step * 0.45), ERROR);
        painter.text("!", px + s / 2, py, (int) s, 0xFFFFFFFF);
    }

    /** Titre et raccourcis, quand rien n'est sélectionné, ou nombre d'éléments sélectionnés. */
    protected void drawHelp(GuiGraphics graphics, int y, String helpKey) {
        int x = canvasRight() + 4;
        int count = editing.selectedParts().size() + editing.selectedWires().size();
        Component title = count > 0
                ? Component.translatable("screen.siliciumcraft.editor.selection", count)
                : Component.translatable("screen.siliciumcraft.editor.help");
        graphics.drawString(font, title, x, y, SELECTION, false);
        y += 14;
        for (var line : font.split(Component.translatable(helpKey), PROPERTIES_WIDTH - 8)) {
            if (y + 9 > height - STATUS) {
                break;
            }
            graphics.drawString(font, line, x, y, DIM_TEXT, false);
            y += 10;
        }
    }

    protected void drawStatus(GuiGraphics graphics, List<ErcIssue> found) {
        Component text;
        int color;
        if (Util.getMillis() < messageUntilMs) {
            text = message;
            color = messageColor;
        } else if (!found.isEmpty()) {
            ErcIssue first = found.getFirst();
            text = found.size() == 1 ? issueText(first)
                    : Component.translatable("screen.siliciumcraft.editor.more", issueText(first),
                            found.size() - 1);
            color = first.code().severity() == ErcIssue.Severity.ERROR ? ERROR : WARNING;
        } else if (statusWarning() != null) {
            text = statusWarning();
            color = WARNING;
        } else {
            text = Component.translatable("screen.siliciumcraft.editor.tool."
                    + tool.name().toLowerCase(Locale.ROOT));
            color = DIM_TEXT;
        }
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width - 8), 4,
                height - STATUS + 3, color, false);
    }
}
