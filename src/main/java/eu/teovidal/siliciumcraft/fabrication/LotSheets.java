package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.MachineRecipe.Input;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Fiches des machines à lots, pour un livre de recettes : un lot complet, et les quantités qu'il consomme. */
final class LotSheets {

    private static final int DOSES = LotProcesses.doses(PodContent.CAPACITY);

    private LotSheets() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param machines les machines de lithographie de l'atelier */
    static List<AssemblyRecipe> all(Block... machines) {
        // Des masques sans nom : la fiche vaut pour tous les plans.
        DesignRef anyDesign = new DesignRef("", MachineRecipes.EXAMPLE_HASH);
        ItemStack blank = ModItems.WAFER.toStack(PodContent.CAPACITY);
        blank.set(ModDataComponents.WAFER, WaferState.blank(ChipYield.NEW_WAFER_DEFECTS));
        List<AssemblyRecipe> sheets = new ArrayList<>(List.of(AssemblyRecipe.recipe(AssemblyKind.POD_LOADER,
                List.of(used(ModItems.WAFER_POD.toStack()), used(blank)),
                pod(WaferState.blank(ChipYield.NEW_WAFER_DEFECTS)))));
        for (Block machine : machines) {
            LotProcesses.opticsTier(new ItemStack(machine)).ifPresent(tier -> {
                ItemStack masks = ModItems.MASK_SET.toStack();
                masks.set(ModDataComponents.MASKS, new MaskSet(anyDesign, tier));
                sheets.add(AssemblyRecipe.recipe(AssemblyKind.PHOTO_CELL, List.of(
                                used(pod(wafer(anyDesign, tier, 0, false))),
                                new Input(List.of(new ItemStack(machine)), true), new Input(List.of(masks), true),
                                used(ModItems.PHOTORESIST.toStack(DOSES))),
                        pod(wafer(anyDesign, tier, 0, true))));
            });
        }
        Lithography tier = Lithography.T1;
        for (ProcessStep.Material material : ProcessStep.Material.values()) {
            int layer = firstLayer(tier, material);
            sheets.add(AssemblyRecipe.recipe(AssemblyKind.PROCESS_CELL,
                    List.of(used(pod(wafer(anyDesign, tier, layer, true))), new Input(choices(material), false)),
                    pod(wafer(anyDesign, tier, layer + 1, false))));
        }
        sheets.add(AssemblyRecipe.recipe(AssemblyKind.WAFER_PROBER, List.of(
                        used(pod(wafer(anyDesign, tier, tier.steps().size(), false))),
                        new Input(List.of(ModItems.LOGIC_PLAN.toStack(), ModItems.MACRO_PLAN.toStack()), true),
                        new Input(List.of(ModItems.DIP_PACKAGE.toStack(), ModItems.QFP_PACKAGE.toStack()), false)),
                ModItems.CHIP.toStack(), ModItems.SILICON_SCRAP.toStack(), ModItems.WAFER_POD.toStack()));
        return sheets;
    }

    private static int firstLayer(Lithography tier, ProcessStep.Material material) {
        List<ProcessStep.Material> materials = tier.steps().stream().map(ProcessStep::material).toList();
        return materials.indexOf(material);
    }

    private static WaferState wafer(DesignRef design, Lithography tier, int stepsDone, boolean exposed) {
        return new WaferState(Optional.of(new MaskSet(design, tier)), stepsDone, exposed,
                ChipYield.NEW_WAFER_DEFECTS);
    }

    private static ItemStack pod(WaferState wafer) {
        ItemStack pod = ModItems.WAFER_POD.toStack();
        WaferPodItem.fill(pod, new PodContent(wafer, PodContent.CAPACITY));
        return pod;
    }

    private static List<ItemStack> choices(ProcessStep.Material material) {
        return switch (material) {
            case GAS -> List.of(ModItems.PROCESS_GAS.toStack(DOSES));
            case N_DOPANT -> of(ModTags.N_DOPANTS);
            case P_DOPANT -> of(ModTags.P_DOPANTS);
            case METAL -> List.of(ModItems.COPPER_WIRE.toStack(DOSES));
        };
    }

    private static List<ItemStack> of(TagKey<Item> tag) {
        return StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false)
                .map(Holder::value).map(item -> new ItemStack(item, DOSES)).toList();
    }

    private static Input used(ItemStack stack) {
        return new Input(List.of(stack), false);
    }
}
