package eu.teovidal.siliciumcraft.client.tutorial.element;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.client.render.BeltItems;
import java.util.List;
import net.createmod.ponder.api.element.PonderSceneElement;
import net.createmod.ponder.api.level.PonderLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Pièce qui avance sur une bande, tourne avec elle, puis attend au bout de son trajet. */
public final class BeltElement extends TimedElement implements PonderSceneElement {

    private final ItemStack stack;
    private final List<Vec3> path;
    private final double speed;

    /**
     * @param path  points de passage, au moins deux, à la hauteur de la bande
     * @param speed vitesse, en blocs par tick
     */
    public BeltElement(ItemStack stack, List<Vec3> path, double speed, int lifeTicks) {
        super(lifeTicks);
        this.stack = stack;
        this.path = List.copyOf(path);
        this.speed = speed;
    }

    @Override
    public void renderFirst(PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float pt) {
        double left = age(pt) * speed;
        int i = 1;
        while (i < path.size() - 1 && left > path.get(i).distanceTo(path.get(i - 1))) {
            left -= path.get(i).distanceTo(path.get(i - 1));
            i++;
        }
        Vec3 from = path.get(i - 1);
        Vec3 way = path.get(i).subtract(from);
        Vec3 at = from.add(way.scale(Math.min(1.0, left / way.length())));
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
        BeltItems.draw(stack, pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, world);
        pose.popPose();
    }

    @Override
    public void renderLayer(PonderLevel world, MultiBufferSource buffer, RenderType type, GuiGraphics graphics,
                            float pt) {
        // Un item se dessine d'un coup, avant les blocs.
    }

    @Override
    public void renderLast(PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float pt) {
        // Un item se dessine d'un coup, avant les blocs.
    }
}
