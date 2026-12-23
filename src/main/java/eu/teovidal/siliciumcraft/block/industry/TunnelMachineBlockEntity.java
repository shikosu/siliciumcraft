package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Machine que les panneaux traversent sans s'arrêter, sur un tapis : ligne de gravure, four, machine à vague. Trois
 * panneaux tiennent dedans ; il en sort un toutes les 4 s.
 */
abstract class TunnelMachineBlockEntity extends AssemblyMachineBlockEntity {

    /** Durée de la traversée, en ticks (12 s). */
    private static final double CROSSING_TICKS = 240;
    private static final int TUNNEL_PANELS = 3;

    private static final String TUNNEL_KEY = "tunnel";
    private static final String MOVING_KEY = "moving";

    private static final Codec<List<Belt.Piece<ItemStack>>> TUNNEL_CODEC =
            RecordCodecBuilder.<Belt.Piece<ItemStack>>create(instance -> instance.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(Belt.Piece::load),
                    Codec.doubleRange(0, Belt.END).fieldOf("position").forGetter(Belt.Piece::position)
            ).apply(instance, (item, position) -> new Belt.Piece<>(item, Belt.Entry.BACK, position))).listOf();

    private final Belt<ItemStack> tunnel = new Belt<>(Belt.END / TUNNEL_PANELS, TUNNEL_PANELS);
    private boolean moving;
    /** Avance du tapis par tick à pleine vitesse, en part du tunnel. */
    private double stepPerTick = Belt.END / CROSSING_TICKS;

    TunnelMachineBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    final List<Belt.Piece<ItemStack>> crossing() {
        return tunnel.pieces();
    }

    /** @return vrai si le tapis avance */
    final boolean isMoving() {
        return moving;
    }

    /** @return vitesse du tapis, en part de sa pleine vitesse */
    double beltSpeed() {
        return 1;
    }

    /**
     * Fait avancer le tapis d'un tick, puis sort le panneau de tête.
     *
     * @param runs faux pour laisser le tapis arrêté
     * @return faux si le panneau de tête attend devant une sortie pleine
     */
    final boolean moveBelt(boolean runs) {
        boolean nowMoving = runs && !tunnel.isEmpty();
        if (nowMoving) {
            tunnel.advance(stepPerTick * beltSpeed());
        }
        if (nowMoving != moving) {
            moving = nowMoving;
            viewChanged();
        }
        boolean delivered = !tunnel.hasArrived() || deliver();
        // La barre de l'écran suit le panneau de tête.
        duration = Belt.END;
        progress = tunnel.isEmpty() ? 0 : tunnel.pieces().getFirst().position();
        return delivered;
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

    /** @return vrai s'il y a la place d'un panneau à l'entrée du tunnel */
    final boolean hasRoom() {
        return tunnel.hasRoom(0);
    }

    /** Fait entrer un panneau de la pile qui attend ; à n'appeler que s'il y a la place. */
    final void enter(ItemStack panel) {
        items().extractItem(AssemblyKind.PANEL_SLOT, 1, false);
        tunnel.add(launch(panel), Belt.Entry.BACK, 0);
        viewChanged();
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
    void clientTick() {
        if (moving) {
            tunnel.advance(stepPerTick * beltSpeed());
        }
    }

    @Override
    public void demonstrate(ItemStack panel, int ticks) {
        super.demonstrate(panel, ticks);
        tunnel.clear();
        moving = !panel.isEmpty() && tunnel.add(panel, Belt.Entry.BACK, 0);
        stepPerTick = Belt.END / ticks;
    }

    @Override
    public List<PanelView> panels(double partialTick) {
        double step = moving ? partialTick * stepPerTick * beltSpeed() : 0;
        return tunnel.pieces().stream().map(piece -> {
            double position = Math.min(Belt.END, piece.position() + step);
            return new PanelView(look(piece.load(), position), position);
        }).toList();
    }

    /** @return l'aspect d'un panneau à cet endroit du tunnel, de 0 à 1 */
    ItemStack look(ItemStack panel, double position) {
        return panel;
    }

    /** @return ce que rend la machine cassée pour ce panneau, qui n'a pas fini de la traverser */
    List<ItemStack> refund(ItemStack panel) {
        return List.of(panel);
    }

    @Override
    void dropContents() {
        super.dropContents();
        tunnel.pieces().forEach(piece -> refund(piece.load()).forEach(this::drop));
        tunnel.clear();
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveTunnel(tag, tunnel.pieces(), registries);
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
