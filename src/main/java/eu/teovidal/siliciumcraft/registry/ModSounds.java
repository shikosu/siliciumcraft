package eu.teovidal.siliciumcraft.registry;

import java.util.EnumMap;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sound.MachineSound;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sons du mod.
 *
 * <p>Notion Minecraft, <b>SoundEvent</b> : ce n'est qu'un nom. Le fichier {@code sounds.json} (écrit par la
 * génération des données) dit quel fichier OGG jouer et quel sous-titre afficher.
 */
public final class ModSounds {

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, SiliciumCraft.MODID);

    private static final Map<MachineSound, DeferredHolder<SoundEvent, SoundEvent>> MACHINES = machines();

    private ModSounds() {
        // Classe utilitaire : pas d'instance.
    }

    private static Map<MachineSound, DeferredHolder<SoundEvent, SoundEvent>> machines() {
        Map<MachineSound, DeferredHolder<SoundEvent, SoundEvent>> events = new EnumMap<>(MachineSound.class);
        for (MachineSound sound : MachineSound.values()) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, sound.id());
            events.put(sound, SOUNDS.register(sound.id(), () -> SoundEvent.createVariableRangeEvent(id)));
        }
        return events;
    }

    public static SoundEvent event(MachineSound sound) {
        return MACHINES.get(sound).get();
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
