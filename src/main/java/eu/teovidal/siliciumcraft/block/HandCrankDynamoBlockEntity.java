package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Dynamo posée : source de Thévenin tant que la manivelle tourne, circuit ouvert ensuite
 * (une diode intégrée empêche le réseau de se décharger dans la dynamo à l'arrêt).
 *
 * <p>Avec 12 V et 1 Ω, la puissance maximale transmise est E² / (4·R_int) = 36 W, quand la
 * charge vaut R_int : l'ordre de grandeur de ce qu'un bras fournit réellement.
 */
public class HandCrankDynamoBlockEntity extends GridDeviceBlockEntity {

    /** Force électromotrice en volts, supposée constante tant que la manivelle tourne. */
    private static final double EMF_V = 12.0;

    /** Résistance interne en ohms. */
    private static final double INTERNAL_OHM = 1.0;

    /** Durée de rotation après un clic : 200 ticks = 10 s. */
    private static final int SPIN_TICKS = 200;

    private static final String SPIN_KEY = "spin_ticks";

    private static final GridTerminal SPINNING = new GridTerminal.Source(EMF_V, INTERNAL_OHM);

    private int spinTicksLeft;

    public HandCrankDynamoBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HAND_CRANK_DYNAMO.get(), pos, state);
    }

    @Override
    public GridTerminal terminal() {
        return spinTicksLeft > 0 ? SPINNING : GridTerminal.OPEN;
    }

    /** La rotation n'est décomptée que par le ticker. */
    @Override
    protected boolean needsTickingToSupply() {
        return true;
    }

    /** Tour de manivelle : relance la rotation pour sa durée complète. */
    public void crank() {
        boolean wasStopped = spinTicksLeft == 0;
        spinTicksLeft = SPIN_TICKS;
        setChanged();
        if (wasStopped) {
            terminalChanged();
        }
    }

    void serverTick() {
        if (spinTicksLeft > 0 && --spinTicksLeft == 0) {
            setChanged();
            terminalChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(SPIN_KEY, spinTicksLeft);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        spinTicksLeft = Math.max(0, tag.getInt(SPIN_KEY));
    }
}
