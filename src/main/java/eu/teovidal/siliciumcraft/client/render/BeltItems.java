package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Dessine une pile posée à plat, comme sur une bande ou sous la ventouse d'un bras. */
public final class BeltItems {

    /** Taille d'une pièce, en part de sa taille normale. */
    private static final float SCALE = 0.5F;
    /** Hauteur d'un bloc posé, à cette échelle : le jeu réduit déjà les blocs de moitié. */
    private static final float SOLID_HEIGHT = SCALE / 2.0F;
    /** Épaisseur d'un objet plat, à cette échelle. */
    private static final float SHEET_HEIGHT = SCALE / 16.0F;
    /** Au-delà, la pile est dessinée avec trois objets au lieu de deux. */
    private static final int TALL_PILE = 8;

    private BeltItems() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Dessine un objet plat, seul, couché sur la surface.
     *
     * @param scale taille, en part d'un bloc
     */
    static void drawSheet(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                          Level level, float scale) {
        pose.pushPose();
        pose.translate(0, scale / 16.0F / 2.0F, 0);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose,
                buffers, level, 0);
        pose.popPose();
    }

    /** L'origine de {@code pose} est le point de contact avec la surface. */
    public static void draw(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                            Level level) {
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        boolean solid = items.getModel(stack, level, null, 0).isGui3d();
        float height = solid ? SOLID_HEIGHT : SHEET_HEIGHT;
        int copies = stack.getCount() > TALL_PILE ? 3 : stack.getCount() > 1 ? 2 : 1;
        for (int i = 0; i < copies; i++) {
            pose.pushPose();
            pose.translate(0, height * (0.5F + i), 0);
            if (!solid) {
                pose.mulPose(Axis.XP.rotationDegrees(90)); // couché
            }
            pose.scale(SCALE, SCALE, SCALE);
            items.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, 0);
            pose.popPose();
        }
    }
}
