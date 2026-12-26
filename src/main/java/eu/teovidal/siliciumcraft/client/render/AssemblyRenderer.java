package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dessine ce qui bouge dans une machine de ligne : les panneaux sur leurs rails, la raclette, la tête de la
 * placeuse et la scie. Les cotes sont celles des modèles de {@code art/make_models_phase10.py}, en pixels,
 * façade au nord : l'entrée est à {@code x = 16}, et les panneaux vont vers les {@code x} négatifs.
 */
final class AssemblyRenderer implements BlockEntityRenderer<AssemblyMachineBlockEntity> {

    private static final ModelResourceLocation SQUEEGEE = MovingParts.part("screen_printer_squeegee");
    private static final ModelResourceLocation HEAD = MovingParts.part("pick_and_place_head");
    private static final ModelResourceLocation INSERTER_HEAD = MovingParts.part("inserter_head");
    private static final ModelResourceLocation GANTRY = MovingParts.part("spindle_drill_gantry");
    private static final ModelResourceLocation SAW = MovingParts.part("depaneler_saw");
    /** Modèles à charger en plus de ceux des blocs. */
    static final List<ModelResourceLocation> PARTS = List.of(GANTRY, SQUEEGEE, HEAD, INSERTER_HEAD, SAW);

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

    /** Un trou : la moitié du temps pour s'y rendre, l'autre pour descendre et remonter, en ticks. */
    private static final double HOLE_TICKS = 6;
    private static final double GANTRY_DIP = 1.0;
    /** Rangées de trous, d'avant en arrière, et trous par rangée. */
    private static final int HOLE_ROWS = 3;
    private static final int HOLES_PER_ROW = 6;
    private static final double HOLE_STEP_X = 1.5;
    private static final double HOLE_STEP_Z = 1.5;
    /** Part du travail pendant laquelle le portique quitte ou regagne sa place de repos. */
    private static final double GANTRY_EASE = 0.05;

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
            if (machine.kind().isPodMachine()) {
                pose.translate(0.5 - panel.position() * cells, 1, 0); // le modèle est centré sur sa case
                draw(MovingParts.pod(panel.stack()), pose, buffers, lightAbove(machine, panel, light), overlay);
            } else {
                pose.translate(1 - panel.position() * cells, ConveyorBlock.SURFACE, 0.5);
                BeltItems.drawSheet(panel.stack(), pose, buffers, light, overlay, machine.getLevel(), PANEL_SCALE);
            }
            pose.popPose();
        }
        double work = machine.panels(partialTick).isEmpty() ? 0 : machine.work(partialTick);
        double ticks = work * machine.workTicks();
        switch (machine.kind()) {
            case SPINDLE_DRILL -> {
                moveGantry(pose, ticks / HOLE_TICKS, Math.min(1, Math.min(work, 1 - work) / GANTRY_EASE));
                draw(GANTRY, pose, buffers, light, overlay);
            }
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
            default -> { }
        }
        pose.popPose();
    }

    /** Une boîte est posée au-dessus de la machine, qui est opaque : elle a la lumière de cette case-là. */
    private static int lightAbove(AssemblyMachineBlockEntity machine, AssemblyMachineBlockEntity.PanelView pod,
                                  int light) {
        if (machine.getLevel() == null) {
            return light;
        }
        int part = (int) (pod.position() * machine.kind().cells());
        return LevelRenderer.getLightColor(machine.getLevel(), machine.getBlockPos()
                .relative(AssemblyMachineBlock.flow(machine.getBlockState()), part).above());
    }

    /** @param strokes nombre d'allers depuis le début */
    private static void moveHead(PoseStack pose, double strokes, double dip) {
        double swing = Math.cos(Math.PI * strokes); // 1 et −1 : au-dessus des chargeurs
        pose.translate((HEAD_MIDDLE_X + swing * HEAD_STROKE_X) * PX,
                (HEAD_Y - dip * (1 - Math.abs(swing))) * PX, 0);
    }

    /**
     * @param holes nombre de trous percés depuis le début
     * @param reach 0 à la place de repos, 1 au-dessus du trou
     */
    private static void moveGantry(PoseStack pose, double holes, double reach) {
        int hole = (int) holes;
        double phase = holes - hole;
        double slide = Math.min(1, 2 * phase);
        double x = Mth.lerp(slide, holeX(hole - 1), holeX(hole));
        double z = Mth.lerp(slide, holeZ(hole - 1), holeZ(hole));
        double dip = phase < 0.5 ? 0 : Math.sin(Math.PI * (2 * phase - 1));
        pose.translate((HEAD_MIDDLE_X + reach * x) * PX, (HEAD_Y - reach * dip * GANTRY_DIP) * PX, reach * z * PX);
    }

    /** Il parcourt une rangée dans un sens, la suivante dans l'autre. */
    private static double holeX(int hole) {
        int column = Math.floorMod(hole, HOLES_PER_ROW);
        boolean back = Math.floorMod(Math.floorDiv(hole, HOLES_PER_ROW), 2) == 1;
        return ((back ? HOLES_PER_ROW - 1 - column : column) - (HOLES_PER_ROW - 1) / 2.0) * HOLE_STEP_X;
    }

    private static double holeZ(int hole) {
        int row = Math.floorMod(Math.floorDiv(hole, HOLES_PER_ROW), HOLE_ROWS);
        return (row - (HOLE_ROWS - 1) / 2.0) * HOLE_STEP_Z;
    }

    private void draw(ModelResourceLocation model, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MovingParts.draw(blocks, model, pose, buffers, light, overlay);
    }

    /** La machine dépasse de sa première case : sans cette boîte, tout disparaîtrait avec elle. */
    @Override
    public AABB getRenderBoundingBox(AssemblyMachineBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        return new AABB(pos).expandTowards(Vec3.atLowerCornerOf(AssemblyMachineBlock.flow(machine.getBlockState())
                .getNormal()).scale(AssemblyKind.MAX_CELLS - 1)).expandTowards(0, 1, 0);
    }
}
