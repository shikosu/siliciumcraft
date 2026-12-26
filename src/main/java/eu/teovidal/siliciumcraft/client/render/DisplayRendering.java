package eu.teovidal.siliciumcraft.client.render;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Déclare les rendus des afficheurs. */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
final class DisplayRendering {

    private DisplayRendering() {
        // Classe utilitaire : pas d'instance.
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.SEVEN_SEGMENT.get(),
                context -> new DisplayRenderer<>(false));
        event.registerBlockEntityRenderer(ModBlockEntities.LED_MATRIX.get(), context -> new DisplayRenderer<>(true));
    }
}
