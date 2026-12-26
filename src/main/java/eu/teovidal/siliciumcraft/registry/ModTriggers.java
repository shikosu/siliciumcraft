package eu.teovidal.siliciumcraft.registry;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.progression.MilestoneTrigger;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Déclencheurs de progrès du mod. */
public final class ModTriggers {

    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, SiliciumCraft.MODID);

    public static final DeferredHolder<CriterionTrigger<?>, MilestoneTrigger> MILESTONE =
            TRIGGERS.register("milestone", MilestoneTrigger::new);

    private ModTriggers() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        TRIGGERS.register(modEventBus);
    }
}
