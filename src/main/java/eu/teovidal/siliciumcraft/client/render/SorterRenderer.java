package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/** Un aiguillage se dessine comme un convoyeur ; le jeu veut seulement un rendu par type exact. */
record SorterRenderer(ConveyorRenderer conveyor) implements BlockEntityRenderer<ConveyorSorterBlockEntity> {

    @Override
    public void render(ConveyorSorterBlockEntity sorter, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        conveyor.render(sorter, partialTick, pose, buffers, light, overlay);
    }
}
