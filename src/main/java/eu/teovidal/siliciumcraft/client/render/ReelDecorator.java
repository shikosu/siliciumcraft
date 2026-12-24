package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

/** Dessine le composant d'une bobine en petit sur son icône : elles se ressembleraient toutes sans cela. */
final class ReelDecorator implements IItemDecorator {

    private static final float SCALE = 0.625F;
    private static final int OFFSET = 3;

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        if (content == null) {
            return false;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + OFFSET, y + OFFSET, 0);
        pose.scale(SCALE, SCALE, 1);
        graphics.renderItem(new ItemStack(content.item()), 0, 0);
        pose.popPose();
        return true;
    }
}
