package eu.teovidal.siliciumcraft.client.tutorial.element;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createmod.ponder.api.element.PonderSceneElement;
import net.createmod.ponder.api.level.PonderLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Item qui décrit un arc d'un point à un autre en tournant sur lui-même : ce qui entre ou sort d'une machine. */
public final class ItemElement extends TimedElement implements PonderSceneElement {

    /** Hauteur de l'arc par bloc parcouru, en blocs. */
    private static final double ARC = 0.35;
    private static final float SPIN_DEGREES_PER_TICK = 6F;
    private static final float SCALE = 1.7F;

    private final ItemStack stack;
    private final Vec3 from;
    private final Vec3 to;
    private final int travelTicks;

    /** @param travelTicks durée du trajet ; ensuite l'item attend à l'arrivée jusqu'à la fin de sa vie */
    public ItemElement(ItemStack stack, Vec3 from, Vec3 to, int travelTicks, int lifeTicks) {
        super(lifeTicks);
        this.stack = stack;
        this.from = from;
        this.to = to;
        this.travelTicks = travelTicks;
    }

    @Override
    public void renderFirst(PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float pt) {
        float travel = Mth.clamp(age(pt) / travelTicks, 0F, 1F);
        double eased = travel * travel * (3 - 2 * travel);
        Vec3 position = from.lerp(to, eased)
                .add(0, ARC * from.distanceTo(to) * 4 * eased * (1 - eased), 0);
        float scale = SCALE * fade(pt);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(position.x, position.y, position.z);
        pose.mulPose(Axis.YP.rotationDegrees(age(pt) * SPIN_DEGREES_PER_TICK));
        pose.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffer, world, 0);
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
