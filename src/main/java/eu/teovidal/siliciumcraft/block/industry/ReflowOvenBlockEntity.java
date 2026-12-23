package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Four à refusion : la pâte des panneaux fond au passage, et tous leurs composants de surface sont soudés. */
final class ReflowOvenBlockEntity extends TunnelMachineBlockEntity {

    ReflowOvenBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state, SolderHeater.Profile.REFLOW);
    }

    @Override
    boolean needsHeat(ItemStack panel) {
        return true;
    }

    @Override
    boolean isHeatWanted(SupervisionStationBlockEntity station) {
        return true;
    }

    /** La soudure est déjà sur le panneau. */
    @Override
    AssemblyStatus supply(ItemStack panel) {
        return AssemblyStatus.READY;
    }

    @Override
    void takeSupply(ItemStack panel) {
        // Rien à prendre.
    }

    @Override
    ItemStack refund(ItemStack panel) {
        return ItemStack.EMPTY;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return panel.transmuteCopy(ModItems.ASSEMBLED_PANEL, 1);
    }
}
