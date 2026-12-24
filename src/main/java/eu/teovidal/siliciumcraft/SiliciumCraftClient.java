package eu.teovidal.siliciumcraft;

import eu.teovidal.siliciumcraft.client.screen.AssemblyScreen;
import eu.teovidal.siliciumcraft.client.screen.CertificationBenchScreen;
import eu.teovidal.siliciumcraft.client.screen.ChassisScreen;
import eu.teovidal.siliciumcraft.client.screen.CombustionGeneratorScreen;
import eu.teovidal.siliciumcraft.client.screen.HoistDockScreen;
import eu.teovidal.siliciumcraft.client.screen.MachineScreen;
import eu.teovidal.siliciumcraft.client.screen.RoboticArmScreen;
import eu.teovidal.siliciumcraft.client.screen.SupervisionScreen;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialPlugin;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * Point d'entrée <b>client seulement</b> : cette classe n'est jamais chargée sur
 * un serveur dédié. C'est donc ici (et dans le paquetage {@code client/}) que
 * pourra vivre tout code qui touche à l'écran, au rendu ou aux touches.
 *
 * <p>Le serveur ne doit jamais référencer cette classe (règle d'architecture :
 * le serveur fait autorité, le client n'est qu'un affichage).
 */
@Mod(value = SiliciumCraft.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
public class SiliciumCraftClient {

    /**
     * Abonnement automatique grâce à {@code @EventBusSubscriber} : toute méthode
     * {@code static} annotée {@code @SubscribeEvent} est branchée sur le bus.
     */
    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        SiliciumCraft.LOGGER.info("SiliciumCraft : initialisation client");
        PonderIndex.addPlugin(new TutorialPlugin());
    }

    /** Associe chaque type de menu à l'écran qui l'affiche. */
    @SubscribeEvent
    static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.MACHINE.get(), MachineScreen::new);
        event.register(ModMenus.CHASSIS.get(), ChassisScreen::new);
        event.register(ModMenus.CERTIFICATION_BENCH.get(), CertificationBenchScreen::new);
        event.register(ModMenus.COMBUSTION_GENERATOR.get(), CombustionGeneratorScreen::new);
        event.register(ModMenus.ROBOTIC_ARM.get(), RoboticArmScreen::new);
        event.register(ModMenus.ASSEMBLY.get(), AssemblyScreen::new);
        event.register(ModMenus.HOIST_DOCK.get(), HoistDockScreen::new);
        event.register(ModMenus.SUPERVISION.get(), SupervisionScreen::new);
    }
}
