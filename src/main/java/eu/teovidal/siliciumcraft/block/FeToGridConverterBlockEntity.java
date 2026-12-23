package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.energy.FeBuffer;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.grid.PowerLimiter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Convertisseur FE → réseau posé : une source de tension réglable, alimentée par un tampon FE.
 *
 * <p>Puissance maximale : par le théorème du transfert maximal, une source (E, R_int) ne
 * peut pas donner plus de P_max = E² / (4·R_int). On choisit donc R_int = U² / (4·P_max)
 * pour que la limite soit la même à toutes les consignes.
 *
 * <p>Énergie prélevée : la source fournit E·I, pertes internes comprises, donc le tampon
 * paie E·I·Δt / rendement. Le réseau ne peut jamais recevoir plus que ce qui est payé.
 */
public class FeToGridConverterBlockEntity extends GridDeviceBlockEntity {

    /** Consignes proposées, en volts ; la première est celle d'un convertisseur neuf. */
    private static final int[] SETPOINTS_V = {12, 24, 48, 6};

    /** Puissance maximale transmissible au réseau, en watts. */
    private static final double MAX_POWER_W = 1000.0;

    private static final int CAPACITY_FE = 10_000;

    /** Entrée maximale par appel, en FE. */
    private static final int MAX_RECEIVE_FE = 1_000;

    /**
     * Après une panne sèche, la source ne redémarre qu'à ce niveau. Sans cet écart
     * (hystérésis), elle s'allumerait et s'éteindrait à chaque tick, avec un recalcul du
     * réseau à chaque fois.
     */
    private static final int RESTART_FE = 1_000;

    private static final String ENERGY_KEY = "energy_fe";
    private static final String SETPOINT_KEY = "setpoint_v";
    private static final String DEBT_KEY = "debt_j";
    private static final String DELIVERING_KEY = "delivering";

    private final FeBuffer buffer = new FeBuffer(CAPACITY_FE, MAX_RECEIVE_FE, 0, this::setChanged);
    private final PowerLimiter limiter = new PowerLimiter(MAX_POWER_W);
    private int setpointIndex;
    private boolean delivering;

    /** Énergie déjà fournie au réseau mais pas encore prélevée (le tampon ne compte qu'en FE entiers), en J. */
    private double debtJ;

    public FeToGridConverterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FE_TO_GRID_CONVERTER.get(), pos, state);
    }

    @Override
    public GridTerminal terminal() {
        if (!delivering) {
            return GridTerminal.OPEN;
        }
        double emfV = SETPOINTS_V[setpointIndex];
        return new GridTerminal.Source(emfV, limiter.internalOhm(emfV));
    }

    /** L'énergie fournie n'est prélevée dans le tampon que par le ticker. */
    @Override
    protected boolean needsTickingToSupply() {
        return true;
    }

    /** @return le tampon FE vu depuis cette face, ou {@code null} si elle n'a pas de prise FE */
    @Nullable
    public IEnergyStorage energyStorage(@Nullable Direction side) {
        Direction feSide = getBlockState().getValue(GridMachineBlock.FACING).getOpposite();
        return side == null || side == feSide ? buffer : null;
    }

    /** Passe à la consigne suivante. @return la nouvelle consigne en volts */
    int selectNextSetpoint() {
        setpointIndex = (setpointIndex + 1) % SETPOINTS_V.length;
        setChanged();
        terminalChanged();
        return SETPOINTS_V[setpointIndex];
    }

    void serverTick() {
        if (delivering) {
            // Une source plus forte peut lui imposer un courant inverse : rien n'est alors prélevé.
            double sourceW = Math.max(0.0, SETPOINTS_V[setpointIndex] * currentA());
            debtJ += sourceW * GridManager.TICK_S / FeBuffer.EFFICIENCY;
            if (limiter.update(SETPOINTS_V[setpointIndex], currentA())) {
                terminalChanged();
            }
        }
        int dueFe = (int) (debtJ / FeBuffer.JOULES_PER_FE);
        int paidFe = buffer.consume(dueFe);
        debtJ -= paidFe * FeBuffer.JOULES_PER_FE;

        boolean newDelivering = paidFe == dueFe
                && (delivering || buffer.getEnergyStored() >= RESTART_FE);
        if (newDelivering != delivering) {
            delivering = newDelivering;
            setChanged();
            terminalChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(ENERGY_KEY, buffer.getEnergyStored());
        tag.putInt(SETPOINT_KEY, SETPOINTS_V[setpointIndex]);
        tag.putDouble(DEBT_KEY, debtJ);
        tag.putBoolean(DELIVERING_KEY, delivering);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer.setStored(tag.getInt(ENERGY_KEY));
        debtJ = Math.max(0.0, tag.getDouble(DEBT_KEY));
        delivering = tag.getBoolean(DELIVERING_KEY);
        setpointIndex = 0; // valeur par défaut si la consigne sauvegardée n'existe pas ou plus
        for (int i = 0; i < SETPOINTS_V.length; i++) {
            if (SETPOINTS_V[i] == tag.getInt(SETPOINT_KEY)) {
                setpointIndex = i;
            }
        }
    }
}
