package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import eu.teovidal.siliciumcraft.block.display.DisplayBlock;
import eu.teovidal.siliciumcraft.block.display.DisplayBlockEntity;
import eu.teovidal.siliciumcraft.client.rack.RackFace;
import eu.teovidal.siliciumcraft.sim.display.LedMatrix;
import eu.teovidal.siliciumcraft.sim.display.SevenSegment;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;

/**
 * Dessine les LED allumées d'un afficheur, en aplats à pleine lumière : ils se lisent la nuit. Les LED éteintes sont
 * dans la texture du bloc ; un afficheur noir ne coûte rien.
 */
final class DisplayRenderer<T extends DisplayBlockEntity> implements BlockEntityRenderer<T> {

    /** Distance d'affichage, en blocs. */
    private static final int VIEW_DISTANCE = 96;
    /** Avance sur la façade, en blocs, pour ne pas scintiller avec elle. */
    private static final double DEPTH = 0.002;
    private static final double PIXELS = 16.0;
    /** Rouge d'une LED allumée, ARVB. */
    private static final int LIT = 0xFFFF3B28;
    /**
     * Rectangles {u0, v0, u1, v1} des segments a à g et du point, en pixels vus de face, v vers le haut. Repris par
     * {@code art/make_block_textures_phase16.py}, qui les dessine éteints.
     */
    private static final int[][] SEGMENTS = {
            {5, 12, 10, 14}, {10, 9, 12, 12}, {10, 4, 12, 7}, {5, 2, 10, 4},
            {3, 4, 5, 7}, {3, 9, 5, 12}, {5, 7, 10, 9}, {13, 2, 15, 4}};
    /** Côté d'un point de matrice allumé, calé en haut à gauche de sa case de 2 pixels, en pixels. */
    private static final double DOT_SIDE = 1.5;

    private final boolean matrix;

    DisplayRenderer(boolean matrix) {
        this.matrix = matrix;
    }

    @Override
    public void render(T display, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        long shown = display.shown();
        if (shown == 0L || !display.getBlockState().hasProperty(DisplayBlock.FACING)) {
            return;
        }
        Direction front = display.getBlockState().getValue(DisplayBlock.FACING);
        VertexConsumer buffer = buffers.getBuffer(RenderType.textBackground());
        if (matrix) {
            double cell = PIXELS / LedMatrix.SIZE;
            for (int row = 0; row < LedMatrix.SIZE; row++) {
                for (int column = 0; column < LedMatrix.SIZE; column++) {
                    if (LedMatrix.dot(shown, row, column)) {
                        double u = column * cell;
                        double top = PIXELS - row * cell;
                        quad(front, pose, buffer, u, top - DOT_SIDE, u + DOT_SIDE, top);
                    }
                }
            }
        } else {
            for (int segment = 0; segment < SevenSegment.SEGMENTS; segment++) {
                if ((shown >>> segment & 1) != 0) {
                    int[] box = SEGMENTS[segment];
                    quad(front, pose, buffer, box[0], box[1], box[2], box[3]);
                }
            }
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    private static void quad(Direction front, PoseStack pose, VertexConsumer buffer, double u0, double v0, double u1,
                             double v1) {
        vertex(front, pose, buffer, u0, v1);
        vertex(front, pose, buffer, u0, v0);
        vertex(front, pose, buffer, u1, v0);
        vertex(front, pose, buffer, u1, v1);
    }

    private static void vertex(Direction front, PoseStack pose, VertexConsumer buffer, double u, double v) {
        double[] at = RackFace.toBlock(front, u / PIXELS, v / PIXELS, DEPTH);
        buffer.addVertex(pose.last(), (float) at[0], (float) at[1], (float) at[2]).setColor(LIT)
                .setLight(LightTexture.FULL_BRIGHT);
    }
}
