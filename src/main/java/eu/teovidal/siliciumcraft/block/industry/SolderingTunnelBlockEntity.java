package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Four à refusion ou machine à vague. En dessous de la température de fusion, le tapis s'arrête : rien n'est raté,
 * tout attend.
 *
 * <p>Son ordre n'est pas « un cycle » mais « reste allumée » : le bouton de l'écran, {@code RUN} ou le poste.
 */
abstract class SolderingTunnelBlockEntity extends TunnelMachineBlockEntity {

    /** Durée d'un tick, en secondes. */
    private static final double TICK_S = 0.05;
    /** À moins d'un degré de l'air ambiant, elle est froide : plus rien à calculer. */
    private static final double COLD_MARGIN_K = 1.0;

    private static final String TEMPERATURE_KEY = "temperature_c";
    private static final String HEATING_KEY = "heating";
    private static final String SWITCHED_ON_KEY = "switched_on";

    private final SolderHeater heater;
    /** En Manuel : allumé par le bouton. */
    private boolean switchedOn;

    SolderingTunnelBlockEntity(BlockPos pos, BlockState state, SolderHeater.Profile profile) {
        super(pos, state);
        this.heater = new SolderHeater(profile);
    }

    /** @return vrai si ce panneau a des soudures à faire ici ; sinon il traverse, même à froid */
    abstract boolean needsHeat(ItemStack panel);

    /** @return vrai si une des commandes du poste a besoin de cette machine chaude */
    abstract boolean isHeatWanted(SupervisionStationBlockEntity station);

    /** @return {@link AssemblyStatus#READY}, ou la matière qui manque pour ce panneau */
    AssemblyStatus supply(ItemStack panel) {
        return AssemblyStatus.READY;
    }

    /** Prend la matière qu'il faut pour ce panneau, qui entre. */
    void takeSupply(ItemStack panel) {
        // Au four, la soudure est déjà sur le panneau.
    }

    @Override
    public double temperatureC() {
        return heater.temperatureC();
    }

    @Override
    public boolean isSwitchedOn() {
        return switchedOn;
    }

    @Override
    public void requestCycle() {
        switchedOn = !isRemote() && !switchedOn;
        contentsChanged();
    }

    @Override
    public void toggleRemote() {
        switchedOn = false;
        super.toggleRemote();
    }

    @Override
    AssemblyStatus work() {
        SupervisionStationBlockEntity station = supervisor().get(level);
        ItemStack next = stack(AssemblyKind.PANEL_SLOT).copyWithCount(1);
        boolean ordered = isRemote() ? isRunning() : switchedOn;
        boolean enabled = ordered || isRemote() && station != null
                && (station.isBusy() || station.letsThrough(order(next)));
        boolean heated = ordered || enabled && (needsHeat(next) || isHeatWanted(station));
        double powerW = isDrawing() ? voltageV() * currentA() : 0;
        // Un tick entre l'allumage et la première mesure : on ne crie pas à la panne avant.
        boolean starved = heater.isHeating() && isMeasured() && !heater.profile().canReachEntry(powerW);
        heater.step(powerW, TICK_S);
        heater.control(heated);

        boolean delivered = moveBelt(heater.melts()
                || crossing().stream().noneMatch(piece -> needsHeat(piece.load())));
        AssemblyStatus supply = next.isEmpty() ? AssemblyStatus.READY : supply(next);
        if (enabled && !next.isEmpty() && supply == AssemblyStatus.READY && (heater.isReady() || !needsHeat(next))
                && hasRoom()) {
            takeSupply(next);
            enter(next);
        }
        if (!delivered) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        if (starved) {
            return AssemblyStatus.NO_POWER;
        }
        if (!enabled) {
            return isMoving() ? AssemblyStatus.WORKING : AssemblyStatus.OFF;
        }
        if (supply != AssemblyStatus.READY) {
            return supply;
        }
        return heated && !heater.isReady() && !isMoving() ? AssemblyStatus.HEATING
                : isBusy() ? AssemblyStatus.WORKING : AssemblyStatus.READY;
    }

    @Override
    boolean needsTick() {
        return super.needsTick() || heater.temperatureC() > SolderHeater.AMBIENT_C + COLD_MARGIN_K;
    }

    @Override
    boolean isDrawing() {
        return heater.isHeating();
    }

    @Override
    boolean isShining() {
        return heater.melts();
    }

    // ---- Sauvegarde ------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble(TEMPERATURE_KEY, heater.temperatureC());
        tag.putBoolean(HEATING_KEY, heater.isHeating());
        tag.putBoolean(SWITCHED_ON_KEY, switchedOn);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heater.restore(tag.contains(TEMPERATURE_KEY) ? tag.getDouble(TEMPERATURE_KEY) : SolderHeater.AMBIENT_C,
                tag.getBoolean(HEATING_KEY));
        switchedOn = tag.getBoolean(SWITCHED_ON_KEY);
    }
}
