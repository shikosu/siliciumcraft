package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe.Input;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Fiche d'une machine de la ligne de montage, pour un livre de recettes. Tout y dépend du plan du joueur : les
 * fiches montrent les étapes, pas les quantités.
 *
 * @param note précision, en une ou deux lignes
 */
public record AssemblyRecipe(AssemblyKind kind, List<Input> inputs, List<ItemStack> results, Component note) {

    public static final String NOTE_PREFIX = "recipe.siliciumcraft.assembly.";

    public AssemblyRecipe {
        inputs = List.copyOf(inputs);
        results = List.copyOf(results);
    }

    /** @return les étapes, dans l'ordre de la ligne */
    public static List<AssemblyRecipe> all() {
        List<ItemStack> plans = List.of(ModItems.SCHEMATIC_PLAN.toStack(), ModItems.LOGIC_PLAN.toStack());
        List<ItemStack> reels = MachineRecipes.all().stream().flatMap(recipe -> recipe.results().stream())
                .filter(stack -> stack.is(ModItems.COMPONENT_REEL.get())).toList();
        List<ItemStack> throughHole = ModItems.components().stream()
                .filter(item -> Mounting.isThroughHole(item.getId().getPath())).map(DeferredItem::toStack).toList();
        List<AssemblyRecipe> boards = List.of(
                recipe(AssemblyKind.ETCHING_LINE,
                        List.of(used(ModItems.COPPER_CLAD_PANEL.toStack()), new Input(plans, true)),
                        ModItems.ETCHED_PANEL.toStack()),
                recipe(AssemblyKind.SPINDLE_DRILL, List.of(used(ModItems.ETCHED_PANEL.toStack())),
                        ModItems.DRILLED_PANEL.toStack()),
                recipe(AssemblyKind.SCREEN_PRINTER, List.of(used(ModItems.DRILLED_PANEL.toStack()),
                                used(ModItems.SOLDER_PASTE.toStack()),
                                new Input(List.of(ModItems.STENCIL.toStack()), true)),
                        ModItems.PASTED_PANEL.toStack()),
                recipe(AssemblyKind.PICK_AND_PLACE, List.of(used(ModItems.PASTED_PANEL.toStack()),
                                new Input(plans, true), new Input(reels, false)),
                        ModItems.POPULATED_PANEL.toStack(), ModItems.EMPTY_REEL.toStack()),
                recipe(AssemblyKind.REFLOW_OVEN, List.of(used(ModItems.POPULATED_PANEL.toStack())),
                        ModItems.ASSEMBLED_PANEL.toStack()),
                recipe(AssemblyKind.INSERTER, List.of(
                                new Input(List.of(ModItems.ASSEMBLED_PANEL.toStack(), ModItems.DRILLED_PANEL.toStack()),
                                        false),
                                new Input(plans, true), new Input(throughHole, false)),
                        ModItems.INSERTED_PANEL.toStack()),
                recipe(AssemblyKind.WAVE_SOLDERER, List.of(used(ModItems.INSERTED_PANEL.toStack()),
                                used(ModItems.SOLDER_BAR.toStack())),
                        ModItems.WAVE_SOLDERED_PANEL.toStack()),
                recipe(AssemblyKind.DEPANELER, List.of(new Input(List.of(ModItems.ASSEMBLED_PANEL.toStack(),
                                ModItems.WAVE_SOLDERED_PANEL.toStack()), false)),
                        ModItems.PCB.toStack()));
        return Stream.of(SeriesRecipe.all().stream().map(AssemblyRecipe::series), boards.stream(),
                LotSheets.all(ModBlocks.fabricationMachines()).stream()).flatMap(sheets -> sheets).toList();
    }

    private static AssemblyRecipe series(SeriesRecipe recipe) {
        List<Input> inputs = new ArrayList<>(List.of(new Input(List.of(new ItemStack(recipe.product())), true),
                used(ModItems.EMPTY_REEL.toStack())));
        recipe.materials().forEach(material -> inputs.add(new Input(material.choices().get(), false)));
        return recipe(recipe.line(), inputs,
                ComponentReelItem.of(new ReelContent(recipe.product(), ReelContent.CAPACITY)));
    }

    static AssemblyRecipe recipe(AssemblyKind kind, List<Input> inputs, ItemStack... results) {
        return new AssemblyRecipe(kind, inputs, List.of(results),
                Component.translatable(NOTE_PREFIX + kind.getSerializedName()));
    }

    private static Input used(ItemStack stack) {
        return new Input(List.of(stack), false);
    }
}
