package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry.Box;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Choix d'un montage d'exemple : la liste à gauche, le schéma en petit à droite, puis ce qu'il fait et les composants
 * qu'il demande. Le choix est dessiné sur la feuille de l'éditeur, où le joueur en fait ce qu'il veut.
 */
public class ExamplePlansScreen extends Screen {

    // ---- Disposition, en pixels d'interface (pensée pour 427 × 240) ------------------
    private static final int MARGIN = 4;
    private static final int TOP = 18;
    private static final int LIST_WIDTH = 122;
    private static final int ROW_HEIGHT = 16;
    private static final int BUTTON_HEIGHT = 16;
    private static final int LINE_HEIGHT = 10;
    /** Marge autour du schéma, en pas de grille. */
    private static final double SHEET_MARGIN = 1.5;
    /** Taille maximale d'un pas de grille, en pixels d'interface. */
    private static final double MAX_STEP = 6.0;
    /** En dessous, en pixels réels par pas, « VCC » et « VEE » couvriraient le dessin. */
    private static final double MIN_TEXT_STEP = 8.0;

    private final Screen parent;
    private final Consumer<ModuleExample> onChoice;
    private final List<Button> rows = new ArrayList<>();
    private ModuleExample shown = ModuleExample.values()[0];
    /** Lignes gardées sous le schéma : assez pour le plus long des textes, à cette largeur. */
    private int textLines;

    /**
     * @param parent   l'éditeur à retrouver
     * @param onChoice reçoit le montage choisi, avant le retour à l'éditeur
     */
    ExamplePlansScreen(Screen parent, Consumer<ModuleExample> onChoice) {
        super(Component.translatable("screen.siliciumcraft.examples.title"));
        this.parent = parent;
        this.onChoice = onChoice;
    }

    static Component nameOf(ModuleExample example) {
        return Component.translatable("example.siliciumcraft." + example.id());
    }

    @Override
    protected void init() {
        textLines = Arrays.stream(ModuleExample.values())
                .mapToInt(example -> explanation(example).size() + partsText(example).size()).max().orElseThrow();
        rows.clear();
        for (ModuleExample example : ModuleExample.values()) {
            rows.add(addRenderableWidget(Button.builder(nameOf(example), pressed -> shown = example)
                    .bounds(MARGIN, TOP + rows.size() * ROW_HEIGHT, LIST_WIDTH, ROW_HEIGHT - 1).build()));
        }
        int y = height - BUTTON_HEIGHT - MARGIN;
        addRenderableWidget(Button.builder(Component.translatable("screen.siliciumcraft.examples.back"),
                pressed -> onClose()).bounds(MARGIN, y, LIST_WIDTH, BUTTON_HEIGHT).build());
        Component draw = Component.translatable("screen.siliciumcraft.examples.draw");
        int drawWidth = font.width(draw) + 16;
        addRenderableWidget(Button.builder(draw, pressed -> {
            onChoice.accept(shown);
            onClose();
        }).bounds(width - MARGIN - drawWidth, y, drawWidth, BUTTON_HEIGHT).build());
    }

    /** @return l'éditeur qui a ouvert cet écran */
    public Screen parent() {
        return parent;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Dessin ---------------------------------------------------------------------

    private int sheetLeft() {
        return LIST_WIDTH + 3 * MARGIN;
    }

    private int sheetBottom() {
        return height - BUTTON_HEIGHT - 3 * MARGIN - textLines * LINE_HEIGHT;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, SheetEditorScreen.PANEL);
        graphics.fill(sheetLeft(), TOP, width - MARGIN, sheetBottom(), SheetEditorScreen.SHEET);
        graphics.renderOutline(sheetLeft(), TOP, width - MARGIN - sheetLeft(), sheetBottom() - TOP,
                SheetEditorScreen.PANEL_EDGE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, MARGIN, 5, SheetEditorScreen.SELECTION, false);
        Button row = rows.get(shown.ordinal());
        graphics.renderOutline(row.getX(), row.getY(), row.getWidth(), row.getHeight(), SheetEditorScreen.SELECTION);

        graphics.enableScissor(sheetLeft() + 1, TOP + 1, width - MARGIN - 1, sheetBottom() - 1);
        CanvasPainter painter = new CanvasPainter(graphics, font, minecraft.getWindow().getGuiScale());
        painter.draw(() -> drawSheet(painter, shown.design()));
        graphics.disableScissor();
        drawTexts(graphics);
    }

    private void drawSheet(CanvasPainter painter, SchematicDesign design) {
        Box box = SchematicEditor.bounds(design);
        double scale = minecraft.getWindow().getGuiScale();
        double sheetWidth = (width - MARGIN - sheetLeft()) * scale;
        double sheetHeight = (sheetBottom() - TOP) * scale;
        double step = Math.min(MAX_STEP * scale, Math.min(
                sheetWidth / (box.maxX() - box.minX() + 2.0 * SHEET_MARGIN),
                sheetHeight / (box.maxY() - box.minY() + 2.0 * SHEET_MARGIN)));
        double originX = sheetLeft() * scale + sheetWidth / 2.0 - (box.minX() + box.maxX()) / 2.0 * step;
        double originY = TOP * scale + sheetHeight / 2.0 - (box.minY() + box.maxY()) / 2.0 * step;
        int thick = CanvasPainter.stroke(step);
        for (WireSegment wire : design.wires()) {
            painter.line(originX + wire.x1() * step, originY + wire.y1() * step, originX + wire.x2() * step,
                    originY + wire.y2() * step, thick, SheetEditorScreen.WIRE);
        }
        for (Part part : design.parts()) {
            List<Stroke> strokes = ComponentCatalog.find(part.kind()).orElseThrow().symbol().apply(part).stream()
                    .filter(stroke -> step >= MIN_TEXT_STEP || !(stroke instanceof Stroke.Text)).toList();
            painter.strokes(strokes, part.orientation(), originX + part.x() * step, originY + part.y() * step, step,
                    thick, SheetEditorScreen.SYMBOL);
        }
        SchematicEditor.branches(design).forEach((point, count) -> {
            if (count > 2) {
                painter.disc(originX + point.x() * step, originY + point.y() * step, thick * 2.0,
                        SheetEditorScreen.WIRE);
            }
        });
    }

    private void drawTexts(GuiGraphics graphics) {
        int x = sheetLeft();
        int y = sheetBottom() + MARGIN;
        for (FormattedCharSequence line : explanation(shown)) {
            graphics.drawString(font, line, x, y, SheetEditorScreen.TEXT, false);
            y += LINE_HEIGHT;
        }
        for (FormattedCharSequence line : partsText(shown)) {
            graphics.drawString(font, line, x, y, SheetEditorScreen.DIM_TEXT, false);
            y += LINE_HEIGHT;
        }
    }

    private List<FormattedCharSequence> explanation(ModuleExample example) {
        return font.split(Component.translatable("example.siliciumcraft." + example.id() + ".text"), textRoom());
    }

    private List<FormattedCharSequence> partsText(ModuleExample example) {
        return font.split(Component.translatable("screen.siliciumcraft.examples.parts", parts(example)), textRoom());
    }

    private int textRoom() {
        return width - MARGIN - sheetLeft();
    }

    /** « 1 × AOP audio, 5 × Résistance… », dans l'ordre de la palette. */
    private static String parts(ModuleExample example) {
        Bom bom = Bom.of(example.design());
        return ComponentCatalog.all().stream().filter(kind -> bom.counts().containsKey(kind.id()))
                .map(kind -> bom.counts().get(kind.id()) + " × "
                        + Component.translatable("part.siliciumcraft." + kind.id()).getString())
                .collect(Collectors.joining(", "));
    }
}
