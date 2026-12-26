package eu.teovidal.siliciumcraft.client.tutorial.element;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import net.createmod.catnip.math.Pointing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Feuille d'un éditeur, avec les vrais symboles du jeu : le circuit se dessine, puis s'anime. */
public final class DrawingElement extends PanelElement {

    /**
     * Circuit à dessiner, en pas de grille.
     *
     * @param figures symboles, dans l'ordre où ils apparaissent
     * @param nets    fils, rangés par nom de nœud : tous ceux d'un nœud ont la même couleur
     */
    public record Drawing(List<Figure> figures, Map<String, List<WireSegment>> nets) {
    }

    /** Un symbole posé sur la feuille. */
    public record Figure(List<Stroke> strokes, int x, int y, Orientation turn) {
    }

    /**
     * État du circuit à partir d'un instant.
     *
     * @param tick instant, compté depuis l'apparition de la feuille
     * @param high nœuds au niveau haut
     */
    public record Levels(int tick, Set<String> high) {
    }

    /** Temps entre l'arrivée de deux symboles, en ticks. */
    public static final int TICKS_PER_FIGURE = 6;
    /** Temps pour tirer tous les fils, en ticks. */
    public static final int WIRING_TICKS = 20;

    private static final int MARGIN_STEPS = 3;
    private static final int STEP_PX = 5;
    // Couleurs de l'éditeur logique : bleu pour 0, orange pour 1.
    private static final int SYMBOL_COLOR = 0xFFE6E6E6;
    private static final int LOW_COLOR = 0xFF5B8CFF;
    private static final int HIGH_COLOR = 0xFFFF9D3C;
    private static final int NEUTRAL_COLOR = 0xFF9098A4;
    private static final int GRID_COLOR = 0xFF252B33;

    private final Drawing drawing;
    private final List<Levels> levels;
    private final int minX;
    private final int minY;
    private final int maxX;
    private final int maxY;

    /** @param levels états successifs ; tant qu'il n'y en a pas, les fils sont gris */
    public DrawingElement(Vec3 target, Pointing pointing, Drawing drawing, List<Levels> levels, int lifeTicks) {
        super(target, pointing, lifeTicks);
        this.drawing = drawing;
        this.levels = List.copyOf(levels);
        List<WireSegment> wires = drawing.nets().values().stream().flatMap(List::stream).toList();
        this.minX = Math.min(figures(Figure::x).min().orElse(0),
                wires.stream().mapToInt(wire -> Math.min(wire.x1(), wire.x2())).min().orElse(0)) - MARGIN_STEPS;
        this.minY = Math.min(figures(Figure::y).min().orElse(0),
                wires.stream().mapToInt(wire -> Math.min(wire.y1(), wire.y2())).min().orElse(0)) - MARGIN_STEPS;
        this.maxX = Math.max(figures(Figure::x).max().orElse(0),
                wires.stream().mapToInt(wire -> Math.max(wire.x1(), wire.x2())).max().orElse(0)) + MARGIN_STEPS;
        this.maxY = Math.max(figures(Figure::y).max().orElse(0),
                wires.stream().mapToInt(wire -> Math.max(wire.y1(), wire.y2())).max().orElse(0)) + MARGIN_STEPS;
    }

    private IntStream figures(ToIntFunction<Figure> coordinate) {
        return drawing.figures().stream().mapToInt(coordinate);
    }

    /** @return la durée du dessin d'un circuit, avant qu'il puisse s'animer, en ticks */
    public static int drawingTicks(Drawing drawing) {
        return drawing.figures().size() * TICKS_PER_FIGURE + WIRING_TICKS;
    }

    @Override
    protected int width(Font font) {
        return (maxX - minX) * STEP_PX;
    }

    @Override
    protected int height(Font font) {
        return (maxY - minY) * STEP_PX;
    }

    @Override
    protected void draw(GuiGraphics graphics, Font font, float partialTicks) {
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        double step = STEP_PX * guiScale; // le peintre travaille en pixels physiques
        CanvasPainter painter = new CanvasPainter(graphics, font, guiScale);
        float now = age(partialTicks);
        painter.draw(() -> {
            paintGrid(painter, step);
            paintWires(painter, step, now);
            for (int i = 0; i < drawing.figures().size(); i++) {
                if (now >= i * TICKS_PER_FIGURE) {
                    Figure figure = drawing.figures().get(i);
                    painter.strokes(figure.strokes(), figure.turn(), (figure.x() - minX) * step,
                            (figure.y() - minY) * step, step, CanvasPainter.stroke(step), SYMBOL_COLOR);
                }
            }
        });
    }

    private void paintGrid(CanvasPainter painter, double step) {
        for (int x = 1; x < maxX - minX; x++) {
            for (int y = 1; y < maxY - minY; y++) {
                painter.rect(x * step - 1, y * step - 1, x * step + 1, y * step + 1, GRID_COLOR);
            }
        }
    }

    /** Les fils s'allongent tous en même temps, une fois les symboles posés. */
    private void paintWires(CanvasPainter painter, double step, float now) {
        int start = drawing.figures().size() * TICKS_PER_FIGURE;
        double drawn = Mth.clamp((now - start) / WIRING_TICKS, 0F, 1F);
        if (drawn == 0) {
            return;
        }
        Levels current = null;
        for (Levels candidate : levels) {
            if (candidate.tick() <= now) {
                current = candidate;
            }
        }
        for (Map.Entry<String, List<WireSegment>> net : drawing.nets().entrySet()) {
            int color = current == null ? NEUTRAL_COLOR
                    : current.high().contains(net.getKey()) ? HIGH_COLOR : LOW_COLOR;
            for (WireSegment wire : net.getValue()) {
                double x = (wire.x1() - minX) * step;
                double y = (wire.y1() - minY) * step;
                painter.line(x, y, x + (wire.x2() - wire.x1()) * step * drawn,
                        y + (wire.y2() - wire.y1()) * step * drawn, CanvasPainter.stroke(step) * 1.5, color);
            }
        }
    }
}
