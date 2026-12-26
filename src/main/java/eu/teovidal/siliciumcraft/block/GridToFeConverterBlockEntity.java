package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.energy.FeBuffer;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Convertisseur réseau → FE posé : une charge résistive dont l'énergie absorbée, moins les
 * pertes de conversion, remplit un tampon FE. Tampon plein, il se débranche du réseau.
 */
public class GridToFeConverterBlockEntity extends GridDeviceBlockEntity {

    /** Tension nominale en volts. */
    private static final double NOMINAL_V = 12.0;

    /** Puissance nominale en watts : 120 W donnent 6 FE/t bruts, 5,7 FE/t après rendement. */
    private static final double NOMINAL_W = 120.0;

    private static final int CAPACITY_FE = 10_000;

    /** Sortie maximale par tick, en FE. */
    private static final int MAX_EXTRACT_FE = 1_000;

    /** Après s'être débranché tampon plein, il ne se rebranche que sous ce niveau (hystérésis). */
    private static final int RESUME_FE = 9_000;

    private static final String ENERGY_KEY = "energy_fe";
    private static final String CREDIT_KEY = "credit_j";
    private static final String CHARGING_KEY = "charging";

    private static final GridTerminal LOAD = GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W);

    private final FeBuffer buffer = new FeBuffer(CAPACITY_FE, 0, MAX_EXTRACT_FE, this::setChanged);
    private boolean charging = true;

    /** Énergie convertie qui ne fait pas encore 1 FE entier, en joules. */
    private double creditJ;

    /** Accès mémorisé au tampon FE du bloc de devant (voir {@link #pushEnergy}). */
    @Nullable
    private BlockCapabilityCache<IEnergyStorage, Direction> output;

    public GridToFeConverterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GRID_TO_FE_CONVERTER.get(), pos, state);
    }

    @Override
    public GridTerminal terminal() {
        return charging ? LOAD : GridTerminal.OPEN;
    }

    private Direction feSide() {
        return getBlockState().getValue(GridMachineBlock.FACING);
    }

    /** @return le tampon FE vu depuis cette face, ou {@code null} si elle n'a pas de prise FE */
    @Nullable
    public IEnergyStorage energyStorage(@Nullable Direction side) {
        return side == null || side == feSide() ? buffer : null;
    }

    void serverTick(ServerLevel level) {
        creditJ += voltageV() * currentA() * GridManager.TICK_S * FeBuffer.EFFICIENCY;
        int gainedFe = (int) (creditJ / FeBuffer.JOULES_PER_FE);
        if (gainedFe > 0) {
            creditJ -= gainedFe * FeBuffer.JOULES_PER_FE;
            buffer.produce(gainedFe);
        }
        pushEnergy(level);

        int storedFe = buffer.getEnergyStored();
        boolean newCharging = charging ? storedFe < CAPACITY_FE : storedFe <= RESUME_FE;
        if (newCharging != charging) {
            charging = newCharging;
            setChanged();
            terminalChanged();
        }
    }

    /**
     * Pousse l'énergie vers le bloc de devant, s'il accepte du FE.
     *
     * <p>Notion NeoForge, <b>capability</b> : un service qu'un bloc propose à ses voisins sans
     * qu'ils connaissent sa classe, ici « stockage d'énergie » ({@link IEnergyStorage}). On
     * demande « le bloc à cette position, vu de cette face, offre-t-il ce service ? » ; la
     * réponse est {@code null} sinon. C'est ce qui rend compatibles des mods qui s'ignorent.
     * {@link BlockCapabilityCache} mémorise la réponse et l'oublie quand le voisin change.
     */
    private void pushEnergy(ServerLevel level) {
        if (buffer.getEnergyStored() == 0) {
            return;
        }
        Direction receivingSide = feSide().getOpposite();
        if (output == null || output.context() != receivingSide) { // premier appel, ou bloc tourné
            output = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level,
                    worldPosition.relative(feSide()), receivingSide);
        }
        IEnergyStorage receiver = output.getCapability();
        if (receiver != null) {
            int offeredFe = buffer.extractEnergy(MAX_EXTRACT_FE, true); // simulation : rien n'est retiré
            int acceptedFe = receiver.receiveEnergy(offeredFe, false);
            buffer.extractEnergy(acceptedFe, false);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(ENERGY_KEY, buffer.getEnergyStored());
        tag.putDouble(CREDIT_KEY, creditJ);
        tag.putBoolean(CHARGING_KEY, charging);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer.setStored(tag.getInt(ENERGY_KEY));
        creditJ = Math.max(0.0, tag.getDouble(CREDIT_KEY));
        // Clé absente (objet posé avec des données partielles) : branché par défaut.
        charging = !tag.contains(CHARGING_KEY) || tag.getBoolean(CHARGING_KEY);
    }
}
