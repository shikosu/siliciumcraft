package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlockEntity;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Dessine les pièces d'un convoyeur et les filtres d'un aiguillage.
 *
 * <p>Notion Minecraft, <b>BlockEntityRenderer</b> : le modèle d'un bloc est figé ; ce qui bouge est
 * redessiné ici à chaque image. {@code partialTick} est la part écoulée du tick en cours (0 à 1), qui
 * permet un mouvement fluide alors que le jeu ne calcule que 20 positions par seconde.
 */
final class ConveyorRenderer implements BlockEntityRenderer<ConveyorBlockEntity> {

    private static final float FILTER_SCALE = 0.25F;
    /** Hauteur du centre des plaques de filtre, et leur distance au centre du bloc. */
    private static final double FILTER_Y = 9.0 / 16.0;
    private static final double FILTER_OUT = 0.505;
    /** Icônes du dessus : à peine au-dessus de la bande, près du bord. */
    private static final double FILTER_TOP_Y = ConveyorBlock.SURFACE + 0.01;
    private static final double FILTER_TOP_OUT = 0.34;
    /** Un bloc dessiné en perspective s'aplatit contre sa plaque. */
    private static final float FILTER_FLATNESS = 0.01F;

    private final ItemRenderer items;

    ConveyorRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(ConveyorBlockEntity conveyor, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Direction facing = conveyor.getBlockState().getValue(ConveyorBlock.FACING);
        List<Belt.Piece<ItemStack>> pieces = conveyor.belt().pieces();
        double limit = conveyor.stop();
        for (Belt.Piece<ItemStack> piece : pieces) {
            // Le tick suivant déplacera la pièce de cette distance : on en montre déjà une part.
            double position = Math.max(piece.position(),
                    Math.min(limit, piece.position() + conveyor.stepPerTick() * partialTick));
            limit = position - Belt.SPACING;
            Vec3 at = path(conveyor, facing, piece.entry(), position);
            pose.pushPose();
            pose.translate(at.x, ConveyorBlock.SURFACE, at.z);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            BeltItems.draw(piece.load(), pose, buffers, light, overlay, conveyor.getLevel());
            pose.popPose();
        }
        if (conveyor instanceof ConveyorSorterBlockEntity sorter) {
            filters(sorter, pose, buffers, light, overlay);
        }
    }

    /** @return la position d'une pièce dans le bloc, vue de dessus */
    private static Vec3 path(ConveyorBlockEntity conveyor, Direction facing, Belt.Entry entry, double position) {
        Direction from = switch (entry) {
            case BACK -> facing.getOpposite();
            case LEFT -> facing.getCounterClockWise();
            case RIGHT -> facing.getClockWise();
        };
        Vec3 center = new Vec3(0.5, 0, 0.5);
        Vec3 start = center.add(Vec3.atLowerCornerOf(from.getNormal()).scale(0.5));
        Direction exit = conveyor.exit();
        Vec3 end = center.add(Vec3.atLowerCornerOf((exit == null ? facing : exit).getNormal()).scale(0.5));
        if (conveyor instanceof ConveyorSorterBlockEntity) { // jusqu'au centre, puis vers la sortie
            return position < Belt.MIDDLE ? start.lerp(center, position / Belt.MIDDLE)
                    : center.lerp(end, (position - Belt.MIDDLE) / Belt.MIDDLE);
        }
        // Courbe de Bézier passant près du centre ; en ligne droite, elle se réduit à un segment.
        return start.lerp(center, position).lerp(center.lerp(end, position), position);
    }

    /** Chaque filtre se voit sur le côté de sa sortie, et sur le dessus : un convoyeur voisin cache le côté. */
    private void filters(ConveyorSorterBlockEntity sorter, PoseStack pose, MultiBufferSource buffers, int light,
                         int overlay) {
        for (int i = 0; i < ConveyorSorterBlockEntity.EXITS; i++) {
            ItemStack filter = sorter.filter(i);
            if (filter.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - sorter.exit(i).toYRot())); // la sortie est au nord
            pose.pushPose();
            pose.translate(0, FILTER_Y, -FILTER_OUT);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            icon(sorter, filter, pose, buffers, light, overlay);
            pose.popPose();
            pose.translate(0, FILTER_TOP_Y, -FILTER_TOP_OUT);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            icon(sorter, filter, pose, buffers, light, overlay);
            pose.popPose();
        }
    }

    /** Dessine un objet comme dans un inventaire, presque plat, face à +z. */
    private void icon(ConveyorSorterBlockEntity sorter, ItemStack filter, PoseStack pose, MultiBufferSource buffers,
                      int light, int overlay) {
        pose.scale(FILTER_SCALE, FILTER_SCALE, FILTER_FLATNESS);
        items.renderStatic(filter, ItemDisplayContext.GUI, light, overlay, pose, buffers, sorter.getLevel(), 0);
    }
}
