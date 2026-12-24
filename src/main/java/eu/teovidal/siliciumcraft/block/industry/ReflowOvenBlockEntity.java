package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Four à refusion : la pâte fond, et tous les composants d'un panneau sont soudés ensemble. */
final class ReflowOvenBlockEntity extends SolderingTunnelBlockEntity {

    ReflowOvenBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state, SolderHeater.Profile.REFLOW);
    }

    /** Un panneau percé, dont tous les composants sont traversants, n'a pas de pâte à fondre. */
    @Override
    boolean needsHeat(ItemStack panel) {
        return panel.is(ModItems.POPULATED_PANEL.get());
    }

    @Override
    boolean isHeatWanted(SupervisionStationBlockEntity station) {
        return station.activePlans().stream()
                .anyMatch(plan -> plan.parts() != null && !Mounting.surface(plan.parts(), false).isEmpty());
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return needsHeat(panel) ? panel.transmuteCopy(ModItems.ASSEMBLED_PANEL, 1) : panel;
    }
}
