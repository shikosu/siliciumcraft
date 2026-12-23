package eu.teovidal.siliciumcraft.board;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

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
        Direction side = PcbBlock.directionOf(pcb.getBlockState(), face);
        PcbBlockEntity neighbor = boards.get(pcb.getBlockPos().relative(side));
        return neighbor == null ? Optional.empty()
                : PcbBlock.faceAt(neighbor.getBlockState(), side.getOpposite()).map(neighbor::busOut);
    }

    /** @return vrai si une partie d'un bus de cette carte est dans un chunk en pause ou déchargé */
    boolean isWaiting(PcbBlockEntity pcb) {
        for (BoardFace face : BoardFace.values()) {
            SignalNetwork network = networkOf.get(new SignalNetwork.End(pcb.getBlockPos(), face));
            if (network != null && network.isWaiting()) {
                return true;
            }
        }
        return false;
    }

    /** @return la valeur du câble à cette position */
    public Optional<Reading> readingAt(BlockPos pos) {
        return Optional.ofNullable(index.networkAt(pos))
                .map(network -> new Reading(network.value(), network.width()));
    }
}
