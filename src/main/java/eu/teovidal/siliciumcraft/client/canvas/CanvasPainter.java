package eu.teovidal.siliciumcraft.client.canvas;

import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;

/**
 * Dessin d'une feuille, en pixels physiques.
 *
 * <p>Tout passe par {@link #draw} : à l'intérieur, les quads s'accumulent dans le tampon et ne sont
 * envoyés à la carte graphique qu'une fois ({@code GuiGraphics.fill} le viderait à chaque appel).
 * Les quads sont donnés dans le sens attendu par Minecraft : un quad à l'envers serait éliminé
 * (face arrière).
 */
public final class CanvasPainter {

    private static final int CIRCLE_SIDES = 20;

    private final GuiGraphics graphics;
    private final Font font;
    private final float guiScale;
    private Matrix4f matrix;

    public CanvasPainter(GuiGraphics graphics, Font font, double guiScale) {
        this.graphics = graphics;
        this.font = font;
        this.guiScale = (float) guiScale;
    }

    /** Exécute un dessin dans le repère des pixels physiques. */
    public void draw(Runnable drawing) {
        graphics.drawManaged(() -> {
            graphics.pose().pushPose();
            graphics.pose().scale(1 / guiScale, 1 / guiScale, 1);
            matrix = graphics.pose().last().pose();
            drawing.run();
            graphics.pose().popPose();
        });
    }

    private void quad(double x0, double y0, double x1, double y1,
                      double x2, double y2, double x3, double y3, int color) {
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        buffer.addVertex(matrix, (float) x0, (float) y0, 0).setColor(color);
        buffer.addVertex(matrix, (float) x1, (float) y1, 0).setColor(color);
        buffer.addVertex(matrix, (float) x2, (float) y2, 0).setColor(color);
        buffer.addVertex(matrix, (float) x3, (float) y3, 0).setColor(color);
    }

    public void rect(double left, double top, double right, double bottom, int color) {
        quad(left, top, left, bottom, right, bottom, right, top, color);
    }

    /** Contour d'un rectangle, d'épaisseur {@code width}. */
    public void frame(double left, double top, double right, double bottom, double width, int color) {
        rect(left, top, right, top + width, color);
        rect(left, bottom - width, right, bottom, color);
        rect(left, top + width, left + width, bottom - width, color);
        rect(right - width, top + width, right, bottom - width, color);
    }

    /** Trait quelconque : un quad orienté, prolongé d'une demi-épaisseur à chaque bout. */
    public void line(double x0, double y0, double x1, double y1, double width, int color) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        double half = width / 2;
        double ux = length < 1.0e-9 ? 1 : (x1 - x0) / length;
        double uy = length < 1.0e-9 ? 0 : (y1 - y0) / length;
        double ax = x0 - ux * half;
        double ay = y0 - uy * half;
        double bx = x1 + ux * half;
        double by = y1 + uy * half;
        double nx = -uy * half;
        double ny = ux * half;
        quad(ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny, ax - nx, ay - ny, color);
    }

    /**
     * Ligne brisée d'un seul tenant : les segments se raccordent sans se recouvrir, donc une couleur translucide
     * reste régulière.
     */
    public void polyline(double[] xs, double[] ys, double width, int color) {
        int last = xs.length - 1;
        double[] nx = new double[xs.length];
        double[] ny = new double[xs.length];
        for (int i = 0; i <= last; i++) {
            double dx = xs[Math.min(i + 1, last)] - xs[Math.max(i - 1, 0)];
            double dy = ys[Math.min(i + 1, last)] - ys[Math.max(i - 1, 0)];
            double length = Math.max(1.0e-9, Math.hypot(dx, dy));
            nx[i] = -dy / length * width / 2;
            ny[i] = dx / length * width / 2;
        }
        for (int i = 1; i <= last; i++) {
            quad(xs[i - 1] + nx[i - 1], ys[i - 1] + ny[i - 1], xs[i] + nx[i], ys[i] + ny[i],
                    xs[i] - nx[i], ys[i] - ny[i], xs[i - 1] - nx[i - 1], ys[i - 1] - ny[i - 1], color);
        }
    }

    public void circle(double cx, double cy, double radius, double width, int color) {
        for (int i = 0; i < CIRCLE_SIDES; i++) {
            double a = 2 * Math.PI * i / CIRCLE_SIDES;
            double b = 2 * Math.PI * (i + 1) / CIRCLE_SIDES;
            line(cx + radius * Math.cos(a), cy + radius * Math.sin(a),
                    cx + radius * Math.cos(b), cy + radius * Math.sin(b), width, color);
        }
    }

    public void disc(double cx, double cy, double radius, int color) {
        for (int i = 0; i < CIRCLE_SIDES; i++) {
            double a = 2 * Math.PI * i / CIRCLE_SIDES;
            double b = 2 * Math.PI * (i + 1) / CIRCLE_SIDES;
            // Secteur : quad dégénéré, centre répété.
            quad(cx, cy, cx, cy, cx + radius * Math.cos(b), cy + radius * Math.sin(b),
                    cx + radius * Math.cos(a), cy + radius * Math.sin(a), color);
        }
    }

    /** Texte centré sur un point, agrandi {@code scale} fois (entier, pour rester net). */
    public void text(String text, double cx, double cy, int scale, int color) {
        textAt(text, cx - font.width(text) * scale / 2.0, cy - font.lineHeight * scale / 2.0 + scale,
                scale, color);
    }

    /** @return la largeur d'un texte agrandi {@code scale} fois, en pixels physiques */
    public int textWidth(String text, int scale) {
        return font.width(text) * scale;
    }

    /** Texte dont le coin haut gauche est au point donné. */
    public void textAt(String text, double left, double top, int scale, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(Math.round(left), Math.round(top), 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /** Points de la grille dans la zone donnée ; un sur cinq seulement quand on voit de loin. */
    public void grid(Viewport view, double left, double top, double right, double bottom,
                     int minor, int major) {
        int every = view.step() < 12 ? 5 : 1;
        int size = view.step() >= 32 ? 3 : 2;
        int firstX = Math.floorDiv((int) Math.floor(view.gridX(left)), every) * every;
        int firstY = Math.floorDiv((int) Math.floor(view.gridY(top)), every) * every;
        for (int x = firstX; view.screenX(x) < right; x += every) {
            for (int y = firstY; view.screenY(y) < bottom; y += every) {
                double px = view.screenX(x) - size / 2;
                double py = view.screenY(y) - size / 2;
                rect(px, py, px + size, py + size, x % 5 == 0 && y % 5 == 0 ? major : minor);
            }
        }
    }

    /** @return l'épaisseur des traits pour un pas de grille donné, en pixels */
    public static int stroke(double step) {
        return (int) Math.max(1, Math.round(step / 9));
    }

    /** Symbole d'un composant dont l'origine est au pixel donné, avec {@code step} pixels par pas. */
    public void symbol(Part part, double originX, double originY, double step, int color) {
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null) { // composant d'une version plus récente : un carré barré
            frame(originX - step, originY - step, originX + step, originY + step, stroke(step), color);
            line(originX - step, originY - step, originX + step, originY + step, stroke(step), color);
            return;
        }
        strokes(kind.symbol().apply(part), part.orientation(), originX, originY, step, stroke(step),
                color);
    }

    /** Traits d'un symbole orienté dont l'origine est au pixel donné. */
    public void strokes(List<Stroke> shapes, Orientation turn, double originX, double originY,
                        double step, double width, int color) {
        for (Stroke shape : shapes) {
            switch (shape) {
                case Stroke.Polyline polyline -> {
                    List<Stroke.Vertex> v = polyline.vertices();
                    for (int i = 1; i < v.size(); i++) {
                        Stroke.Vertex a = v.get(i - 1);
                        Stroke.Vertex b = v.get(i);
                        line(originX + turn.applyX(a.x(), a.y()) * step,
                                originY + turn.applyY(a.x(), a.y()) * step,
                                originX + turn.applyX(b.x(), b.y()) * step,
                                originY + turn.applyY(b.x(), b.y()) * step, width, color);
                    }
                }
                case Stroke.Circle circle -> circle(
                        originX + turn.applyX(circle.centerX(), circle.centerY()) * step,
                        originY + turn.applyY(circle.centerX(), circle.centerY()) * step,
                        circle.radius() * step, width, color);
                case Stroke.Text label -> text(label.text(),
                        originX + turn.applyX(label.x(), label.y()) * step,
                        originY + turn.applyY(label.x(), label.y()) * step,
                        (int) Math.max(1, step / 8), color);
            }
        }
    }
}
