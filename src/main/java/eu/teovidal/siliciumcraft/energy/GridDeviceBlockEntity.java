package eu.teovidal.siliciumcraft.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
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
     * À redéfinir par un appareil qui <b>fournit</b> de l'énergie et fait ses comptes (durée de
     * rotation, FE payés) dans son ticker. Dans un chunk chargé mais non simulé, ce ticker ne
     * tourne pas : sans ce signalement, la source débiterait sans fin et sans rien payer.
     *
     * @return vrai si l'appareil doit être débranché tant que son ticker ne tourne pas
     */
    protected boolean needsTickingToSupply() {
        return false;
    }

    /**
     * Même condition que celle du jeu pour appeler un ticker (voir
     * {@code LevelChunk.isTicking}), hors « /tick freeze » qui arrête aussi les consommateurs.
     */
    protected final boolean isSimulated() {
        return level instanceof ServerLevel serverLevel
                && serverLevel.getWorldBorder().isWithinBounds(worldPosition)
                && serverLevel.shouldTickBlocksAt(worldPosition)
                && serverLevel.areEntitiesLoaded(ChunkPos.asLong(worldPosition));
    }

    /** @return vrai si le réseau peut compter sur cette source (toujours vrai pour une charge) */
    final boolean canSupply() {
        return !needsTickingToSupply() || isSimulated();
    }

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
