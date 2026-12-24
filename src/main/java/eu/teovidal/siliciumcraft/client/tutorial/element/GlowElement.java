package eu.teovidal.siliciumcraft.client.tutorial.element;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.ponder.api.element.PonderSceneElement;
import net.createmod.ponder.api.level.PonderLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Halo autour d'une source de lumière. Dans une scène de tutoriel, tout est éclairé au maximum : sans lui, une
 * lampe allumée se distinguerait à peine d'une lampe éteinte.
 */
public final class GlowElement extends TimedElement implements PonderSceneElement {

    private static final int SIDES = 24;
    /** Le halo est ramené vers l'œil d'autant, en blocs : il passe devant le bloc qu'il entoure. */
    private static final float FORWARD = 1.2F;
    /** Une ampoule à incandescence scintille un peu : amplitude et vitesse de ce frémissement. */
    private static final float SHIMMER = 0.05F;
    private static final float SHIMMER_RATE = 0.25F;

    private final Vec3 center;
    private final float radius;
    private final int color;
    private final float strength;

    /** @param strength éclat au centre, de 0 à 1 */
    public GlowElement(Vec3 center, float radius, int color, float strength, int lifeTicks) {
        super(lifeTicks);
        this.center = center;
        this.radius = radius;
        this.color = color;
        this.strength = strength;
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
        // « lightning » additionne la couleur à celle du fond : c'est de la lumière, pas de la peinture. En
        // graphismes « Fabuleux », il dessine ailleurs que dans l'écran : on se contente alors d'un voile.
        RenderType type = Minecraft.useShaderTransparency() ? RenderType.debugQuads() : RenderType.lightning();
        VertexConsumer quads = buffer.getBuffer(type);
        Matrix4f scene = graphics.pose().last().pose();
        Vector3f middle = scene.transformPosition(center.toVector3f());
        // Disque toujours face à l'écran : on garde l'échelle de la scène, pas sa rotation.
        float scale = scene.getScale(new Vector3f()).x;
        Matrix4f facing = new Matrix4f().translation(middle.x, middle.y, middle.z + FORWARD * scale);
        float shimmer = 1 + SHIMMER * Mth.sin(age(pt) * SHIMMER_RATE);
        int inner = (int) (255 * strength * fade(pt) * shimmer) << 24 | color;
        int outer = color; // alpha nul
        float size = radius * scale;
        for (int i = 0; i < SIDES; i++) {
            float a = Mth.TWO_PI * i / SIDES;
            float b = Mth.TWO_PI * (i + 1) / SIDES;
            quads.addVertex(facing, 0, 0, 0).setColor(inner);
            quads.addVertex(facing, 0, 0, 0).setColor(inner);
            quads.addVertex(facing, size * Mth.cos(a), size * Mth.sin(a), 0).setColor(outer);
            quads.addVertex(facing, size * Mth.cos(b), size * Mth.sin(b), 0).setColor(outer);
        }
    }
}
