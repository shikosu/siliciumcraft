package eu.teovidal.siliciumcraft.recipe;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Page d'explication d'un item dans un livre de recettes, pour ce qu'une grille de fabrication ne montre
 * pas : dessiner un plan, inventer une porte, programmer une bande.
 *
 * @param items les items qui partagent cette page
 * @param text  l'explication
 */
public record ItemGuide(List<ItemStack> items, Component text) {

    public static final String PREFIX = "guide.siliciumcraft.";

    /** @return toutes les pages */
    public static List<ItemGuide> all() {
        return List.of(
                page("schematic_plan", ModItems.SCHEMATIC_PLAN),
                page("invention_sheet", ModItems.INVENTION_SHEET),
                page("logic_plan", ModItems.LOGIC_PLAN),
                page("macro_plan", ModItems.MACRO_PLAN),
                page("program_tape", ModItems.PROGRAM_TAPE),
                page("panels", ModItems.LAMINATE_PANEL, ModItems.COPPER_CLAD_PANEL, ModItems.ETCHED_PANEL,
                        ModItems.DRILLED_PANEL),
                page("lots", ModItems.WAFER_POD, ModItems.POD_LOADER, ModItems.PHOTO_CELL, ModItems.PROCESS_CELL,
                        ModItems.WAFER_PROBER, ModItems.CEILING_RAIL, ModItems.HOIST_DOCK),
                page("cards", ModItems.CPU_CARD, ModItems.RAM_CARD, ModItems.ROM_CARD),
                page("displays", ModItems.SEVEN_SEGMENT, ModItems.LED_MATRIX),
                page("rack_module", ModItems.RACK_MODULE),
                page("audio", ModItems.AUDIO_RACK, ModItems.AUDIO_SPEAKER, ModItems.AUDIO_KEYBOARD,
                        ModItems.AUDIO_CABLE),
                new ItemGuide(List.of(ModItems.WAFER.toStack()), Component.translatable(PREFIX + "wafer",
                        Lithography.T1.steps().size(), Lithography.T2.steps().size(),
                        Lithography.T3.steps().size())));
    }

    private static ItemGuide page(String name, DeferredItem<?>... items) {
        return new ItemGuide(List.of(items).stream().map(DeferredItem::toStack).toList(),
                Component.translatable(PREFIX + name));
    }
}
