package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.board.PinoutEditor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Brochage d'une carte : les faces dépliées, une ligne de 32 conducteurs par face, avec la liste des
 * ports à gauche. Chaque face a deux voies, les entrées au-dessus et les sorties en dessous. L'écran
 * ne fait que dessiner et transmettre : les règles sont dans {@link PinoutEditor}.
 */
public class PinoutScreen extends Screen {

    /** Ordre des lignes, du fond vers le joueur ; l'arrière (alimentation) les précède. */
    private static final BoardFace[] ROWS = {
            BoardFace.LEFT, BoardFace.TOP, BoardFace.RIGHT, BoardFace.FRONT, BoardFace.BOTTOM};

    // ---- Disposition, en pixels d'interface (pensée pour 427 × 240) ------------------
    private static final int LIST_WIDTH = 84;
    private static final int LIST_TOP = 16;
    private static final int LIST_ROW = 11;
    private static final int LABEL_X = LIST_WIDTH + 2;
    private static final int LABEL_WIDTH = 51;
    private static final int RULER_Y = 15;
    private static final int ROWS_Y = 33;
    private static final int ROW_GAP = 3;
    private static final int BACK_HEIGHT = 12;
    private static final int MAP_CELL = 11;

    // ---- Couleurs ---------------------------------------------------------------
    private static final int PANEL = 0xFF23272F;
    private static final int EDGE = 0xFF3A414D;
    private static final int CELL = 0xFF14181E;
    private static final int CELL_ZERO = 0xFF4A4320;
    private static final int ZERO = 0xFFFFD54A;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int INK = 0xFF101418;
    private static final int VALID = 0xFF7FD08A;
    private static final int ERROR = 0xFFFF5A52;
    private static final int BACK = 0xFF35302E;

    private final Screen parent;
    private final PinoutEditor editor;
    private final Consumer<Pinout> onChange;

    private int scroll;
    private int cell;
    private int lane;
    private int gridX;
    private boolean refused;

    // ---- Glisser-déposer -----------------------------------------------------------
    /** Bit du port choisi que la souris tient ; -1 quand elle ne tient rien. */
    private int grabbedBit = -1;
    private double pressX;
    private double pressY;
    private boolean dragged;

    /** Conducteur sous la souris, et la voie visée. */
    private record Cell(BoardFace face, int rank, boolean input) {
    }

    /**
     * @param parent   l'éditeur à retrouver à la fermeture
     * @param onChange reçoit le brochage à chaque modification
     */
    PinoutScreen(Screen parent, PinoutEditor editor, Consumer<Pinout> onChange) {
        super(Component.translatable("screen.siliciumcraft.pinout.title"));
        this.parent = parent;
        this.editor = editor;
        this.onChange = onChange;
    }

    public Screen parent() {
        return parent;
    }

    @Override
    protected void init() {
        cell = Math.clamp((width - LABEL_X - LABEL_WIDTH - 2) / PinSlot.CONDUCTORS, 4, 14);
        lane = Math.clamp((height - 130) / (2 * ROWS.length), 9, 14);
        gridX = LABEL_X + LABEL_WIDTH;
        grabbedBit = -1;
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.pinout.auto"), b -> {
            editor.automatic();
            refused = false;
            onChange.accept(editor.pinout());
            setFocused(null);
        }).bounds(width - 144, height - 19, 76, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.pinout.done"),
                b -> onClose()).bounds(width - 64, height - 19, 60, 16).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Géométrie ----------------------------------------------------------------

    private int rowY(int row) {
        return ROWS_Y + row * (2 * lane + ROW_GAP);
    }

    private int backY() {
        return rowY(ROWS.length);
    }

    private Cell cellAt(double mouseX, double mouseY) {
        int rank = Mth.floor((mouseX - gridX) / cell);
        if (rank < 0 || rank >= PinSlot.CONDUCTORS) {
            return null;
        }
        for (int row = 0; row < ROWS.length; row++) {
            double y = mouseY - rowY(row);
            if (y >= 0 && y < 2 * lane) {
                return new Cell(ROWS[row], rank, y < lane);
            }
        }
        return null;
    }

    private int listRows() {
        return (height - 76 - LIST_TOP) / LIST_ROW;
    }

    private BoardPort listPortAt(double mouseX, double mouseY) {
        if (mouseX < 0 || mouseX >= LIST_WIDTH || mouseY < LIST_TOP
                || mouseY >= LIST_TOP + listRows() * LIST_ROW) {
            return null;
        }
        int index = scroll + (int) ((mouseY - LIST_TOP) / LIST_ROW);
        return index < editor.ports().size() ? editor.ports().get(index) : null;
    }

    /** Une teinte par port, bien séparée de ses voisines (nombre d'or). */
    private int color(BoardPort port) {
        float hue = (0.55f + editor.ports().indexOf(port) * 0.618034f) % 1.0f;
        return 0xFF000000 | Mth.hsvToRgb(hue, 0.55f, 0.95f);
    }

    // ---- Souris et clavier ---------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        refused = false;
        BoardPort listed = listPortAt(mouseX, mouseY);
        if (listed != null) {
            editor.select(listed);
            return true;
        }
        Cell at = cellAt(mouseX, mouseY);
        if (at == null) {
            return false;
        }
        Optional<BoardPort> under = editor.portAt(at.face(), at.rank(), at.input());
        if (under.isPresent()) { // on prend le port en main
            editor.select(under.get());
            grabbedBit = at.rank() - editor.slot(under.get()).firstRank();
            pressX = mouseX;
            pressY = mouseY;
            dragged = false;
        } else {
            editor.selected().ifPresent(port -> move(port, at.face(), at.rank()));
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (grabbedBit < 0) {
            return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        dragged |= Math.hypot(mouseX - pressX, mouseY - pressY) > 3;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (grabbedBit < 0 || button != 0) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        int bit = grabbedBit;
        grabbedBit = -1;
        Cell at = cellAt(mouseX, mouseY);
        if (dragged && at != null) {
            editor.selected().ifPresent(port -> move(port, at.face(), at.rank() - bit));
        }
        return true;
    }

    private void move(BoardPort port, BoardFace face, int firstRank) {
        refused = !editor.move(port, face, firstRank);
        if (!refused) {
            onChange.accept(editor.pinout());
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < LIST_WIDTH) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, editor.ports().size() - listRows()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---- Dessin ---------------------------------------------------------------------

    /** Fond uni, comme les éditeurs. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, PANEL);
        graphics.fill(LIST_WIDTH, LIST_TOP - 2, LIST_WIDTH + 1, height - 22, EDGE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        scroll = Math.clamp(scroll, 0, Math.max(0, editor.ports().size() - listRows()));
        Cell hovered = cellAt(mouseX, mouseY);

        CanvasPainter painter = new CanvasPainter(graphics, font, minecraft.getWindow().getGuiScale());
        painter.draw(() -> {
            drawCells(painter);
            drawMap(painter, hovered);
        });
        drawBands(graphics);
        drawTarget(painter, hovered);
        drawList(graphics);
        drawTexts(graphics);

        if (hovered != null && !dragged(hovered)) {
            List<Component> tip = tooltip(hovered);
            if (!tip.isEmpty()) {
                graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
            }
        }
    }

    private boolean dragged(Cell hovered) {
        return hovered != null && grabbedBit >= 0 && dragged;
    }

    /** Rectangle en pixels d'interface, à dessiner dans {@link CanvasPainter#draw}. */
    private void rect(CanvasPainter painter, double x0, double y0, double x1, double y1, int color) {
        double s = minecraft.getWindow().getGuiScale();
        painter.rect(x0 * s, y0 * s, x1 * s, y1 * s, color);
    }

    /** Les conducteurs vides, le rang 0 en jaune, et l'arrière barré. */
    private void drawCells(CanvasPainter painter) {
        for (int row = 0; row < ROWS.length; row++) {
            int y = rowY(row);
            for (int rank = 0; rank < PinSlot.CONDUCTORS; rank++) {
                int x = gridX + rank * cell;
                int fill = rank == 0 ? CELL_ZERO : CELL;
                rect(painter, x, y, x + cell - 1, y + lane - 0.5, fill);
                rect(painter, x, y + lane + 0.5, x + cell - 1, y + 2 * lane, fill);
            }
            // Repère tous les huit rangs.
            for (int rank = 8; rank < PinSlot.CONDUCTORS; rank += 8) {
                rect(painter, gridX + rank * cell - 1, y, gridX + rank * cell, y + 2 * lane, DIM_TEXT);
            }
        }
        rect(painter, gridX, backY(), gridX + PinSlot.CONDUCTORS * cell - 1, backY() + BACK_HEIGHT, BACK);
        int bottom = backY() - ROW_GAP;
        rect(painter, gridX - 1, ROWS_Y - 1, gridX, bottom + 1, ZERO);
        rect(painter, gridX + cell - 1, ROWS_Y - 1, gridX + cell, bottom + 1, ZERO);
    }

    /** Les ports sur leurs conducteurs, leur nom, et les hachures des broches bidirectionnelles. */
    private void drawBands(GuiGraphics graphics) {
        CanvasPainter painter = new CanvasPainter(graphics, font, minecraft.getWindow().getGuiScale());
        double s = minecraft.getWindow().getGuiScale();
        BoardPort selected = editor.selected().orElse(null);
        painter.draw(() -> {
            for (BoardPort port : editor.ports()) {
                PinSlot slot = editor.slot(port);
                int x0 = gridX + slot.firstRank() * cell;
                int x1 = x0 + port.width() * cell - 1;
                int y0 = laneY(slot.face(), port.input());
                int y1 = y0 + lane;
                rect(painter, x0, y0, x1, y1 - 0.5, color(port));
                for (int bit = 0; bit < port.width(); bit++) {
                    int x = x0 + bit * cell;
                    if (bit > 0) {
                        rect(painter, x - 1, y1 - 3, x, y1 - 0.5, 0x80101418);
                    }
                    if (editor.isBidirectional(slot.face(), slot.firstRank() + bit)) {
                        for (int d = 2; d < cell + lane - 2; d += 4) {
                            // Diagonale « / » coupée aux bords du conducteur.
                            double from = Math.max(0, d - lane + 1);
                            double to = Math.min(cell - 1, d);
                            painter.line((x + from) * s, (y0 + d - from) * s, (x + to) * s,
                                    (y0 + d - to) * s, s * 0.8, 0xC0101418);
                        }
                    }
                }
                if (port == selected) {
                    painter.frame((x0 - 1) * s, (y0 - 1) * s, (x1 + 1) * s, y1 * s, s, 0xFFFFFFFF);
                }
            }
        });
        for (BoardPort port : editor.ports()) {
            PinSlot slot = editor.slot(port);
            int room = port.width() * cell - 1;
            String text = port.name() + " [" + port.width() + "]";
            if (port.width() == 1 || font.width(text) > room - 4) {
                text = port.name();
            }
            if (font.width(text) <= room) {
                int x = gridX + slot.firstRank() * cell + (room - font.width(text) + 1) / 2;
                int y = laneY(slot.face(), port.input()) + (lane - 8) / 2;
                // Fond uni sous le nom : les hachures le rendraient illisible.
                graphics.fill(x - 1, y, x + font.width(text), y + 8, color(port));
                graphics.drawString(font, text, x, y, INK, false);
            }
        }
    }

    private int laneY(BoardFace face, boolean input) {
        for (int row = 0; row < ROWS.length; row++) {
            if (ROWS[row] == face) {
                return rowY(row) + (input ? 0 : lane);
            }
        }
        throw new IllegalStateException("Face sans ligne : " + face);
    }

    /** Où irait le port choisi : en vert si c'est permis, en rouge sinon. */
    private void drawTarget(CanvasPainter painter, Cell hovered) {
        BoardPort port = editor.selected().orElse(null);
        if (port == null || hovered == null || grabbedBit >= 0 && !dragged
                || grabbedBit < 0 && editor.portAt(hovered.face(), hovered.rank(), hovered.input()).isPresent()) {
            return;
        }
        int first = hovered.rank() - Math.max(0, grabbedBit);
        boolean valid = editor.canPlace(port, hovered.face(), first);
        int from = Math.max(0, first);
        int to = Math.min(PinSlot.CONDUCTORS, first + port.width());
        double s = minecraft.getWindow().getGuiScale();
        double x0 = gridX + from * cell;
        double x1 = gridX + to * cell - 1;
        double y0 = laneY(hovered.face(), port.input());
        painter.draw(() -> {
            rect(painter, x0, y0, x1, y0 + lane, valid ? 0x607FD08A : 0x90FF5A52);
            painter.frame(x0 * s, y0 * s, x1 * s, (y0 + lane) * s, s, valid ? VALID : ERROR);
        });
    }

    private void drawList(GuiGraphics graphics) {
        List<BoardPort> ports = editor.ports();
        if (ports.isEmpty()) {
            graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.no_ports"), 4,
                    LIST_TOP + 2, DIM_TEXT, false);
            return;
        }
        for (int i = 0; i < Math.min(listRows(), ports.size() - scroll); i++) {
            BoardPort port = ports.get(scroll + i);
            int y = LIST_TOP + i * LIST_ROW;
            if (editor.selected().orElse(null) == port) {
                graphics.fill(1, y, LIST_WIDTH - 3, y + LIST_ROW, 0xFF5A5130);
            }
            graphics.fill(3, y + 2, 9, y + 9, color(port));
            graphics.drawString(font, direction(port.input()), 12, y + 2, DIM_TEXT, false);
            String width = port.width() > 1 ? "[" + port.width() + "]" : "";
            graphics.drawString(font,
                    font.plainSubstrByWidth(port.name(), LIST_WIDTH - 24 - font.width(width)), 21, y + 2,
                    TEXT, false);
            graphics.drawString(font, width, LIST_WIDTH - 3 - font.width(width), y + 2, DIM_TEXT, false);
        }
        if (ports.size() > listRows()) { // barre de défilement
            int track = listRows() * LIST_ROW;
            int from = LIST_TOP + track * scroll / ports.size();
            graphics.fill(LIST_WIDTH - 2, from, LIST_WIDTH - 1, from + track * listRows() / ports.size(),
                    DIM_TEXT);
        }
    }

    /** La carte vue de dessus, dépliée en croix : la face visée ou choisie y est allumée. */
    private void drawMap(CanvasPainter painter, Cell hovered) {
        BoardFace lit = hovered != null ? hovered.face()
                : editor.selected().map(port -> editor.slot(port).face()).orElse(null);
        int x = (LIST_WIDTH - 4 * MAP_CELL - 3) / 2;
        int y = height - 22 - 3 * MAP_CELL;
        mapSquare(painter, x + MAP_CELL, y, BACK);
        mapSquare(painter, x, y + MAP_CELL, lit == BoardFace.LEFT ? ZERO : EDGE);
        mapSquare(painter, x + MAP_CELL, y + MAP_CELL, lit == BoardFace.TOP ? ZERO : DIM_TEXT);
        mapSquare(painter, x + 2 * MAP_CELL, y + MAP_CELL, lit == BoardFace.RIGHT ? ZERO : EDGE);
        mapSquare(painter, x + MAP_CELL, y + 2 * MAP_CELL, lit == BoardFace.FRONT ? ZERO : EDGE);
        mapSquare(painter, x + 3 * MAP_CELL + 3, y + MAP_CELL, lit == BoardFace.BOTTOM ? ZERO : EDGE);
    }

    private void mapSquare(CanvasPainter painter, int x, int y, int color) {
        rect(painter, x, y, x + MAP_CELL - 1, y + MAP_CELL - 1, color);
    }

    private void drawTexts(GuiGraphics graphics) {
        graphics.drawString(font, title, 4, 4, ZERO, false);
        int saveX = width - 4 - font.width(Component.translatable("screen.siliciumcraft.pinout.save_hint"));
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.save_hint"), saveX, 4,
                DIM_TEXT, false);

        // Les rangs, sur deux lignes : les dizaines au-dessus des unités.
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.rank"), LABEL_X + 2,
                RULER_Y + 8, DIM_TEXT, false);
        for (int rank = 0; rank < PinSlot.CONDUCTORS; rank++) {
            int centre = gridX + rank * cell + cell / 2;
            int color = rank == 0 ? ZERO : DIM_TEXT;
            if (rank >= 10) {
                digit(graphics, rank / 10, centre, RULER_Y, color);
            }
            digit(graphics, rank % 10, centre, RULER_Y + 8, color);
        }

        for (int row = 0; row < ROWS.length; row++) {
            int y = rowY(row);
            graphics.drawString(font, faceName(ROWS[row]), LABEL_X, y + lane - 4, TEXT, false);
            graphics.drawString(font, direction(true), gridX - 7, y + (lane - 8) / 2 + 1, DIM_TEXT, false);
            graphics.drawString(font, direction(false), gridX - 7, y + lane + (lane - 8) / 2 + 1,
                    DIM_TEXT, false);
        }
        graphics.drawCenteredString(font, Component.translatable("screen.siliciumcraft.pinout.back"),
                gridX + PinSlot.CONDUCTORS * cell / 2, backY() + 2, DIM_TEXT);

        int y = backY() + BACK_HEIGHT + 4;
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.redstone"), LABEL_X + 2,
                y, ZERO, false);
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.hatched"), LABEL_X + 2,
                y + 10, DIM_TEXT, false);
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.how"), LABEL_X + 2,
                y + 20, DIM_TEXT, false);

        Component info = refused ? Component.translatable("screen.siliciumcraft.pinout.refused")
                : editor.selected().map(this::describe).orElse(Component.empty());
        graphics.drawString(font, font.plainSubstrByWidth(info.getString(), width - 154), 4, height - 14,
                refused ? ERROR : TEXT, false);

        graphics.drawString(font, Component.translatable("screen.siliciumcraft.pinout.top_view"), 4,
                height - 32 - 3 * MAP_CELL, DIM_TEXT, false);
    }

    private void digit(GuiGraphics graphics, int value, int centre, int y, int color) {
        String text = Integer.toString(value);
        graphics.drawString(font, text, centre - font.width(text) / 2, y, color, false);
    }

    private static Component faceName(BoardFace face) {
        return Component.translatable("screen.siliciumcraft.pinout.face." + face.name().toLowerCase(Locale.ROOT));
    }

    private static Component direction(boolean input) {
        return Component.translatable(input ? "screen.siliciumcraft.pinout.in_short"
                : "screen.siliciumcraft.pinout.out_short");
    }

    private Component describe(BoardPort port) {
        PinSlot slot = editor.slot(port);
        return port.width() == 1
                ? Component.translatable("screen.siliciumcraft.pinout.info_one", port.name(),
                        faceName(slot.face()), slot.firstRank())
                : Component.translatable("screen.siliciumcraft.pinout.info_bus", port.name(),
                        faceName(slot.face()), slot.firstRank(), slot.firstRank() + port.width() - 1);
    }

    private List<Component> tooltip(Cell at) {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("screen.siliciumcraft.pinout.cell", faceName(at.face()), at.rank()));
        editor.portAt(at.face(), at.rank(), true).ifPresent(port -> tip.add(Component.translatable(
                "screen.siliciumcraft.pinout.input", port.name(), at.rank() - editor.slot(port).firstRank())));
        editor.portAt(at.face(), at.rank(), false).ifPresent(port -> tip.add(Component.translatable(
                "screen.siliciumcraft.pinout.output", port.name(), at.rank() - editor.slot(port).firstRank())));
        if (editor.isBidirectional(at.face(), at.rank())) {
            tip.add(Component.translatable("screen.siliciumcraft.pinout.bidirectional").withColor(ZERO));
        }
        return tip;
    }
}
