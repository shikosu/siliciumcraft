package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import java.util.Arrays;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Aiguillage. Sans câble, une pièce va à la sortie dont le filtre lui correspond, sinon à une sortie sans
 * filtre, tout droit de préférence ; si aucune ne convient, elle attend au centre. Avec un câble, elle
 * attend {@code RUN}, et {@code SEL} choisit : 0 tout droit, 1 à gauche, 2 à droite.
 */
public class ConveyorSorterBlockEntity extends ConveyorBlockEntity implements SignalDevice {

    public static final int EXITS = 3;
    private static final String FILTERS_KEY = "filters";
    private static final String HEADING_KEY = "heading";

    /** Filtres des sorties : tout droit, gauche, droite. */
    private final ItemStack[] filters = new ItemStack[EXITS];
    /** Sortie choisie pour la pièce de tête ; −1 tant qu'elle ne l'est pas. */
    private int heading = -1;

    public ConveyorSorterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONVEYOR_SORTER.get(), pos, state);
        Arrays.fill(filters, ItemStack.EMPTY);
    }

    /** @return la direction de la sortie de ce numéro */
    public Direction exit(int index) {
        Direction facing = getBlockState().getValue(ConveyorBlock.FACING);
        return switch (index) {
            case 0 -> facing;
            case 1 -> facing.getCounterClockWise();
            default -> facing.getClockWise();
        };
    }

    public ItemStack filter(int index) {
        return filters[index];
    }

    /** Donne un filtre à une sortie ; un filtre vide laisse tout passer. */
    public void setFilter(Direction side, ItemStack filter) {
        for (int i = 0; i < EXITS; i++) {
            if (exit(i) == side) {
                filters[i] = filter;
            }
        }
        heading = -1; // la pièce qui attend choisit à nouveau
        if (!level.isClientSide) { // un tutoriel appelle aussi cette méthode
            sync();
        }
    }

    @Override
    @Nullable
    public Direction exit() {
        return heading < 0 ? null : exit(heading);
    }

    /** Une pièce attend au centre tant que sa sortie n'est pas choisie. */
    @Override
    public double stop() {
        return heading < 0 ? Belt.MIDDLE : Belt.END;
    }

    @Override
    protected void leadLeft() {
        heading = -1;
    }

    @Override
    protected void beforeStep() {
        if (heading >= 0 && !leadsSomewhere(exit(heading))) {
            heading = -1; // on vient de casser la sortie
            sync();
        }
        if (heading < 0 && belt().hasReached(Belt.MIDDLE)) {
            int chosen = choose(belt().pieces().getFirst().load());
            if (chosen >= 0 && leadsSomewhere(exit(chosen))) {
                heading = chosen;
                sync();
            }
        }
    }

    /** @return le numéro de la sortie de cette pièce ; −1 si elle doit attendre */
    private int choose(ItemStack piece) {
        Optional<BusWord> bus = Connector.read((ServerLevel) level, this, Direction.DOWN);
        if (bus.isPresent()) {
            ControlPins.Command order = ControlPins.read(bus.get());
            return order.run() && order.select() < EXITS ? order.select() : -1;
        }
        for (int i = 0; i < EXITS; i++) {
            if (!filters[i].isEmpty() && ItemStack.isSameItem(filters[i], piece)) {
                return i;
            }
        }
        for (int i = 0; i < EXITS; i++) {
            if (filters[i].isEmpty() && leadsSomewhere(exit(i))) {
                return i;
            }
        }
        return -1;
    }

    /** @return faux si cette sortie donne dans le vide, ou sur une ligne qui vient vers nous */
    private boolean leadsSomewhere(Direction side) {
        BlockPos target = worldPosition.relative(side);
        if (!level.isLoaded(target)) {
            return false;
        }
        BlockState state = level.getBlockState(target);
        return state.getBlock() instanceof ConveyorBlock
                ? ConveyorBlock.entryFrom(state, side.getOpposite()) != null
                : ItemPorts.at(level, target, side.getOpposite()) != null;
    }

    // ---- Connecteur ----------------------------------------------------------------------------

    @Override
    public boolean hasPins(Direction side) {
        return side == Direction.DOWN;
    }

    /** {@code DONE} : une pièce attend d'être aiguillée. */
    @Override
    public BusWord signalOut(Direction side) {
        return hasPins(side) ? ControlPins.status(belt().isEmpty(), heading >= 0,
                heading < 0 && belt().hasReached(Belt.MIDDLE), false)
                : BusWord.NONE;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().remove(this);
        }
    }

    // ---- Sauvegarde ----------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack filter : filters) {
            list.add(filter.saveOptional(registries));
        }
        tag.put(FILTERS_KEY, list);
        tag.putInt(HEADING_KEY, heading);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag list = tag.getList(FILTERS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < EXITS; i++) {
            filters[i] = ItemStack.parseOptional(registries, list.getCompound(i));
        }
        heading = belt().isEmpty() ? -1 : Math.clamp(tag.getInt(HEADING_KEY), -1, EXITS - 1);
    }
}
