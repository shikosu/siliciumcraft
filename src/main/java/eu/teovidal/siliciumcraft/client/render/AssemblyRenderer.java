package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dessine ce qui bouge dans une machine de ligne : les panneaux sur leurs rails, la raclette, la tête de la
 * placeuse et la scie. Les cotes sont celles des modèles de {@code art/make_models_phase10.py}, en pixels,
 * façade au nord : l'entrée est à {@code x = 16}, et les panneaux vont vers les {@code x} négatifs.
 */
final class AssemblyRenderer implements BlockEntityRenderer<AssemblyMachineBlockEntity> {

    private static final ModelResourceLocation SQUEEGEE = part("screen_printer_squeegee");
    private static final ModelResourceLocation HEAD = part("pick_and_place_head");
    private static final ModelResourceLocation INSERTER_HEAD = part("inserter_head");
    private static final ModelResourceLocation SAW = part("depaneler_saw");
    /** Modèles à charger en plus de ceux des blocs. */
    static final List<ModelResourceLocation> PARTS = List.of(SQUEEGEE, HEAD, INSERTER_HEAD, SAW);

    private static final double PX = 1.0 / 16.0;
    /** Taille d'un panneau : il tient entre les rails, écartés de 10 pixels. */
    private static final float PANEL_SCALE = 0.6F;

    private static final double SQUEEGEE_Y = 13.25;
    private static final double SQUEEGEE_BACK_Z = -3.5;
    private static final double SQUEEGEE_FRONT_Z = 2.5;

    private static final double HEAD_Y = 12.5;
    /** Descente de la tête quand elle pose, puis quand elle insère : ses doigts touchent alors le panneau. */
    private static final double HEAD_DIP = 0.25;
    private static final double INSERTER_DIP = 1.0;
    private static final double HEAD_MIDDLE_X = -8;
    private static final double HEAD_STROKE_X = 12;
    /** Durée d'un aller de la tête, en ticks. */
    private static final double HEAD_TICKS = 7;
    private static final double INSERTER_HEAD_TICKS = 12;

    private static final double SAW_Y = 11;
    private static final double SAW_STROKE_X = 5;
    /** Axe du disque dans son modèle. */
    private static final double SAW_AXIS_X = 8;
    private static final double SAW_AXIS_Y = 2;
    private static final float SAW_DEGREES_PER_TICK = 50;

    private final BlockRenderDispatcher blocks;

    AssemblyRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(
                ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "block/" + name));
    }

    @Override
    public void render(AssemblyMachineBlockEntity machine, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        BlockState state = machine.getBlockState();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(AssemblyMachineBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        int cells = machine.kind().cells();
        for (AssemblyMachineBlockEntity.PanelView panel : machine.panels(partialTick)) {
            pose.pushPose();
            pose.translate(1 - panel.position() * cells, ConveyorBlock.SURFACE, 0.5);
            BeltItems.drawSheet(panel.stack(), pose, buffers, light, overlay, machine.getLevel(), PANEL_SCALE);
            pose.popPose();
        }
        double work = machine.panels(partialTick).isEmpty() ? 0 : machine.work(partialTick);
        double ticks = work * machine.workTicks();
        switch (machine.kind()) {
            case SCREEN_PRINTER -> {
                double sweep = 1 - Math.abs(1 - 2 * work); // un aller, un retour
                pose.translate(0, SQUEEGEE_Y * PX,
                        (SQUEEGEE_BACK_Z + sweep * (SQUEEGEE_FRONT_Z - SQUEEGEE_BACK_Z)) * PX);
                draw(SQUEEGEE, pose, buffers, light, overlay);
            }
            case PICK_AND_PLACE -> {
                moveHead(pose, ticks / HEAD_TICKS, HEAD_DIP);
                draw(HEAD, pose, buffers, light, overlay);
            }
            case INSERTER -> {
                moveHead(pose, ticks / INSERTER_HEAD_TICKS, INSERTER_DIP);
                draw(INSERTER_HEAD, pose, buffers, light, overlay);
            }
            case DEPANELER -> {
                pose.translate((1 - 2 * work) * SAW_STROKE_X * PX, SAW_Y * PX, 0);
                pose.rotateAround(Axis.ZP.rotationDegrees((float) (ticks * SAW_DEGREES_PER_TICK)),
                        (float) (SAW_AXIS_X * PX), (float) (SAW_AXIS_Y * PX), 0);
                draw(SAW, pose, buffers, light, overlay);
            }
            case REFLOW_OVEN, WAVE_SOLDERER -> { }
        }
        pose.popPose();
    }

    /** @param strokes nombre d'allers depuis le début */
    private static void moveHead(PoseStack pose, double strokes, double dip) {
        double swing = Math.cos(Math.PI * strokes); // 1 et −1 : au-dessus des chargeurs
        pose.translate((HEAD_MIDDLE_X + swing * HEAD_STROKE_X) * PX,
                (HEAD_Y - dip * (1 - Math.abs(swing))) * PX, 0);
    }

    private void draw(ModelResourceLocation model, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        blocks.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                Minecraft.getInstance().getModelManager().getModel(model), 1, 1, 1, light, overlay);
    }

    /** La machine dépasse de sa première case : sans cette boîte, tout disparaîtrait avec elle. */
    @Override
    public AABB getRenderBoundingBox(AssemblyMachineBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        return new AABB(pos).expandTowards(Vec3.atLowerCornerOf(AssemblyMachineBlock.flow(machine.getBlockState())
                .getNormal()).scale(AssemblyKind.MAX_CELLS - 1));
    }
}
