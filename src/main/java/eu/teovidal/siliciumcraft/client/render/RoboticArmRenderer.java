package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.sim.industry.ArmPose;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/**
 * Dessine les pièces mobiles d'un bras, chacune tournée autour de l'axe de la précédente : tourelle,
 * épaule, coude, poignet. Les repères s'empilent dans la {@link PoseStack}, comme dans la réalité.
 */
final class RoboticArmRenderer implements BlockEntityRenderer<RoboticArmBlockEntity> {

    private static final ModelResourceLocation TURRET = part("turret");
    private static final ModelResourceLocation LOWER = part("lower");
    private static final ModelResourceLocation UPPER = part("upper");
    private static final ModelResourceLocation TOOL = part("tool");
    /** Modèles à charger en plus de ceux des blocs. */
    static final List<ModelResourceLocation> PARTS = List.of(TURRET, LOWER, UPPER, TOOL);

    /** Hauteur du pivot du poignet dans le modèle de l'outil, en blocs. */
    private static final double TOOL_PIVOT_Y = 1.0;

    private final BlockRenderDispatcher blocks;

    RoboticArmRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(
                ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "block/robotic_arm_" + name));
    }

    @Override
    public void render(RoboticArmBlockEntity arm, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        ArmPose now = arm.pose(partialTick);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        // Signes : dans le jeu, une rotation positive autour de Y va du nord vers l'ouest, et autour de X
        // elle penche vers le sud ; nos angles vont vers l'est et vers l'avant.
        pose.mulPose(Axis.YP.rotation((float) -now.yawRad()));
        draw(TURRET, 0, pose, buffers, light, overlay);
        pose.translate(0, RoboticArmBlockEntity.SHOULDER_HEIGHT, 0);
        pose.mulPose(Axis.XP.rotation((float) -now.shoulderRad()));
        draw(LOWER, 0, pose, buffers, light, overlay);
        pose.translate(0, ArmPose.SEGMENT, 0);
        pose.mulPose(Axis.XP.rotation((float) -now.elbowRad()));
        draw(UPPER, 0, pose, buffers, light, overlay);
        pose.translate(0, ArmPose.SEGMENT, 0);
        pose.mulPose(Axis.XP.rotation((float) (now.shoulderRad() + now.elbowRad()))); // l'outil reste vertical
        draw(TOOL, TOOL_PIVOT_Y, pose, buffers, light, overlay);
        if (!arm.held().isEmpty()) {
            pose.translate(0, -RoboticArmBlockEntity.TOOL_LENGTH - RoboticArmBlockEntity.PIECE_CLEARANCE, 0);
            BeltItems.draw(arm.held(), pose, buffers, light, overlay, arm.getLevel());
        }
        pose.popPose();
    }

    /** @param pivotY hauteur, dans ce modèle, du point placé à l'origine */
    private void draw(ModelResourceLocation model, double pivotY, PoseStack pose, MultiBufferSource buffers,
                      int light, int overlay) {
        pose.pushPose();
        pose.translate(-0.5, -pivotY, -0.5);
        blocks.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                Minecraft.getInstance().getModelManager().getModel(model), 1, 1, 1, light, overlay);
        pose.popPose();
    }

    /** Le bras dépasse de son bloc : sans cette boîte, il disparaîtrait dès que son socle sort de l'écran. */
    @Override
    public AABB getRenderBoundingBox(RoboticArmBlockEntity arm) {
        return new AABB(arm.getBlockPos()).inflate(2 * ArmPose.SEGMENT);
    }
}
