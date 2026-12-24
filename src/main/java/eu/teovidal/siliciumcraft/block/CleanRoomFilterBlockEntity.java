package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Filtre posé : une charge de 48 W sous 24 V dont le débit suit la puissance reçue. Il garde la
 * concentration de sa pièce, pour qu'elle survive à une sauvegarde.
 */
public class CleanRoomFilterBlockEntity extends GridDeviceBlockEntity {

    private static final double NOMINAL_V = 24.0;
    private static final double NOMINAL_W = 48.0;
    /** R_eq = 24² / 48 = 12 Ω. */
    private static final GridTerminal LOAD = GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W);

    /** Part du débit nominal à partir de laquelle le filtre paraît en marche. */
    private static final double MIN_VISIBLE_FLOW = 0.05;

    private static final String PARTICLES_KEY = "particles_per_m3";

    private double particlesPerM3 = CleanAir.OPEN_AIR_PER_M3;

    // État de la détection, non sauvegardé.
    private boolean scanPending;
    private int nextScanTick;
    private RoomScanner.Result lastFailure = RoomScanner.Result.SCANNING;

    public CleanRoomFilterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CLEAN_ROOM_FILTER.get(), pos, state);
    }

    @Override
    public GridTerminal terminal() {
        return LOAD;
    }

    /** @return la case soufflée */
    public BlockPos frontPos() {
        return worldPosition.relative(getBlockState().getValue(CleanRoomFilterBlock.FACING));
    }

    /** @return débit d'air filtré en m³/s, proportionnel à la puissance reçue et plafonné au nominal */
    public double airFlowM3PerS() {
        return CleanAir.FILTER_FLOW_M3_PER_S * Math.clamp(voltageV() * currentA() / NOMINAL_W, 0.0, 1.0);
    }

    /** Allume le voyant et la grille quand le filtre souffle. */
    public void updateLit() {
        boolean lit = airFlowM3PerS() > MIN_VISIBLE_FLOW * CleanAir.FILTER_FLOW_M3_PER_S;
        if (getBlockState().getValue(CleanRoomFilterBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(CleanRoomFilterBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public double particlesPerM3() {
        return particlesPerM3;
    }

    public void setParticlesPerM3(double particles) {
        if (particles != particlesPerM3) {
            particlesPerM3 = particles;
            markChunkUnsaved();
        }
    }

    public boolean scanPending() {
        return scanPending;
    }

    public void setScanPending(boolean pending) {
        scanPending = pending;
    }

    public int nextScanTick() {
        return nextScanTick;
    }

    public void setNextScanTick(int tick) {
        nextScanTick = tick;
    }

    /** @return pourquoi il n'y a pas de salle ; {@code SCANNING} tant qu'on ne sait pas */
    public RoomScanner.Result lastFailure() {
        return lastFailure;
    }

    public void setLastFailure(RoomScanner.Result failure) {
        lastFailure = failure;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            CleanRoomManager.get(serverLevel).add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            CleanRoomManager.get(serverLevel).remove(this);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble(PARTICLES_KEY, particlesPerM3);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        particlesPerM3 = tag.contains(PARTICLES_KEY) ? Math.max(0.0, tag.getDouble(PARTICLES_KEY))
                : CleanAir.OPEN_AIR_PER_M3;
    }
}
