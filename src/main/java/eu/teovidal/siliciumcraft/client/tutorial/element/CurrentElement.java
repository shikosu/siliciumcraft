package eu.teovidal.siliciumcraft.client.tutorial.element;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.ponder.api.element.PonderSceneElement;
import net.createmod.ponder.api.level.PonderLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Courant rendu visible : des impulsions lumineuses qui glissent le long d'un câble, dans le sens conventionnel
 * (de la source vers la charge). Leur vitesse représente l'intensité.
 */
public final class CurrentElement extends TimedElement implements PonderSceneElement {

    /** Distance entre deux impulsions, en blocs. */
    private static final double SPACING = 1.0;
    /** Demi-longueur d'une impulsion, dans le sens du câble, en blocs. */
    private static final double HALF_LENGTH = 0.16;
    /** Épaisseur du halo autour du cœur, en blocs. */
    private static final double HALO = 0.05;
    private static final float HALO_ALPHA = 0.35F;

    private final List<Vec3> path;
    private final double speed;
    private final double halfWidth;
    private final int color;

    /**
     * @param path      points de passage, chacun aligné avec le précédent sur un axe
     * @param speed     vitesse, en blocs par tick
     * @param halfWidth demi-largeur d'une impulsion, un peu plus que celle du câble, en blocs
     * @param color     couleur RVB
     */
    public CurrentElement(List<Vec3> path, int lifeTicks, double speed, double halfWidth, int color) {
        super(lifeTicks);
        this.path = List.copyOf(path);
        this.speed = speed;
        this.halfWidth = halfWidth;
        this.color = color;
    }

    @Override
    public void renderFirst(PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float pt) {
        // Dessiné après les blocs.
    }

    @Override
    public void renderLayer(PonderLevel world, MultiBufferSource buffer, RenderType type, GuiGraphics graphics,
                            float pt) {
        // Dessiné après les blocs.
    }

    @Override
    public void renderLast(PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float pt) {
        VertexConsumer quads = buffer.getBuffer(RenderType.debugQuads());
        PoseStack pose = graphics.pose();
        float fade = fade(pt);
        double offset = age(pt) * speed % SPACING;
        for (int i = 1; i < path.size(); i++) {
            Vec3 from = path.get(i - 1);
            Vec3 segment = path.get(i).subtract(from);
            double length = segment.length();
            Vec3 axis = segment.normalize();
            for (; offset < length; offset += SPACING) {
                pulse(quads, pose.last().pose(), from.add(axis.scale(offset)), axis, fade);
            }
            offset -= length; // la file d'impulsions continue sur le segment suivant
        }
    }

    private void pulse(VertexConsumer quads, Matrix4f matrix, Vec3 center, Vec3 axis, float fade) {
        AABB core = new AABB(center, center).inflate(
                half(axis.x), half(axis.y), half(axis.z));
        box(quads, matrix, core, fade);
        box(quads, matrix, core.inflate(HALO), fade * HALO_ALPHA);
    }

    private double half(double along) {
        return Math.abs(along) > 0.5 ? HALF_LENGTH : halfWidth;
    }

    private void box(VertexConsumer quads, Matrix4f matrix, AABB box, float alpha) {
        float x0 = (float) box.minX;
        float y0 = (float) box.minY;
        float z0 = (float) box.minZ;
        float x1 = (float) box.maxX;
        float y1 = (float) box.maxY;
        float z1 = (float) box.maxZ;
        int argb = (int) (alpha * 255) << 24 | color;
        quad(quads, matrix, argb, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(quads, matrix, argb, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(quads, matrix, argb, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(quads, matrix, argb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(quads, matrix, argb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(quads, matrix, argb, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer quads, Matrix4f matrix, int argb, float... corners) {
        for (int i = 0; i < corners.length; i += 3) {
            quads.addVertex(matrix, corners[i], corners[i + 1], corners[i + 2]).setColor(argb);
        }
    }
}
