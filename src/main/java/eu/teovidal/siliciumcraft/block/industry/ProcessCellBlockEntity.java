package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Îlot de procédés : gravure, dopage ou métallisation d'un lot entier à la fois. */
final class ProcessCellBlockEntity extends PodMachineBlockEntity {

    /** Durée d'une couche, en ticks : la même pour un wafer que pour un lot complet, comme dans un four à lots. */
    private static final double LAYER_TICKS = 500;

    ProcessCellBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    private static Lithography tier(ItemStack pod) {
        return content(pod).wafer().masks().orElseThrow().tier(); // un wafer insolé a ses masques
    }

    private static ProcessStep.Material material(ItemStack pod) {
        return tier(pod).steps().get(content(pod).wafer().stepsDone()).material();
    }

    @Override
    AssemblyStatus prepare(ItemStack pod) {
        ProcessStep.Material material = material(pod);
        if (count(stack -> LotProcesses.isMaterial(stack, material)) < LotProcesses.doses(content(pod).count())) {
            return switch (material) {
                case GAS -> AssemblyStatus.NO_GAS;
                case N_DOPANT -> AssemblyStatus.NO_N_DOPANT;
                case P_DOPANT -> AssemblyStatus.NO_P_DOPANT;
                case METAL -> AssemblyStatus.NO_METAL;
            };
        }
        return readyPod().isEmpty() ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    @Override
    double start(ItemStack pod) {
        ProcessStep.Material material = material(pod);
        consume(stack -> LotProcesses.isMaterial(stack, material), LotProcesses.doses(content(pod).count()));
        return LAYER_TICKS;
    }

    @Override
    ItemStack finish(ItemStack pod) {
        WaferState wafer = content(pod).wafer();
        return withWafer(pod, new WaferState(wafer.masks(), wafer.stepsDone() + 1, false,
                wafer.defects() + addedDefects(tier(pod))));
    }

    /** Une même matière n'occupe qu'un emplacement : un entonnoir plein de gaz ne bloque pas les dopants. */
    @Override
    boolean isWanted(int slot, ItemStack stack) {
        return slot == AssemblyKind.PANEL_SLOT || IntStream.range(AssemblyKind.FIRST_SUPPLY_SLOT, kind().outputSlot())
                .noneMatch(other -> other != slot && ItemStack.isSameItem(stack(other), stack));
    }
}
