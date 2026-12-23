package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import eu.teovidal.siliciumcraft.sim.industry.ReflowHeater;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Four à refusion : les panneaux le traversent sur un tapis, et leur pâte fond au passage. Trois tiennent dans
 * le tunnel. En dessous de la température de fusion, le tapis s'arrête : rien n'est raté, tout attend.
 *
 * <p>Son ordre n'est pas « un cycle » mais « reste chaud » : le bouton de l'écran, {@code RUN} ou le poste.
 */
final class ReflowOvenBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée de la traversée, en ticks (12 s). */
    private static final double CROSSING_TICKS = 240;
    private static final int TUNNEL_PANELS = 3;
    /** Durée d'un tick, en secondes. */
    private static final double TICK_S = 0.05;
    /** À moins d'un degré de l'air ambiant, le four est froid : plus rien à calculer. */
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
    private final ReflowHeater heater = new ReflowHeater();
    /** En Manuel : allumé par le bouton. */
    private boolean switchedOn;
    private boolean moving;
    /** Avance du tapis par tick, en part du tunnel. */
    private double stepPerTick = Belt.END / CROSSING_TICKS;

    ReflowOvenBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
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
        boolean enabled = isRemote() ? isRunning() || station != null && station.isBusy() : switchedOn;
        double powerW = isDrawing() ? voltageV() * currentA() : 0;
        // Un tick entre l'allumage et la première mesure : on ne crie pas à la panne avant.
        boolean starved = heater.isHeating() && isMeasured() && !ReflowHeater.canMelt(powerW);
        heater.step(powerW, TICK_S);
        heater.control(enabled);
        setProgress();

        boolean nowMoving = heater.melts() && !tunnel.isEmpty();
        if (nowMoving) {
            tunnel.advance(stepPerTick);
        }
        boolean blocked = tunnel.hasArrived() && !deliver();
        if (enabled && heater.isReady() && !stack(AssemblyKind.PANEL_SLOT).isEmpty()
                && tunnel.add(stack(AssemblyKind.PANEL_SLOT).copyWithCount(1), Belt.Entry.BACK, 0)) {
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
        return !heater.isReady() && !moving ? AssemblyStatus.HEATING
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
    AssemblyStatus prepare(ItemStack panel) {
        return AssemblyStatus.READY;
    }

    @Override
    double start(ItemStack panel) {
        return CROSSING_TICKS;
    }

    @Override
    ItemStack finish(ItemStack panel) {
        return panel.transmuteCopy(ModItems.ASSEMBLED_PANEL, 1);
    }

    @Override
    boolean isBusy() {
        return !tunnel.isEmpty();
    }

    @Override
    boolean needsTick() {
        return super.needsTick() || heater.temperatureC() > ReflowHeater.AMBIENT_C + COLD_MARGIN_K;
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

    @Override
    void dropContents() {
        super.dropContents();
        tunnel.pieces().forEach(piece -> drop(piece.load()));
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
        heater.restore(tag.contains(TEMPERATURE_KEY) ? tag.getDouble(TEMPERATURE_KEY) : ReflowHeater.AMBIENT_C,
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
