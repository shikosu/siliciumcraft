package eu.teovidal.siliciumcraft.block;

import java.io.ByteArrayOutputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.network.ComputerStatusPayload;
import eu.teovidal.siliciumcraft.network.DebugStatePayload;
import eu.teovidal.siliciumcraft.network.TerminalOutputPayload;
import eu.teovidal.siliciumcraft.network.TerminalSession;
import eu.teovidal.siliciumcraft.network.TerminalSnapshotPayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Terminal série : garde l'écran, l'envoie à ceux qui le regardent et transmet à l'ordinateur accolé.
 *
 * <p>Notion NeoForge, <b>BlockEntity</b> : l'objet qui porte les données d'un bloc posé. Son
 * <b>ticker</b> est une méthode appelée 20 fois par seconde tant que son chunk est actif.
 *
 * <p>Les abonnés ne sont pas sauvegardés : ils disparaissent avec le bloc ou son chunk.
 */
public class TerminalBlockEntity extends BlockEntity implements SerialDevice {

    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    public static final double REACH_MARGIN = 4.0;
    /** 2,5 états par seconde. */
    private static final int STATUS_TICKS = 8;
    /** 5 états par seconde pour qui débogue. */
    private static final int DEBUG_TICKS = 4;
    private static final int LIT_TICKS = 10;
    private static final String SCREEN_TAG = "screen";

    private TerminalBuffer screen = new TerminalBuffer();
    private final Set<ServerPlayer> watchers = new LinkedHashSet<>();
    /** Octets reçus et pas encore envoyés aux abonnés. */
    private final ByteArrayOutputStream pending = new ByteArrayOutputStream();
    /** Trop d'octets d'un coup : l'écran entier sera renvoyé. */
    private boolean overflowed;
    private int ticks;
    private boolean statusRequested;
    private Function<BlockPos, Optional<SerialHost>> lookup = this::hostAt;

    public TerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TERMINAL.get(), pos, state);
    }

    // ---- Ordinateur accolé ------------------------------------------------------------

    /**
     * @return la position du premier ordinateur qui touche une face autre que l'avant, dans l'ordre fixe des
     *         directions ; vide s'il n'y en a pas
     */
    private Optional<BlockPos> hostPosition() {
        Direction front = getBlockState().getValue(TerminalBlock.FACING);
        for (Direction side : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(side);
            if (side != front && lookup.apply(neighbor).isPresent()) {
                return Optional.of(neighbor);
            }
        }
        return Optional.empty();
    }

    /** @return l'ordinateur que ce terminal affiche et commande */
    public Optional<SerialHost> host() {
        return hostPosition().flatMap(lookup);
    }

    private Optional<SerialHost> hostAt(BlockPos pos) {
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SerialHost host
                ? Optional.of(host) : Optional.empty();
    }

    /** Réservé aux tests : remplace la recherche dans le monde par un ordinateur factice. */
    public void setHostLookup(Function<BlockPos, Optional<SerialHost>> replacement) {
        lookup = replacement;
    }

    /** Appelée sur le fil du serveur par l'ordinateur accolé. */
    @Override
    public void receive(BlockPos computer, byte[] bytes) {
        if (!hostPosition().equals(Optional.of(computer))) {
            return; // un ordinateur devant l'écran, ou un autre que celui qu'on commande
        }
        screen.write(bytes);
        setChanged();
        if (!watchers.isEmpty() && !overflowed) {
            if (pending.size() + bytes.length > TerminalOutputPayload.MAX_BYTES) {
                overflowed = true;
                pending.reset();
            } else {
                pending.writeBytes(bytes);
            }
        }
    }

    public TerminalBuffer screen() {
        return screen;
    }

    // ---- Abonnés ----------------------------------------------------------------------

    /** @return {@code true} si ce joueur peut lire et utiliser ce terminal maintenant */
    public static boolean canUse(ServerPlayer player, TerminalBlockEntity terminal) {
        return !terminal.isRemoved() && player.isAlive() && !player.isRemoved() && !player.hasDisconnected()
                && !player.isSpectator() && player.level() == terminal.level
                && player.canInteractWithBlock(terminal.worldPosition, REACH_MARGIN);
    }

    /**
     * Abonne un joueur et lui envoie tout l'écran.
     *
     * @param open ouvrir l'écran chez le client
     */
    public void subscribe(ServerPlayer player, boolean open) {
        flush(); // les autres d'abord : l'écran envoyé ensuite contient déjà ces octets
        player.getData(ModAttachments.TERMINAL_SESSION).watch(this);
        watchers.add(player);
        PacketDistributor.sendToPlayer(player, new TerminalSnapshotPayload(worldPosition, screen.save(), open));
        PacketDistributor.sendToPlayer(player, status());
    }

    /** @return le nombre de joueurs abonnés */
    public int watcherCount() {
        return watchers.size();
    }

    public void requestStatus() {
        statusRequested = true;
    }

    private ComputerStatusPayload status() {
        Optional<SerialHost> host = host();
        return new ComputerStatusPayload(worldPosition, host.map(SerialHost::status), host.flatMap(SerialHost::monitor),
                host.map(SerialHost::speed).orElse(0.0), host.map(SerialHost::powerW).orElse(0.0));
    }

    private void prune() {
        watchers.removeIf(player -> {
            TerminalSession session = player.getData(ModAttachments.TERMINAL_SESSION);
            boolean gone = !session.isWatching(this) || !canUse(player, this);
            if (gone) {
                session.leave(this);
            } else {
                session.expire(player.server.getTickCount());
            }
            return gone;
        });
    }

    /** Envoie aux abonnés ce qui est arrivé depuis la dernière fois. */
    private void flush() {
        if (!overflowed && pending.size() == 0) {
            return;
        }
        CustomPacketPayload payload = overflowed
                ? new TerminalSnapshotPayload(worldPosition, screen.save(), false)
                : new TerminalOutputPayload(worldPosition, pending.toByteArray());
        overflowed = false;
        pending.reset();
        watchers.forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    /** @return {@code true} si un autre que lui a le débogueur ouvert sur ce terminal */
    public boolean debuggedByOthers(ServerPlayer player) {
        return watchers.stream().anyMatch(other -> other != player
                && other.getData(ModAttachments.TERMINAL_SESSION).isDebugging());
    }

    /** Le débogueur n'est lu, à chaque tick, et envoyé que si quelqu'un l'a ouvert. */
    private void sendDebug() {
        List<ServerPlayer> debugging = watchers.stream()
                .filter(player -> player.getData(ModAttachments.TERMINAL_SESSION).isDebugging()).toList();
        if (debugging.isEmpty()) {
            return;
        }
        Optional<HostDebugger.Snapshot> read = host().flatMap(SerialHost::debugger).flatMap(HostDebugger::read);
        if (ticks % DEBUG_TICKS != 0) {
            return;
        }
        ComputerStatusPayload status = status();
        debugging.forEach(player -> PacketDistributor.sendToPlayer(player, status));
        read.ifPresent(snapshot -> debugging.forEach(
                player -> PacketDistributor.sendToPlayer(player, new DebugStatePayload(worldPosition, snapshot))));
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, TerminalBlockEntity terminal) {
        terminal.tick(level, state);
    }

    private void tick(Level level, BlockState state) {
        ticks++;
        if (!watchers.isEmpty()) {
            prune();
            flush();
            if (statusRequested || ticks % STATUS_TICKS == 0) {
                statusRequested = false;
                ComputerStatusPayload status = status();
                watchers.forEach(player -> PacketDistributor.sendToPlayer(player, status));
            }
            sendDebug();
        }
        if (watchers.isEmpty()) {
            overflowed = false;
            pending.reset();
        }
        if (ticks % LIT_TICKS == 0) {
            boolean lit = host().flatMap(SerialHost::monitor).isPresent();
            if (state.getValue(TerminalBlock.LIT) != lit) {
                level.setBlockAndUpdate(worldPosition, state.setValue(TerminalBlock.LIT, lit));
            }
        }
    }

    // ---- Sauvegarde -------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByteArray(SCREEN_TAG, screen.save());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        screen = TerminalBuffer.load(tag.getByteArray(SCREEN_TAG));
    }
}
