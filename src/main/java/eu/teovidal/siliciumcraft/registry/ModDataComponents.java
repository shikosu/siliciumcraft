package eu.teovidal.siliciumcraft.registry;

import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data components du mod.
 *
 * <p>Notion Minecraft, <b>data component</b> : une donnée typée accrochée à une pile d'items
 * ({@code ItemStack}). {@code persistent} dit comment la sauvegarder, {@code networkSynchronized}
 * comment l'envoyer au client. Sa valeur doit être immuable et avoir {@code equals} : un record.
 */
public final class ModDataComponents {

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, SiliciumCraft.MODID);

    /** Schéma dessiné sur un plan électronique. Absent : plan vierge. */
    public static final Supplier<DataComponentType<SchematicDesign>> SCHEMATIC =
            COMPONENTS.registerComponentType("schematic", builder -> builder
                    .persistent(SchematicCodecs.CODEC)
                    .networkSynchronized(SchematicCodecs.STREAM_CODEC)
                    .cacheEncoding());

    /** Invention décrite par une fiche. Absent : fiche vierge. */
    public static final Supplier<DataComponentType<Invention>> INVENTION =
            COMPONENTS.registerComponentType("invention", builder -> builder
                    .persistent(Invention.CODEC)
                    .networkSynchronized(Invention.STREAM_CODEC));

    /** Circuit dessiné sur un plan logique. Absent : plan vierge. */
    public static final Supplier<DataComponentType<LogicDesign>> LOGIC =
            COMPONENTS.registerComponentType("logic", builder -> builder
                    .persistent(LogicCodecs.CODEC)
                    .networkSynchronized(LogicCodecs.STREAM_CODEC)
                    .cacheEncoding());

    private ModDataComponents() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        COMPONENTS.register(modEventBus);
    }
}
