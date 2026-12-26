package eu.teovidal.siliciumcraft.block.display;

import java.util.Optional;

import eu.teovidal.siliciumcraft.block.BusCableBlock;
import eu.teovidal.siliciumcraft.block.SignalConnectable;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridRelay;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.display.LedSupply;
import eu.teovidal.siliciumcraft.sim.display.LoadSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Base d'un afficheur posé : il lit le bus à chaque tick, se présente au réseau comme la charge de ses LED, et n'envoie
 * au client que ce qui se voit, quand cela change.
 */
public abstract class DisplayBlockEntity extends GridDeviceBlockEntity implements SignalDevice, GridRelay {

    /** Sous ce nom, les LED visibles : un bit par segment ou par point. */
    public static final String SHOWN_KEY = "shown";

    private final LoadSteps load;
    private final double seriesOhm;
    private long shown;

    protected DisplayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int loadStep,
                                 double seriesOhm) {
        super(type, pos, state);
        this.load = new LoadSteps(loadStep);
        this.seriesOhm = seriesOhm;
    }

    /** @return les LED allumées à l'écran, une par bit */
    public final long shown() {
        return shown;
    }

    /** @return le nombre de LED que le réseau d'énergie voit allumées */
    public final int declaredLeds() {
        return load.declared();
    }

    /** @return vrai si la tension suffit */
    public final boolean powered() {
        return voltageV() >= LedSupply.MIN_V;
    }

    /**
     * Prend en compte le bus.
     *
     * @return les LED commandées, une par bit, sans tenir compte du courant
     */
    protected abstract long update(BusWord bus, boolean powered);

    /** Passe au réglage suivant (ou précédent) et le dit au joueur. */
    abstract Component turnSetting(boolean backwards);

    final void serverTick() {
        ServerLevel serverLevel = (ServerLevel) level;
        boolean powered = powered();
        long commanded = update(readBus(serverLevel), powered);
        // La charge ne dépend que des signaux, jamais de la tension : pas de boucle allumé/éteint.
        if (load.update(Long.bitCount(commanded))) {
            terminalChanged();
        }
        long visible = powered ? commanded : 0L;
        if (visible != shown) {
            shown = visible;
            serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Le bus qui touche ce bloc ; s'il n'en touche aucun, celui de son panneau. */
    private BusWord readBus(ServerLevel serverLevel) {
        return ownBus(serverLevel).orElseGet(() -> DisplayWalls.get(serverLevel).bus(serverLevel, this));
    }

    /** @return la réunion des bus et des appareils qui touchent ce bloc ; vide s'il n'y en a aucun */
    Optional<BusWord> ownBus(ServerLevel serverLevel) {
        BusWord word = null;
        for (Direction side : Direction.values()) {
            BlockPos neighbour = worldPosition.relative(side);
            if (!hasPins(side) || !serverLevel.isLoaded(neighbour) || !carries(serverLevel.getBlockState(neighbour),
                    side.getOpposite())) {
                continue;
            }
            BusWord read = BoardManager.get(serverLevel).signals().read(this, side).orElse(BusWord.NONE);
            word = word == null ? read : word.merge(read);
        }
        return Optional.ofNullable(word);
    }

    private static boolean carries(BlockState state, Direction side) {
        return state.getBlock() instanceof BusCableBlock
                || !(state.getBlock() instanceof DisplayBlock)
                && state.getBlock() instanceof SignalConnectable device && device.connectsToSignals(state, side);
    }

    @Override
    public final boolean hasPins(Direction side) {
        return side != getBlockState().getValue(DisplayBlock.FACING);
    }

    /** Un afficheur ne pilote jamais rien. */
    @Override
    public final BusWord signalOut(Direction side) {
        return BusWord.NONE;
    }

    @Override
    public final GridTerminal terminal() {
        return new GridTerminal.Load(LedSupply.loadOhm(load.declared(), seriesOhm));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().add(this);
            DisplayWalls.get(serverLevel).add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().remove(this);
            DisplayWalls.get(serverLevel).remove(this);
        }
    }

    /** Une structure ou un outil a tourné le bloc : ses broches et son panneau changent. */
    @Override
    public void setBlockState(BlockState newState) {
        Direction before = getBlockState().getValue(DisplayBlock.FACING);
        super.setBlockState(newState);
        if (level instanceof ServerLevel serverLevel && before != newState.getValue(DisplayBlock.FACING)) {
            BoardManager.get(serverLevel).signals().deviceChanged(worldPosition);
            DisplayWalls.get(serverLevel).changed(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(SHOWN_KEY, shown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        shown = tag.getLong(SHOWN_KEY);
    }

    /** Le client n'a besoin que de ce qui se voit. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong(SHOWN_KEY, shown);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
