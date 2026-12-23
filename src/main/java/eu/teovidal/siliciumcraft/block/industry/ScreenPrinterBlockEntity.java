package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Sérigraphe : étale la pâte à braser sur un panneau percé, à travers le pochoir de son plan. */
final class ScreenPrinterBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée d'un panneau, en ticks (3 s). */
    private static final double PRINT_TICKS = 60;

    ScreenPrinterBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    AssemblyStatus prepare(ItemStack panel) {
        if (!hasStencil(design(panel))) {
            return AssemblyStatus.NO_STENCIL;
        }
        if (stack(AssemblyKind.FIRST_SUPPLY_SLOT).isEmpty()) {
            return AssemblyStatus.NO_PASTE;
        }
        return fits(kind().outputSlot(), finish(panel)) ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    private boolean hasStencil(DesignRef wanted) {
        for (int slot = AssemblyKind.SECOND_SUPPLY_SLOT; slot < kind().outputSlot(); slot++) {
            DesignRef ref = design(stack(slot));
            if (ref != null && ref.fingerprint().equals(wanted.fingerprint())) {
                return true;
            }
        }
        return false;
    }

    @Override
    double start(ItemStack panel) {
        items().extractItem(AssemblyKind.FIRST_SUPPLY_SLOT, 1, false);
        SupervisionStationBlockEntity station = supervisor().get(level);
        if (station != null) {
            station.panelStarted(design(panel).fingerprint(), boards(panel));
        }
        return PRINT_TICKS;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return panel.transmuteCopy(ModItems.PASTED_PANEL, 1);
    }

    /** La pâte est prise au début du cycle : interrompu, il la rend avec le panneau. */
    @Override
    void dropContents() {
        if (isBusy()) {
            drop(ModItems.SOLDER_PASTE.toStack());
        }
        super.dropContents();
    }

    /** C'est ici que la ligne commence : le poste y arrête la commande une fois le compte lancé. */
    @Override
    boolean isAuthorized(SupervisionStationBlockEntity station, DesignRef design) {
        return station.mayStart(design.fingerprint());
    }

    /** Un seul pochoir par plan. */
    @Override
    boolean isWanted(int slot, ItemStack stack) {
        return slot < AssemblyKind.SECOND_SUPPLY_SLOT || design(stack) != null && !hasStencil(design(stack));
    }
}
