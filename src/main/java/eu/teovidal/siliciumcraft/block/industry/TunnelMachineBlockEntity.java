package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Machine à souder que les panneaux traversent sur un tapis : four à refusion ou machine à vague. Trois panneaux
 * tiennent dans le tunnel. En dessous de la température de fusion, le tapis s'arrête : rien n'est raté, tout attend.
 *
 * <p>Son ordre n'est pas « un cycle » mais « reste allumée » : le bouton de l'écran, {@code RUN} ou le poste.
 */
abstract class TunnelMachineBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée de la traversée, en ticks (12 s). */
    private static final double CROSSING_TICKS = 240;
    private static final int TUNNEL_PANELS = 3;
    /** Durée d'un tick, en secondes. */
    private static final double TICK_S = 0.05;
    /** À moins d'un degré de l'air ambiant, elle est froide : plus rien à calculer. */
    private static final double COLD_MARGIN_K = 1.0;

    private static final String TUNNEL_KEY = "tunnel";
    private static final String TEMPERATURE_KEY = "temperature_c";
    private static final String HEATING_KEY = "heating";
    private static final String SWITCHED_ON_KEY = "switched_on";
    private static final String MOVING_KEY = "moving";

    private static final Codec<List<Belt.Piece<ItemStack>>> TUNNEL_CODEC =
            RecordCodecBuilder.<Belt.Piece<ItemStack>>create(instance -> instance.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(Belt.Piece::load),
                    Codec.doubleRange(0, Belt.END).fieldOf("position").forGetter(Belt.Piece::position)
            ).apply(instance, (item, position) -> new Belt.Piece<>(item, Belt.Entry.BACK, position))).listOf();

    private final Belt<ItemStack> tunnel = new Belt<>(Belt.END / TUNNEL_PANELS, TUNNEL_PANELS);
    private final SolderHeater heater;
    /** En Manuel : allumé par le bouton. */
    private boolean switchedOn;
    private boolean moving;
    /** Avance du tapis par tick, en part du tunnel. */
    private double stepPerTick = Belt.END / CROSSING_TICKS;

    TunnelMachineBlockEntity(BlockPos pos, BlockState state, SolderHeater.Profile profile) {
        super(pos, state);
        this.heater = new SolderHeater(profile);
    }

    /** @return vrai si ce panneau a des soudures à faire ici ; sinon il traverse, même à froid */
    abstract boolean needsHeat(ItemStack panel);

    /** @return vrai si une des commandes du poste a besoin de cette machine chaude */
    abstract boolean isHeatWanted(SupervisionStationBlockEntity station);

    /** @return {@link AssemblyStatus#READY}, ou la matière qui manque pour ce panneau */
    abstract AssemblyStatus supply(ItemStack panel);

    /** Prend la matière qu'il faut pour ce panneau, qui entre. */
    abstract void takeSupply(ItemStack panel);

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
        boolean ordered = isRemote() ? isRunning() : switchedOn;
        boolean enabled = ordered || isRemote() && station != null && station.isBusy();
        boolean heated = ordered || enabled && isHeatWanted(station);
        double powerW = isDrawing() ? voltageV() * currentA() : 0;
        // Un tick entre l'allumage et la première mesure : on ne crie pas à la panne avant.
        boolean starved = heater.isHeating() && isMeasured() && !heater.profile().canReachEntry(powerW);
        heater.step(powerW, TICK_S);
        heater.control(heated);
        setProgress();

        boolean nowMoving = !tunnel.isEmpty()
                && (heater.melts() || tunnel.pieces().stream().noneMatch(piece -> needsHeat(piece.load())));
        if (nowMoving) {
            tunnel.advance(stepPerTick);
        }
        boolean blocked = tunnel.hasArrived() && !deliver();
        ItemStack next = stack(AssemblyKind.PANEL_SLOT).copyWithCount(1);
        AssemblyStatus supply = next.isEmpty() ? AssemblyStatus.READY : supply(next);
        if (enabled && !next.isEmpty() && supply == AssemblyStatus.READY && (heater.isReady() || !needsHeat(next))
                && tunnel.add(next, Belt.Entry.BACK, 0)) {
            takeSupply(next);
            items().extractItem(AssemblyKind.PANEL_SLOT, 1, false);
            viewChanged();
        }
        if (nowMoving != moving) {
            moving = nowMoving;
            viewChanged();
        }
        if (blocked) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        if (starved) {
            return AssemblyStatus.NO_POWER;
        }
        if (!enabled) {
            return moving ? AssemblyStatus.WORKING : AssemblyStatus.OFF;
        }
        if (supply != AssemblyStatus.READY) {
            return supply;
        }
        return heated && !heater.isReady() && !moving ? AssemblyStatus.HEATING
                : tunnel.isEmpty() ? AssemblyStatus.READY : AssemblyStatus.WORKING;
    }

    /** Sort le panneau de tête. @return faux si la sortie est pleine */
    private boolean deliver() {
        ItemStack result = finish(tunnel.pieces().getFirst().load());
        if (!fits(kind().outputSlot(), result)) {
            return false;
        }
        store(kind().outputSlot(), result);
        tunnel.remove(0);
        viewChanged();
        return true;
    }

    /** La barre de l'écran suit le panneau de tête. */
    private void setProgress() {
        duration = Belt.END;
        progress = tunnel.isEmpty() ? 0 : tunnel.pieces().getFirst().position();
    }

    @Override
    final AssemblyStatus prepare(ItemStack panel) {
        return AssemblyStatus.READY;
    }

    @Override
    final double start(ItemStack panel) {
        return CROSSING_TICKS;
    }

    @Override
    boolean isBusy() {
        return !tunnel.isEmpty();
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

    @Override
    void clientTick() {
        if (moving) {
            tunnel.advance(stepPerTick);
        }
    }

    @Override
    public void demonstrate(ItemStack panel, int ticks) {
        tunnel.clear();
        moving = !panel.isEmpty() && tunnel.add(panel, Belt.Entry.BACK, 0);
        stepPerTick = Belt.END / ticks;
    }

    @Override
    public List<PanelView> panels(double partialTick) {
        double step = moving ? partialTick * stepPerTick : 0;
        return tunnel.pieces().stream()
                .map(piece -> new PanelView(piece.load(), Math.min(Belt.END, piece.position() + step))).toList();
    }

    /** @return ce que rend la machine cassée pour ce panneau, qui n'a pas fini de la traverser : sa matière */
    abstract ItemStack refund(ItemStack panel);

    @Override
    void dropContents() {
        super.dropContents();
        for (Belt.Piece<ItemStack> piece : tunnel.pieces()) {
            drop(refund(piece.load()));
            drop(piece.load());
        }
        tunnel.clear();
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveTunnel(tag, tunnel.pieces(), registries);
        tag.putDouble(TEMPERATURE_KEY, heater.temperatureC());
        tag.putBoolean(HEATING_KEY, heater.isHeating());
        tag.putBoolean(SWITCHED_ON_KEY, switchedOn);
    }

    private void saveTunnel(CompoundTag tag, List<Belt.Piece<ItemStack>> pieces, HolderLookup.Provider registries) {
        TUNNEL_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), pieces)
                .ifSuccess(list -> tag.put(TUNNEL_KEY, list));
        tag.putBoolean(MOVING_KEY, moving);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tunnel.restore(TUNNEL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get(TUNNEL_KEY))
                .resultOrPartial().orElse(List.of()));
        moving = tag.getBoolean(MOVING_KEY);
        heater.restore(tag.contains(TEMPERATURE_KEY) ? tag.getDouble(TEMPERATURE_KEY) : SolderHeater.AMBIENT_C,
                tag.getBoolean(HEATING_KEY));
        switchedOn = tag.getBoolean(SWITCHED_ON_KEY);
    }

    /** Les panneaux partent sans leur plan, qui peut être gros. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveTunnel(tag, tunnel.pieces().stream().map(piece -> new Belt.Piece<>(
                new ItemStack(piece.load().getItem()), piece.entry(), piece.position())).toList(), registries);
        return tag;
    }
}
