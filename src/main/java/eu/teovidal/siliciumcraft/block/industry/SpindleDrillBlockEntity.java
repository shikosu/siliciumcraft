package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Perceuse multibroche : panneau gravé → panneau percé. Les panneaux identiques se percent en pile, comme sur une vraie
 * perceuse de circuits imprimés : jusqu'à quatre à la fois, dans le même temps qu'un seul.
 */
final class SpindleDrillBlockEntity extends AssemblyMachineBlockEntity {

    private static final int STACK_PANELS = 4;
    /** Durée d'un perçage, en ticks (10 s), comme la perceuse de l'atelier. */
    private static final double DRILL_TICKS = 200;

    SpindleDrillBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    int batchLimit() {
        return STACK_PANELS;
    }

    @Override
    AssemblyStatus prepare(ItemStack panels) {
        return fits(kind().outputSlot(), finish(panels)) ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    @Override
    double start(ItemStack panels) {
        return DRILL_TICKS;
    }

    @Override
    ItemStack finish(ItemStack panels) {
        return panels.transmuteCopy(ModItems.DRILLED_PANEL, panels.getCount());
    }
}
