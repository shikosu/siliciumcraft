package eu.teovidal.siliciumcraft.registry;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.menu.AssemblyMenu;
import eu.teovidal.siliciumcraft.menu.CertificationBenchMenu;
import eu.teovidal.siliciumcraft.menu.ChassisMenu;
import eu.teovidal.siliciumcraft.menu.CombustionGeneratorMenu;
import eu.teovidal.siliciumcraft.menu.HoistDockMenu;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.menu.RoboticArmMenu;
import eu.teovidal.siliciumcraft.menu.SupervisionMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Types de menus du mod. */
public final class ModMenus {

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SiliciumCraft.MODID);

    /** IMenuTypeExtension : permet au serveur d'envoyer des données à l'ouverture (le type de machine). */
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> MACHINE =
            MENUS.register("machine", () -> IMenuTypeExtension.create(MachineMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CombustionGeneratorMenu>> COMBUSTION_GENERATOR =
            MENUS.register("combustion_generator", () -> IMenuTypeExtension.create(CombustionGeneratorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ChassisMenu>> CHASSIS =
            MENUS.register("chassis", () -> IMenuTypeExtension.create(ChassisMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CertificationBenchMenu>> CERTIFICATION_BENCH =
            MENUS.register("certification_bench", () -> IMenuTypeExtension.create(CertificationBenchMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RoboticArmMenu>> ROBOTIC_ARM =
            MENUS.register("robotic_arm", () -> IMenuTypeExtension.create(RoboticArmMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AssemblyMenu>> ASSEMBLY =
            MENUS.register("assembly", () -> IMenuTypeExtension.create(AssemblyMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SupervisionMenu>> SUPERVISION =
            MENUS.register("supervision", () -> IMenuTypeExtension.create(SupervisionMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<HoistDockMenu>> HOIST_DOCK =
            MENUS.register("hoist_dock", () -> IMenuTypeExtension.create(HoistDockMenu::new));

    private ModMenus() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod. */
    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
