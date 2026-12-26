package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.grid.BreakerCurve;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Disjoncteur posé : calibre, image thermique du bilame et état déclenché. Comme un câble, il n'a pas de
 * ticker : c'est le réseau qui fait évoluer son bilame, avant de faire fondre quoi que ce soit.
 */
public class CircuitBreakerBlockEntity extends GridBlockEntity {

    /** Calibres proposés, en ampères ; {@link #DEFAULT_RATING} est celui d'un disjoncteur neuf. */
    private static final int[] RATINGS_A = {6, 10, 16, 32};
    private static final int DEFAULT_RATING = 2;

    private static final String RATING_KEY = "rating_a";
    private static final String HEAT_KEY = "thermal";
    private static final String TRIPPED_KEY = "tripped";

    private int ratingIndex = DEFAULT_RATING;
    /** Image thermique, sans unité (voir {@link BreakerCurve}). */
    private double heat;
    private boolean tripped;

    public CircuitBreakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CIRCUIT_BREAKER.get(), pos, state);
    }

    public int ratingA() {
        return RATINGS_A[ratingIndex];
    }

    public double heat() {
        return heat;
    }

    public boolean isTripped() {
        return tripped;
    }

    private boolean isClosed() {
        return getBlockState().getValue(CircuitBreakerBlock.CLOSED);
    }

    /** @return vrai si le bilame peut évoluer ou le déclencheur agir */
    public boolean needsThermalUpdate() {
        return heat > 0.0 || isClosed() && currentA() != 0.0;
    }

    /**
     * Avance le bilame d'un pas de temps.
     *
     * @return vrai s'il faut déclencher
     */
    public boolean updateThermal(double timeStepS) {
        double amps = isClosed() ? Math.abs(currentA()) : 0.0;
        double newHeat = BreakerCurve.heatAfter(heat, amps, ratingA(), timeStepS);
        if (newHeat != heat) {
            heat = newHeat;
            markChunkUnsaved();
        }
        return isClosed() && BreakerCurve.trips(heat, amps, ratingA());
    }

    /** Ouvre sur défaut : manette basse, signal au comparateur. */
    public void trip() {
        // isLoaded : ne jamais faire recharger un chunk en cours de déchargement.
        if (isRemoved() || !isClosed() || !level.isLoaded(worldPosition)) {
            return;
        }
        tripped = true;
        // Un déclenchement magnétique est immédiat : le bilame est aussi laissé chaud, comme après un thermique.
        heat = Math.max(heat, BreakerCurve.TRIP_HEAT);
        setClosed(false);
        CircuitBreakerBlock.tripSound(level, worldPosition);
    }

    /** Baisse la manette à la main. */
    void open() {
        setClosed(false);
    }

    /** Réarme. @return faux si le bilame est encore trop chaud */
    boolean close() {
        if (heat > BreakerCurve.REARM_HEAT) {
            return false;
        }
        tripped = false;
        setClosed(true);
        return true;
    }

    void selectNextRating() {
        ratingIndex = (ratingIndex + 1) % RATINGS_A.length;
        markChunkUnsaved();
        // Aucun recalcul du réseau : le calibre ne change rien au circuit, seulement au déclencheur.
    }

    private void setClosed(boolean closed) {
        markChunkUnsaved();
        // UPDATE_KNOWN_SHAPE : les bras des câbles ne changent pas. Le changement de prise arrière fait
        // reconstruire le réseau par GridBlockEntity.setBlockState.
        level.setBlock(worldPosition, getBlockState().setValue(CircuitBreakerBlock.CLOSED, closed),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(RATING_KEY, ratingA());
        tag.putDouble(HEAT_KEY, heat);
        tag.putBoolean(TRIPPED_KEY, tripped);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ratingIndex = DEFAULT_RATING; // valeur par défaut si le calibre sauvegardé n'existe pas
        for (int i = 0; i < RATINGS_A.length; i++) {
            if (RATINGS_A[i] == tag.getInt(RATING_KEY)) {
                ratingIndex = i;
            }
        }
        heat = Math.max(0.0, tag.getDouble(HEAT_KEY));
        tripped = tag.getBoolean(TRIPPED_KEY);
    }
}
