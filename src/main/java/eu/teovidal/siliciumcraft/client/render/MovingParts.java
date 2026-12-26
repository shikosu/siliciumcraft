package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Pièces mobiles des machines : des modèles qu'aucun bloc ne cite, dessinés à la main. */
final class MovingParts {

    static final ModelResourceLocation POD_CLOSED = part("wafer_pod_closed");
    static final ModelResourceLocation POD_EMPTY = part("wafer_pod_empty");

    private MovingParts() {
        // Classe utilitaire : pas d'instance.
    }

    static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(
                ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "block/" + name));
    }

    /** @return le modèle de cette boîte, pleine ou vide */
    static ModelResourceLocation pod(ItemStack stack) {
        return stack.has(ModDataComponents.POD) ? POD_CLOSED : POD_EMPTY;
    }

    static void draw(BlockRenderDispatcher blocks, ModelResourceLocation model, PoseStack pose,
                     MultiBufferSource buffers, int light, int overlay) {
        blocks.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                Minecraft.getInstance().getModelManager().getModel(model), 1, 1, 1, light, overlay);
    }
}
