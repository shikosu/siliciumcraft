package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.design.AccumulatorCharge;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.grid.LeadAccumulator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Accumulateur posé : relie le modèle {@link LeadAccumulator} au réseau. Sa charge est sauvegardée avec le
 * chunk et suit l'item quand on casse le bloc (data component {@code accumulator}).
 */
public class LeadAccumulatorBlockEntity extends GridDeviceBlockEntity {

    private static final String CHARGE_KEY = "charge_c";
    private static final String VOLTAGE_KEY = "voltage_v";
    private static final String MODE_KEY = "mode";
    private static final String SHARE_KEY = "charge_share";
    /** Tension d'une batterie : la tension réglée divisée par elle donne le nombre en série. */
    private static final int BATTERY_V = 12;
    /** Niveaux de la jauge du bloc, hors « vide ». */
    private static final int GAUGE_LEVELS = 4;
    /** Niveau maximal d'un comparateur. */
    private static final int MAX_SIGNAL = 15;

    private final LeadAccumulator accumulator = new LeadAccumulator();
    /** Faux tant que le réseau n'a pas été calculé : une tension nulle ne voudrait encore rien dire. */
    private boolean solved;
    private int lastSignal = -1;

    public LeadAccumulatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LEAD_ACCUMULATOR.get(), pos, state);
    }

    /** @return le modèle : charge, mode et couplage */
    public LeadAccumulator accumulator() {
        return accumulator;
    }

    @Override
    public GridTerminal terminal() {
        return switch (accumulator.mode()) {
            case IDLE -> GridTerminal.OPEN;
            case CHARGING -> new GridTerminal.Load(accumulator.chargeLoadOhm());
            case DISCHARGING -> new GridTerminal.Source(accumulator.outputEmfV(), accumulator.internalOhm());
        };
    }

    /** L'énergie n'est comptée que par le ticker. */
    @Override
    protected boolean needsTickingToSupply() {
        return true;
    }

    @Override
    protected void onGridSolved(double voltageV, double currentA) {
        super.onGridSolved(voltageV, currentA);
        solved = true;
    }

    void serverTick() {
        if (solved) {
            double chargeBefore = accumulator.chargeC();
            LeadAccumulator.Mode modeBefore = accumulator.mode();
            if (accumulator.step(voltageV(), currentA(), GridManager.TICK_S)) {
                terminalChanged();
            }
            if (accumulator.chargeC() != chargeBefore || accumulator.mode() != modeBefore) {
                markChunkUnsaved();
            }
        }
        showCharge();
    }

    /** Met à jour la jauge du bloc et les comparateurs, seulement quand un niveau change. */
    private void showCharge() {
        // Au niveau de la coupure de décharge et en dessous, l'accumulateur se montre vide.
        double usable = accumulator.soc() > LeadAccumulator.CUTOFF_SOC ? accumulator.soc() : 0.0;
        int gauge = (int) Math.ceil(usable * GAUGE_LEVELS);
        if (getBlockState().getValue(LeadAccumulatorBlock.CHARGE) != gauge) {
            level.setBlock(worldPosition, getBlockState().setValue(LeadAccumulatorBlock.CHARGE, gauge),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        int signal = comparatorSignal();
        if (signal != lastSignal) {
            lastSignal = signal;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** @return 0 (vide) à 15 (plein) ; au moins 1 tant qu'il reste de l'énergie utilisable */
    int comparatorSignal() {
        double soc = accumulator.soc();
        return soc > LeadAccumulator.CUTOFF_SOC ? 1 + (int) (soc * (MAX_SIGNAL - 1)) : 0;
    }

    /** Passe au couplage suivant. @return la nouvelle tension en volts */
    int selectNextVoltage() {
        accumulator.setSeries(accumulator.series() == 4 ? 1 : accumulator.series() * 2);
        markChunkUnsaved();
        terminalChanged();
        return accumulator.nominalV();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble(CHARGE_KEY, accumulator.chargeC());
        tag.putInt(VOLTAGE_KEY, accumulator.nominalV());
        tag.putString(MODE_KEY, accumulator.mode().name());
        tag.putDouble(SHARE_KEY, accumulator.chargeShare());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        LeadAccumulator.Mode mode = LeadAccumulator.Mode.IDLE;
        for (LeadAccumulator.Mode candidate : LeadAccumulator.Mode.values()) {
            if (candidate.name().equals(tag.getString(MODE_KEY))) {
                mode = candidate;
            }
        }
        accumulator.restore(tag.getDouble(CHARGE_KEY), tag.getInt(VOLTAGE_KEY) / BATTERY_V, mode,
                tag.getDouble(SHARE_KEY));
        terminalChanged();
    }

    /** Notion Minecraft : à la pose, les data components de l'item passent dans la BlockEntity. */
    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        AccumulatorCharge charge = input.getOrDefault(ModDataComponents.ACCUMULATOR.get(), AccumulatorCharge.EMPTY);
        accumulator.restore(charge.chargeC(), charge.nominalV() / BATTERY_V, LeadAccumulator.Mode.IDLE, 1.0);
        terminalChanged();
    }

    /** Et à la casse, l'inverse : le butin recopie ce component sur l'item. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ModDataComponents.ACCUMULATOR.get(),
                new AccumulatorCharge(accumulator.chargeC(), accumulator.nominalV()));
    }

    /** Ce que porte le component n'est pas recopié une seconde fois dans les données de l'item. */
    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(CHARGE_KEY);
        tag.remove(VOLTAGE_KEY);
    }
}
