package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.industry.Belt;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Contenu d'un segment de convoyeur. Le serveur déplace les pièces ; à chaque arrivée, départ ou
 * changement de vitesse il envoie l'état au client, qui prolonge le mouvement entre deux messages.
 */
public class ConveyorBlockEntity extends BlockEntity {

    /** Vitesse à pleine puissance, en blocs par tick (1 bloc/s). */
    private static final double FULL_SPEED = 1.0 / 20.0;
    /** Un entraînement vaut pour ce tick et le suivant : le moteur peut passer après le segment. */
    private static final int DRIVE_TICKS = 1;
    /** Attente avant de réessayer un inventaire plein ou vide, en ticks. */
    private static final int RETRY_TICKS = 5;
    /** Changement de vitesse trop faible pour prévenir le client (sans unité). */
    private static final double SPEED_STEP = 0.05;

    private static final String PIECES_KEY = "pieces";
    private static final String SPEED_KEY = "speed";

    private static final Codec<Belt.Entry> ENTRY_CODEC =
            Codec.intRange(0, Belt.Entry.values().length - 1).xmap(i -> Belt.Entry.values()[i], Belt.Entry::ordinal);
    private static final Codec<List<Belt.Piece<ItemStack>>> PIECES_CODEC =
            RecordCodecBuilder.<Belt.Piece<ItemStack>>create(instance -> instance.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(Belt.Piece::load),
                    ENTRY_CODEC.fieldOf("entry").forGetter(Belt.Piece::entry),
                    Codec.doubleRange(0, Belt.END).fieldOf("position").forGetter(Belt.Piece::position)
            ).apply(instance, Belt.Piece::new)).listOf();

    private final Belt<ItemStack> belt = new Belt<>();
    /** Vitesse, en part de la vitesse à pleine puissance. */
    private double speed;
    /** Instant du dernier entraînement par un moteur, en ticks de jeu. */
    private long drivenAt = Long.MIN_VALUE;
    /** Instants avant lesquels il est inutile de réessayer l'inventaire de sortie, puis celui d'entrée. */
    private long deliverAt;
    private long pullAt;
    private double sentSpeed;
    /** Vrai si le client doit recevoir le nouvel état. */
    private boolean changed;

    public ConveyorBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.CONVEYOR.get(), pos, state);
    }

    protected ConveyorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public Belt<ItemStack> belt() {
        return belt;
    }

    /** @return distance parcourue par tick, en blocs */
    public double stepPerTick() {
        return speed * FULL_SPEED;
    }

    /** Un moteur entraîne ce segment pendant ce tick. À appeler à chaque tick ; le plus rapide l'emporte. */
    void drive(double newSpeed, long gameTime) {
        speed = gameTime == drivenAt ? Math.max(speed, newSpeed) : newSpeed;
        drivenAt = gameTime;
    }

    /** @return position que la pièce de tête ne dépasse pas pour l'instant, en blocs */
    public double stop() {
        return Belt.END;
    }

    /** @return la sortie de la pièce de tête ; {@code null} si elle doit attendre */
    @Nullable
    public Direction exit() {
        return getBlockState().getValue(ConveyorBlock.FACING);
    }

    /** Avant chaque pas, côté serveur : l'occasion de choisir une sortie. */
    protected void beforeStep() {
    }

    /** La pièce de tête vient de partir. */
    protected void leadLeft() {
    }

    void clientTick() {
        belt.advance(stepPerTick(), stop());
    }

    void serverTick() {
        long now = level.getGameTime();
        if (now - drivenAt > DRIVE_TICKS) {
            speed = 0; // plus de moteur, ou moteur arrêté
        }
        beforeStep();
        if (speed > 0) {
            belt.advance(stepPerTick(), stop());
            if (belt.hasArrived()) {
                deliver(now);
            }
            if (now >= pullAt && belt.hasRoom(0) && !pull()) {
                pullAt = now + RETRY_TICKS;
            }
        }
        boolean running = speed > 0;
        if (getBlockState().getValue(ConveyorBlock.RUNNING) != running) {
            level.setBlock(worldPosition, getBlockState().setValue(ConveyorBlock.RUNNING, running),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (Math.abs(speed - sentSpeed) > SPEED_STEP || running != sentSpeed > 0) {
            changed = true;
        }
        if (changed) {
            sync();
        }
    }

    protected final void sync() {
        changed = false;
        sentSpeed = speed;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Fait sortir la pièce de tête, si la sortie a de la place. */
    private void deliver(long now) {
        ItemStack lead = belt.pieces().getFirst().load();
        Direction exit = exit();
        if (exit == null || !level.isLoaded(worldPosition.relative(exit))) {
            return;
        }
        BlockPos target = worldPosition.relative(exit);
        if (level.getBlockEntity(target) instanceof ConveyorBlockEntity next) {
            Belt.Entry entry = ConveyorBlock.entryFrom(next.getBlockState(), exit.getOpposite());
            if (entry != null && next.belt.add(lead, entry, 0)) {
                next.sync(); // tout de suite : son chunk peut être chargé sans être simulé
                belt.remove(0);
                leadLeft();
                changed = true;
            }
            return;
        }
        IItemHandler inventory = now < deliverAt ? null : ItemPorts.at(level, target, exit.getOpposite());
        ItemStack rest = inventory == null ? lead : ItemPorts.insert(inventory, lead, false);
        if (rest.getCount() == lead.getCount()) {
            deliverAt = now < deliverAt ? deliverAt : now + RETRY_TICKS;
            return;
        }
        changed = true;
        if (rest.isEmpty()) {
            belt.remove(0);
            leadLeft();
        } else {
            belt.replace(0, rest);
        }
    }

    /** Début de ligne : prend dans l'inventaire placé derrière. @return faux s'il n'a rien donné */
    private boolean pull() {
        Direction back = getBlockState().getValue(ConveyorBlock.FACING).getOpposite();
        BlockPos source = worldPosition.relative(back);
        if (!level.isLoaded(source) || level.getBlockState(source).getBlock() instanceof ConveyorBlock) {
            return true; // un segment nous alimente lui-même
        }
        IItemHandler inventory = ItemPorts.outputOf(level, source, back.getOpposite());
        if (inventory == null) {
            return false;
        }
        ItemStack taken = ItemPorts.extract(inventory, stack -> !stack.isEmpty(), ItemPorts.LIFT_LIMIT, false);
        if (taken.isEmpty()) {
            return false;
        }
        belt.add(taken, Belt.Entry.BACK, 0);
        changed = true;
        return true;
    }

    // ---- Accès d'un bras, d'une main, d'un entonnoir -----------------------------------------

    /** Dépose une pièce au milieu. @return faux s'il n'y a pas la place */
    boolean drop(ItemStack stack) {
        if (stack.isEmpty() || !belt.add(stack, Belt.Entry.BACK, Belt.MIDDLE)) {
            return false;
        }
        sync();
        return true;
    }

    /** Prend au plus {@code limit} objets de cette pièce ; elle disparaît quand elle est vide. */
    ItemStack take(int index, int limit) {
        ItemStack piece = belt.pieces().get(index).load();
        ItemStack taken = piece.copyWithCount(Math.min(limit, piece.getCount()));
        if (taken.getCount() == piece.getCount()) {
            belt.remove(index);
            if (index == 0) {
                leadLeft();
            }
        } else {
            belt.replace(index, piece.copyWithCount(piece.getCount() - taken.getCount()));
        }
        sync();
        return taken;
    }

    /** @return le rang de la première pièce qui passe ce filtre ; −1 s'il n'y en a pas */
    int find(Predicate<ItemStack> filter) {
        for (int i = 0; i < belt.pieces().size(); i++) {
            if (filter.test(belt.pieces().get(i).load())) {
                return i;
            }
        }
        return -1;
    }

    /** @return la vue offerte aux entonnoirs et aux autres mods : un emplacement par pièce, plus un pour déposer */
    public IItemHandler automation() {
        return new Automation(this);
    }

    private record Automation(ConveyorBlockEntity conveyor) implements IItemHandler {

        @Override
        public int getSlots() {
            return Belt.CAPACITY;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            List<Belt.Piece<ItemStack>> pieces = conveyor.belt.pieces();
            return slot < pieces.size() ? pieces.get(slot).load() : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !conveyor.belt.hasRoom(Belt.MIDDLE)) {
                return stack;
            }
            // Un autre mod peut présenter plus qu'une pile ; on n'en prend qu'une.
            int accepted = Math.min(stack.getCount(), stack.getMaxStackSize());
            if (!simulate) {
                conveyor.drop(stack.copyWithCount(accepted));
            }
            return stack.copyWithCount(stack.getCount() - accepted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack present = getStackInSlot(slot);
            if (present.isEmpty() || amount <= 0) {
                return ItemStack.EMPTY;
            }
            return simulate ? present.copyWithCount(Math.min(amount, present.getCount()))
                    : conveyor.take(slot, amount);
        }

        @Override
        public int getSlotLimit(int slot) {
            return Item.ABSOLUTE_MAX_STACK_SIZE;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return true;
        }
    }

    void dropContents() {
        belt.pieces().forEach(piece -> Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                worldPosition.getZ(), piece.load()));
        belt.clear();
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        PIECES_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), belt.pieces())
                .ifSuccess(pieces -> tag.put(PIECES_KEY, pieces));
        tag.putDouble(SPEED_KEY, speed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        // Partiel : une pièce illisible, d'un mod retiré par exemple, n'emporte pas les autres.
        belt.restore(PIECES_CODEC.parse(ops, tag.get(PIECES_KEY)).resultOrPartial().orElse(List.of()));
        speed = tag.getDouble(SPEED_KEY);
    }

    /** Envoyé avec le chunk, puis à chaque {@link #sync()}. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
