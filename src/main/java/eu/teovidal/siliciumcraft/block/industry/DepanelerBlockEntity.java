package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Dépaneleuse : découpe un panneau soudé en ses cartes, les mêmes que celles de la station de soudure. */
final class DepanelerBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée d'un panneau, en ticks (2 s). */
    private static final double CUT_TICKS = 40;

    /** Plan porté par le dernier panneau vu ; long à lire, on le garde. */
    @Nullable
    private Plan plan;

    DepanelerBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    AssemblyStatus prepare(ItemStack panel) {
        ItemStack cards = finish(panel);
        if (cards.isEmpty()) {
            return AssemblyStatus.BLANK_PANEL;
        }
        if (panel.is(ModItems.ASSEMBLED_PANEL.get()) && plan.parts() != null
                && !Mounting.throughHole(plan.parts(), isMarkedDip(panel)).isEmpty()) {
            return AssemblyStatus.THROUGH_HOLE;
        }
        return fits(kind().outputSlot(), cards) ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    @Override
    double start(ItemStack panel) {
        return CUT_TICKS;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        if (plan == null || !plan.isFrom(panel)) {
            plan = Plan.read(panel);
        }
        return plan == null ? ItemStack.EMPTY
                : plan.design().map(design -> BoardStacks.card(design, boards(panel))).orElse(ItemStack.EMPTY);
    }

    @Override
    AssemblyStatus process(ItemStack panel) {
        AssemblyStatus result = super.process(panel);
        if (result == AssemblyStatus.WORKING && progress + EPSILON_TICKS >= duration) {
            SupervisionStationBlockEntity station = supervisor().get(level);
            if (station != null) {
                station.boardsFinished(design(panel).fingerprint(), boards(panel));
            }
        }
        return result;
    }
}
