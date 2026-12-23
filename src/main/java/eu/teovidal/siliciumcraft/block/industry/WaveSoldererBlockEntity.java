package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Machine à vague : le dessous des panneaux frôle une vague de soudure en fusion, qui remplit les trous autour
 * des pattes. Une barre de soudure recharge le bain à chaque panneau soudé.
 *
 * <p>Un panneau sans composant traversant la traverse sans rien consommer, même à froid.
 */
final class WaveSoldererBlockEntity extends TunnelMachineBlockEntity {

    /** Plan du dernier panneau à souder qui s'est présenté : la commande en amènera d'autres. */
    @Nullable
    private DesignRef solderedDesign;

    WaveSoldererBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state, SolderHeater.Profile.WAVE);
    }

    @Override
    boolean needsHeat(ItemStack panel) {
        return panel.is(ModItems.INSERTED_PANEL.get());
    }

    /**
     * Une ligne qui ne fait que des cartes sans composant traversant ne chauffe pas ce bain pour rien. Les petites
     * puces, elles, sont en QFP ou en DIP selon la placeuse : le premier panneau à souder d'un plan le dit.
     */
    @Override
    boolean isHeatWanted(SupervisionStationBlockEntity station) {
        ItemStack next = stack(AssemblyKind.PANEL_SLOT);
        if (needsHeat(next)) {
            solderedDesign = design(next);
            return true;
        }
        return station.activePlans().stream().anyMatch(plan -> plan.parts() != null
                && (!Mounting.throughHole(plan.parts(), false).isEmpty() || isSoldered(plan)));
    }

    private boolean isSoldered(Plan plan) {
        return solderedDesign != null && solderedDesign.fingerprint().equals(plan.fingerprint());
    }

    @Override
    AssemblyStatus supply(ItemStack panel) {
        return needsHeat(panel) && stack(AssemblyKind.FIRST_SUPPLY_SLOT).isEmpty() ? AssemblyStatus.NO_SOLDER
                : AssemblyStatus.READY;
    }

    @Override
    void takeSupply(ItemStack panel) {
        if (needsHeat(panel)) {
            items().extractItem(AssemblyKind.FIRST_SUPPLY_SLOT, 1, false);
        }
    }

    @Override
    ItemStack refund(ItemStack panel) {
        return needsHeat(panel) ? ModItems.SOLDER_BAR.toStack() : ItemStack.EMPTY;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return needsHeat(panel) ? panel.transmuteCopy(ModItems.WAVE_SOLDERED_PANEL, 1) : panel;
    }
}
