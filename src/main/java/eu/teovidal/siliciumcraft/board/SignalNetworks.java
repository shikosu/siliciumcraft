package eu.teovidal.siliciumcraft.board;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.block.BoardHostBlock;
import eu.teovidal.siliciumcraft.block.BoardHostBlockEntity;
import eu.teovidal.siliciumcraft.block.BusCableBlockEntity;
import eu.teovidal.siliciumcraft.energy.NetworkIndex;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import javax.annotation.Nullable;

/** Tous les bus d'un monde, câbles et appareils accolés. */
public final class SignalNetworks {

    /** Valeur d'un câble, pour le multimètre. */
    public record Reading(BusWord word, int width) {
    }

    private final NetworkIndex<BusCableBlockEntity, SignalNetwork> index = new NetworkIndex<>();
    private final Map<SignalNetwork.End, SignalNetwork> networkOf = new HashMap<>();
    /** Cartes chargées, tenu à jour par le {@link BoardManager}. */
    private final Map<BlockPos, BoardHostBlockEntity> boards;
    /** Autres appareils à broches chargés : moteurs, capteurs, bras, machines industrielles. */
    private final Map<BlockPos, SignalDevice> machines = new HashMap<>();

    SignalNetworks(Map<BlockPos, BoardHostBlockEntity> boards) {
        this.boards = boards;
    }

    public void add(BusCableBlockEntity cable) {
        index.add(cable);
    }

    public void remove(BusCableBlockEntity cable) {
        index.remove(cable);
    }

    /** Une machine à broches est apparue. */
    public void add(SignalDevice machine) {
        machines.put(machine.getBlockPos(), machine);
        deviceChanged(machine.getBlockPos());
    }

    /** Une machine à broches a disparu. */
    public void remove(SignalDevice machine) {
        if (machines.remove(machine.getBlockPos(), machine)) { // elle a pu être déjà remplacée
            deviceChanged(machine.getBlockPos());
        }
    }

    @Nullable
    private SignalDevice deviceAt(BlockPos pos) {
        SignalDevice board = boards.get(pos);
        return board != null ? board : machines.get(pos);
    }

    /** Un appareil est apparu, a disparu ou a tourné. */
    public void deviceChanged(BlockPos pos) {
        index.changed(pos);
    }

    /** Début du tick : met à jour les raccordements, puis la valeur de chaque bus. */
    void update(ServerLevel level) {
        index.rebuild((start, members) -> new SignalNetwork(level, start, members, this::deviceAt),
                dissolved -> dissolved.ends().forEach(networkOf::remove))
                .forEach(network -> network.ends().forEach(end -> networkOf.put(end, network)));
        index.networks().forEach(network -> network.refresh(level, this::deviceAt));
    }

    /**
     * @return ce que les autres appareils pilotent sur cette face ; vide si elle ne touche ni câble ni
     *         appareil (une carte peut alors y recevoir de la redstone)
     */
    public Optional<BusWord> read(SignalDevice device, Direction side) {
        SignalNetwork.End end = new SignalNetwork.End(device.getBlockPos(), side);
        SignalNetwork network = networkOf.get(end);
        if (network != null) {
            return Optional.of(network.received(end));
        }
        // Deux appareils accolés se touchent par leurs broches : 32 conducteurs, sans câble.
        return touching(device, side).map(other -> other.signalOut(side.getOpposite()));
    }

    /** @return l'appareil qui pilote des broches touchant directement cette face */
    private Optional<SignalDevice> touching(SignalDevice device, Direction side) {
        return Optional.ofNullable(deviceAt(device.getBlockPos().relative(side)))
                .filter(neighbor -> neighbor.drives() && neighbor.hasPins(side.getOpposite()));
    }

    /**
     * Cartes à ne pas faire avancer pendant ce tick. Quand une carte est en pause (hors de la zone
     * simulée, pas encore compilée…) ou qu'une partie d'un bus est déchargée, tout ce qui lui est relié
     * de proche en proche s'arrête aussi : une carte qui continuerait seule lirait des niveaux figés et
     * corromprait ses mémoires. Un ordinateur à cheval sur la limite s'arrête donc d'un bloc.
     */
    Set<BoardHostBlockEntity> stalled() {
        Set<BoardHostBlockEntity> stalled = new HashSet<>();
        Deque<BoardHostBlockEntity> toVisit = new ArrayDeque<>();
        Set<SignalNetwork> seen = new HashSet<>();
        for (BoardHostBlockEntity host : boards.values()) {
            if (host.isPaused()) {
                stall(host.getBlockPos(), stalled, toVisit);
            }
        }
        for (SignalNetwork network : index.networks()) {
            if (network.isWaiting() && seen.add(network)) {
                network.ends().forEach(end -> stall(end.device(), stalled, toVisit));
            }
        }
        while (!toVisit.isEmpty()) {
            BoardHostBlockEntity host = toVisit.remove();
            for (BoardFace face : BoardFace.values()) {
                Direction side = BoardHostBlock.directionOf(host.getBlockState(), face);
                SignalNetwork network = networkOf.get(new SignalNetwork.End(host.getBlockPos(), side));
                if (network == null) {
                    touching(host, side).ifPresent(other -> stall(other.getBlockPos(), stalled, toVisit));
                } else if (seen.add(network)) {
                    network.ends().forEach(end -> stall(end.device(), stalled, toVisit));
                }
            }
        }
        return stalled;
    }

    /** Une machine, ou une carte sans plan valide, ne transmet rien : l'arrêt ne la traverse pas. */
    private void stall(BlockPos pos, Set<BoardHostBlockEntity> stalled, Deque<BoardHostBlockEntity> toVisit) {
        BoardHostBlockEntity host = boards.get(pos);
        if (host != null && host.isWorkable() && stalled.add(host)) {
            toVisit.add(host);
        }
    }

    /** @return la valeur du câble à cette position */
    public Optional<Reading> readingAt(BlockPos pos) {
        return Optional.ofNullable(index.networkAt(pos))
                .map(network -> new Reading(network.value(), network.width()));
    }
}
