package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.grid.CableSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Câble posé : garde sa chaleur, en plus de la tension et du courant.
 *
 * <p>Elle n'a pas de ticker : c'est le réseau qui fait évoluer la chaleur, et seulement
 * quand un de ses câbles est chaud ou en surintensité.
 */
public class CableBlockEntity extends GridBlockEntity {

    private static final String HEAT_KEY = "heat_j";

    /** Chaleur accumulée, en joules. */
    private double heatJ;

    /** Puissance dissipée par effet Joule dans ce bloc, en watts. */
    private double jouleW;

    public CableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COPPER_CABLE.get(), pos, state);
    }

    /** @return caractéristiques du câble posé, portées par son bloc */
    public CableSpec spec() {
        return ((CableBlock) getBlockState().getBlock()).spec();
    }

    public double heatJ() {
        return heatJ;
    }

    /** @return chaleur rapportée à la limite de ce câble (1 : il fond) */
    public double heatFraction() {
        return heatJ / spec().heatLimitJ();
    }

    /** Reçoit le résultat du solveur : tension, courant traversant et puissance dissipée. */
    public void onGridSolved(double voltageV, double currentA, double newJouleW) {
        setMeasurement(voltageV, currentA);
        this.jouleW = newJouleW;
    }

    private boolean isOverloaded() {
        return jouleW > spec().coolingW();
    }

    /** @return vrai si la chaleur de ce câble peut encore changer */
    public boolean needsHeatUpdate() {
        return heatJ > 0.0 || isOverloaded();
    }

    /**
     * Avance la chaleur d'un pas de temps (équation dans {@link CableSpec}).
     *
     * @param overheat {@code false} : le câble refroidit, quel que soit son courant
     */
    public void updateHeat(double timeStepS, boolean overheat) {
        double newHeatJ = spec().heatAfterJ(heatJ, overheat ? jouleW : 0.0, timeStepS);
        if (newHeatJ != heatJ) {
            heatJ = newHeatJ;
            markChunkUnsaved();
        }
    }

    /**
     * @return vrai si le câble fond : limite atteinte <b>et</b> surintensité toujours présente
     *         (sinon toute une ligne fondrait alors que le premier câble a déjà coupé le courant)
     */
    public boolean isMelting() {
        return heatJ >= spec().heatLimitJ() && isOverloaded();
    }

    /**
     * Sauvegarde. Un {@link CompoundTag} (NBT) est un dictionnaire clé → valeur typée,
     * le format binaire des fichiers de monde.
     */
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (heatJ > 0.0) {
            tag.putDouble(HEAT_KEY, heatJ);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heatJ = Math.max(0.0, tag.getDouble(HEAT_KEY)); // 0 si la clé est absente
    }
}
