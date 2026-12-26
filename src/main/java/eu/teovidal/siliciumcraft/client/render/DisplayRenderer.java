package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import eu.teovidal.siliciumcraft.block.display.DisplayBlock;
import eu.teovidal.siliciumcraft.block.display.DisplayBlockEntity;
import eu.teovidal.siliciumcraft.sim.display.LedMatrix;
import eu.teovidal.siliciumcraft.sim.display.SevenSegment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Dessine les LED allumées d'un afficheur, en aplats à pleine lumière : ils se lisent la nuit. Les LED éteintes sont
 * dans la texture du bloc ; un afficheur noir ne coûte rien.
 */
final class DisplayRenderer<T extends DisplayBlockEntity> implements BlockEntityRenderer<T> {

    /** Distance d'affichage, en blocs. */
    private static final int VIEW_DISTANCE = 96;
    /** Avance minimale sur la façade, en blocs. */
    private static final double DEPTH = 0.002;
    /** Avance ajoutée par bloc de distance : la précision de profondeur baisse de loin, sinon les LED scintillent. */
    private static final double DEPTH_PER_BLOCK = 0.0004;
    private static final double PIXELS = 16.0;
    /** Rouge d'une LED allumée, ARVB. */
    private static final int LIT = 0xFFFF3B28;
    /**
     * Rectangles {u0, v0, u1, v1} des segments a à g et du point, en pixels vus de face, v vers le haut. Repris par
     * {@code art/make_block_textures_displays.py}, qui les dessine éteints.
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
        double depth = DEPTH;
        Minecraft minecraft = Minecraft.getInstance();
        // Dans un tutoriel, la caméra du joueur n'a pas de sens : le monde n'est pas le sien.
        if (display.getLevel() == minecraft.level) {
            Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
            BlockPos pos = display.getBlockPos();
            double dx = camera.x - pos.getX() - 0.5;
            double dy = camera.y - pos.getY() - 0.5;
            double dz = camera.z - pos.getZ() - 0.5;
            if (dx * front.getStepX() + dz * front.getStepZ() <= 0.5) {
                return; // vue de dos ou de profil : la façade est cachée
            }
            depth += DEPTH_PER_BLOCK * Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        Quads quads = new Quads(front, pose.last(), buffers.getBuffer(RenderType.textBackground()), depth);
        if (matrix) {
            double cell = PIXELS / LedMatrix.SIZE;
            for (int row = 0; row < LedMatrix.SIZE; row++) {
                for (int column = 0; column < LedMatrix.SIZE; column++) {
                    if (LedMatrix.dot(shown, row, column)) {
                        double u = column * cell;
                        double top = PIXELS - row * cell;
                        quads.draw(u, top - DOT_SIDE, u + DOT_SIDE, top);
                    }
                }
            }
        } else {
            for (int segment = 0; segment < SevenSegment.SEGMENTS; segment++) {
                if ((shown >>> segment & 1) != 0) {
                    int[] box = SEGMENTS[segment];
                    quads.draw(box[0], box[1], box[2], box[3]);
                }
            }
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    /** Rectangles de la façade, en pixels : un objet par afficheur dessiné, aucun par LED. */
    private record Quads(Direction front, PoseStack.Pose pose, VertexConsumer buffer, double depth) {

        void draw(double u0, double v0, double u1, double v1) {
            vertex(u0, v1);
            vertex(u0, v0);
            vertex(u1, v0);
            vertex(u1, v1);
        }

        /** u vers la droite de qui regarde la façade, v vers le haut. */
        private void vertex(double u, double v) {
            Direction right = front.getCounterClockWise();
            double across = u / PIXELS - 0.5;
            double out = 0.5 + depth;
            buffer.addVertex(pose, (float) (0.5 + front.getStepX() * out + right.getStepX() * across),
                    (float) (v / PIXELS), (float) (0.5 + front.getStepZ() * out + right.getStepZ() * across))
                    .setColor(LIT).setLight(LightTexture.FULL_BRIGHT);
        }
    }
}
