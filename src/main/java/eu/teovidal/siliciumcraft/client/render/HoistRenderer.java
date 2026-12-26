package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Dessine le chariot d'un rail de plafond, ses sangles, sa pince et sa boîte. Les cotes sont celles de
 * {@code art/make_models_phase14.py}, en pixels.
 */
final class HoistRenderer implements BlockEntityRenderer<HoistDockBlockEntity> {

    private static final ModelResourceLocation VEHICLE = MovingParts.part("hoist_vehicle");
    private static final ModelResourceLocation GRIPPER = MovingParts.part("hoist_gripper");
    private static final ModelResourceLocation BELT = MovingParts.part("hoist_belt");
    /** Modèles à charger en plus de ceux des blocs. */
    static final List<ModelResourceLocation> PARTS = List.of(VEHICLE, GRIPPER, BELT);

    private static final double PX = 1.0 / 16.0;
    /** Bas du chariot : la pince remontée s'y colle. */
    private static final double VEHICLE_BOTTOM = 6;
    private static final double GRIPPER_HEIGHT = 3;
    /** Bas d'une boîte tenue, sous celui de la pince. */
    private static final double POD_BELOW_GRIPPER = 7.75;
    /** Écart des sangles au centre. */
    private static final double BELT_OFFSET = 3;
    private static final int VIEW_DISTANCE = 96;

    private final BlockRenderDispatcher blocks;

    HoistRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(HoistDockBlockEntity dock, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        HoistDockBlockEntity.View view = dock.view(partialTick);
        // Le chariot peut être loin de sa station : il a la lumière de l'endroit où il passe.
        BlockPos below = dock.getBlockPos().offset(BlockPos.containing(view.offset().add(0.5, 0, 0.5))).below();
        int local = dock.getLevel() == null ? light : LevelRenderer.getLightColor(dock.getLevel(), below);
        pose.pushPose();
        pose.translate(view.offset().x + 0.5, view.offset().y, view.offset().z + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - view.heading().toYRot()));
        pose.translate(-0.5, 0, -0.5);
        MovingParts.draw(blocks, VEHICLE, pose, buffers, local, overlay);
        double gripper = (VEHICLE_BOTTOM - GRIPPER_HEIGHT) * PX - view.loweredM();
        drawBelts(pose, buffers, gripper + GRIPPER_HEIGHT * PX, view.loweredM(), local, overlay);
        pose.translate(0, gripper, 0);
        MovingParts.draw(blocks, GRIPPER, pose, buffers, local, overlay);
        if (!view.carried().isEmpty()) {
            pose.translate(0, -POD_BELOW_GRIPPER * PX, 0);
            MovingParts.draw(blocks, MovingParts.pod(view.carried()), pose, buffers, local, overlay);
        }
        pose.popPose();
    }

    /** Quatre sangles, étirées du haut de la pince au chariot. */
    private void drawBelts(PoseStack pose, MultiBufferSource buffers, double bottom, double length, int light,
                           int overlay) {
        if (length <= 0) {
            return;
        }
        for (int corner = 0; corner < 4; corner++) {
            pose.pushPose();
            pose.translate((corner % 2 * 2 - 1) * BELT_OFFSET * PX, bottom, (corner / 2 * 2 - 1) * BELT_OFFSET * PX);
            pose.scale(1, (float) length, 1);
            MovingParts.draw(blocks, BELT, pose, buffers, light, overlay);
            pose.popPose();
        }
    }

    /** Le chariot sort de sa station : il doit rester visible quand elle ne l'est plus. */
    @Override
    public AABB getRenderBoundingBox(HoistDockBlockEntity dock) {
        return AABB.INFINITE;
    }

    @Override
    public boolean shouldRenderOffScreen(HoistDockBlockEntity dock) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }
}
