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

/** Tous les bus d'un monde, câbles et cartes accolées. */
public final class SignalNetworks {

    /** Valeur d'un câble, pour le multimètre. */
    public record Reading(BusWord word, int width) {
    }

    private final NetworkIndex<BusCableBlockEntity, SignalNetwork> index = new NetworkIndex<>();
    private final Map<SignalNetwork.End, SignalNetwork> networkOf = new HashMap<>();
    /** Cartes chargées, tenu à jour par le {@link BoardManager}. */
    private final Map<BlockPos, BoardHostBlockEntity> boards;

    SignalNetworks(Map<BlockPos, BoardHostBlockEntity> boards) {
        this.boards = boards;
    }

    public void add(BusCableBlockEntity cable) {
        index.add(cable);
    }

    public void remove(BusCableBlockEntity cable) {
        index.remove(cable);
    }

    /** Une carte est apparue, a disparu ou a tourné. */
    void boardChanged(BlockPos pos) {
        index.changed(pos);
    }

    /** Début du tick : met à jour les raccordements, puis la valeur de chaque bus. */
    void update(ServerLevel level) {
        index.rebuild((start, members) -> new SignalNetwork(level, start, members, boards),
                dissolved -> dissolved.ends().forEach(networkOf::remove))
                .forEach(network -> network.ends().forEach(end -> networkOf.put(end, network)));
        index.networks().forEach(network -> network.refresh(level, boards));
    }

    /**
     * @return ce que les autres cartes pilotent sur cette face ; vide si elle ne touche ni câble ni
     *         carte, et peut donc recevoir de la redstone
     */
    public Optional<BusWord> read(BoardHostBlockEntity host, BoardFace face) {
        SignalNetwork.End end = new SignalNetwork.End(host.getBlockPos(), face);
        SignalNetwork network = networkOf.get(end);
        if (network != null) {
            return Optional.of(network.received(end));
        }
        // Deux cartes accolées se touchent par leurs broches : 32 conducteurs, sans câble.
        return touching(host, face).map(other -> boards.get(other.board()).busOut(other.face()));
    }

    /** @return la face de carte directement accolée à celle-ci */
    private Optional<SignalNetwork.End> touching(BoardHostBlockEntity host, BoardFace face) {
        Direction side = BoardHostBlock.directionOf(host.getBlockState(), face);
        BlockPos pos = host.getBlockPos().relative(side);
        return Optional.ofNullable(boards.get(pos))
                .flatMap(neighbor -> BoardHostBlock.faceAt(neighbor.getBlockState(), side.getOpposite()))
                .map(neighborFace -> new SignalNetwork.End(pos, neighborFace));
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
                network.ends().forEach(end -> stall(end.board(), stalled, toVisit));
            }
        }
        while (!toVisit.isEmpty()) {
            BoardHostBlockEntity host = toVisit.remove();
            for (BoardFace face : BoardFace.values()) {
                SignalNetwork network = networkOf.get(new SignalNetwork.End(host.getBlockPos(), face));
                if (network == null) {
                    touching(host, face).ifPresent(end -> stall(end.board(), stalled, toVisit));
                } else if (seen.add(network)) {
                    network.ends().forEach(end -> stall(end.board(), stalled, toVisit));
                }
            }
        }
        return stalled;
    }

    /** Une carte sans plan valide ne transmet rien : l'arrêt ne la traverse pas. */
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
