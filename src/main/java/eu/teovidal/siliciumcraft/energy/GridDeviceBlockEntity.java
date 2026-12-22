package eu.teovidal.siliciumcraft.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Appareil branché au réseau (source ou charge), par opposition au câble. */
public abstract class GridDeviceBlockEntity extends GridBlockEntity {

    protected GridDeviceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** @return ce que l'appareil présente au réseau maintenant */
    public abstract GridTerminal terminal();

    /**
     * Reçoit le résultat du solveur, sur le fil serveur. À redéfinir pour réagir.
     *
     * @param voltageV tension à la prise, en volts
     * @param currentA courant débité (source) ou absorbé (charge), en ampères
     */
    protected void onGridSolved(double voltageV, double currentA) {
        setMeasurement(voltageV, currentA);
    }

    /**
     * À appeler dès que {@link #terminal()} change : le réseau sera recalculé à la fin du
     * tick. Sans cet appel il ne l'est pas, puisqu'il n'est jamais recalculé sans raison.
     */
    protected final void terminalChanged() {
        if (level instanceof ServerLevel serverLevel) {
            GridManager.get(serverLevel).valuesChanged(worldPosition);
        }
    }

    /**
     * Lecture des données sauvegardées. {@code level} est encore nul au chargement d'un
     * chunk ; il ne l'est pas avec la commande {@code /data}, qui modifie un appareil déjà
     * en service.
     */
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        terminalChanged();
    }
}
