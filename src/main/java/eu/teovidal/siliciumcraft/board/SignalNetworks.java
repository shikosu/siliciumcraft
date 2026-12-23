package eu.teovidal.siliciumcraft.board;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.block.BusCableBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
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
    private final Map<BlockPos, PcbBlockEntity> boards;

    SignalNetworks(Map<BlockPos, PcbBlockEntity> boards) {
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
    public Optional<BusWord> read(PcbBlockEntity pcb, BoardFace face) {
        SignalNetwork.End end = new SignalNetwork.End(pcb.getBlockPos(), face);
        SignalNetwork network = networkOf.get(end);
        if (network != null) {
            return Optional.of(network.received(end));
        }
        // Deux cartes accolées se touchent par leurs broches : 32 conducteurs, sans câble.
        return touching(pcb, face).map(other -> boards.get(other.board()).busOut(other.face()));
    }

    /** @return la face de carte directement accolée à celle-ci */
    private Optional<SignalNetwork.End> touching(PcbBlockEntity pcb, BoardFace face) {
        Direction side = PcbBlock.directionOf(pcb.getBlockState(), face);
        BlockPos pos = pcb.getBlockPos().relative(side);
        return Optional.ofNullable(boards.get(pos))
                .flatMap(neighbor -> PcbBlock.faceAt(neighbor.getBlockState(), side.getOpposite()))
                .map(neighborFace -> new SignalNetwork.End(pos, neighborFace));
    }

    /**
     * Cartes à ne pas faire avancer pendant ce tick. Quand une carte est en pause (hors de la zone
     * simulée, pas encore compilée…) ou qu'une partie d'un bus est déchargée, tout ce qui lui est relié
     * de proche en proche s'arrête aussi : une carte qui continuerait seule lirait des niveaux figés et
     * corromprait ses mémoires. Un ordinateur à cheval sur la limite s'arrête donc d'un bloc.
     */
    Set<PcbBlockEntity> stalled() {
        Set<PcbBlockEntity> stalled = new HashSet<>();
        Deque<PcbBlockEntity> toVisit = new ArrayDeque<>();
        Set<SignalNetwork> seen = new HashSet<>();
        for (PcbBlockEntity pcb : boards.values()) {
            if (pcb.isPaused()) {
                stall(pcb.getBlockPos(), stalled, toVisit);
            }
        }
        for (SignalNetwork network : index.networks()) {
            if (network.isWaiting() && seen.add(network)) {
                network.ends().forEach(end -> stall(end.board(), stalled, toVisit));
            }
        }
        while (!toVisit.isEmpty()) {
            PcbBlockEntity pcb = toVisit.remove();
            for (BoardFace face : BoardFace.values()) {
                SignalNetwork network = networkOf.get(new SignalNetwork.End(pcb.getBlockPos(), face));
                if (network == null) {
                    touching(pcb, face).ifPresent(end -> stall(end.board(), stalled, toVisit));
                } else if (seen.add(network)) {
                    network.ends().forEach(end -> stall(end.board(), stalled, toVisit));
                }
            }
        }
        return stalled;
    }

    /** Une carte sans plan valide ne transmet rien : l'arrêt ne la traverse pas. */
    private void stall(BlockPos pos, Set<PcbBlockEntity> stalled, Deque<PcbBlockEntity> toVisit) {
        PcbBlockEntity pcb = boards.get(pos);
        if (pcb != null && pcb.isWorkable() && stalled.add(pcb)) {
            toVisit.add(pcb);
        }
    }

    /** @return la valeur du câble à cette position */
    public Optional<Reading> readingAt(BlockPos pos) {
        return Optional.ofNullable(index.networkAt(pos))
                .map(network -> new Reading(network.value(), network.width()));
    }
}
