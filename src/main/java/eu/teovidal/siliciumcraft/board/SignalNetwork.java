package eu.teovidal.siliciumcraft.board;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import eu.teovidal.siliciumcraft.block.ArmedCableBlock;
import eu.teovidal.siliciumcraft.block.BusCableBlock;
import eu.teovidal.siliciumcraft.block.BusCableBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.energy.NetworkIndex;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Un bus : des câbles de même largeur reliés entre eux, et les faces de cartes au bout.
 *
 * <p>Sa valeur est la réunion de ce que pilotent toutes les cartes ({@link BusWord#merge}). Chaque
 * carte reçoit la réunion de ce que pilotent <b>les autres</b>.
 */
final class SignalNetwork implements NetworkIndex.Network<BusCableBlockEntity> {

    /** Face d'une carte reliée au bus. */
    record End(BlockPos board, BoardFace face) {
    }

    /** Délai après l'arrivée d'un chunk, le temps que ses cartes s'inscrivent, en ticks. */
    private static final int ARRIVAL_TICKS = 20;

    private final int width;
    private final List<BusCableBlockEntity> nodes = new ArrayList<>();
    private final List<End> ends = new ArrayList<>();
    /** Positions vers lesquelles un câble a un bras, mais dont le bloc n'est pas encore arrivé. */
    private final List<BlockPos> missing = new ArrayList<>();
    private int waitTicks;
    /** Une carte du bus est hors de la zone simulée. */
    private boolean frozen;

    private BusWord[] driven = {};
    private BusWord[] received = {};
    private BusWord value = BusWord.NONE;

    /**
     * Parcours en largeur ; ne charge jamais un chunk.
     *
     * @param members câbles chargés
     * @param boards  cartes chargées
     */
    SignalNetwork(ServerLevel level, BusCableBlockEntity start, Map<BlockPos, BusCableBlockEntity> members,
                  Map<BlockPos, PcbBlockEntity> boards) {
        BusCableBlock block = (BusCableBlock) start.getBlockState().getBlock();
        this.width = block.width();
        Set<BlockPos> seen = new HashSet<>();
        nodes.add(start);
        seen.add(start.getBlockPos());
        for (int i = 0; i < nodes.size(); i++) { // la liste grandit pendant le parcours
            BusCableBlockEntity node = nodes.get(i);
            for (Direction side : Direction.values()) {
                BlockPos pos = node.getBlockPos().relative(side);
                BusCableBlockEntity cable = members.get(pos);
                if (cable != null) {
                    if (cable.getBlockState().is(block) && seen.add(pos)) {
                        nodes.add(cable);
                    }
                } else if (boards.containsKey(pos)) {
                    PcbBlock.faceAt(boards.get(pos).getBlockState(), side.getOpposite())
                            .ifPresent(face -> ends.add(new End(pos, face)));
                } else if (hasArm(node, side) && (!level.isLoaded(pos) || isExpected(level.getBlockState(pos)))) {
                    missing.add(pos);
                }
            }
        }
        waitTicks = missing.isEmpty() ? 0 : ARRIVAL_TICKS;
    }

    private static boolean hasArm(BusCableBlockEntity node, Direction side) {
        return node.getBlockState().getValue(ArmedCableBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    /** Le bloc est là, mais sa BlockEntity ne s'inscrira qu'au prochain tick de son monde. */
    private boolean isExpected(BlockState state) {
        return state.getBlock() instanceof PcbBlock
                || state.getBlock() instanceof BusCableBlock cable && cable.width() == width;
    }

    @Override
    public List<BusCableBlockEntity> nodes() {
        return nodes;
    }

    List<End> ends() {
        return ends;
    }

    int width() {
        return width;
    }

    /** @return la valeur du bus au dernier tick */
    BusWord value() {
        return value;
    }

    /**
     * Une partie du bus est dans un chunk déchargé ou non simulé : ses cartes sont en pause, et celles
     * d'ici doivent l'être aussi, sinon elles liraient des niveaux faux et corrompraient leurs mémoires.
     */
    boolean isWaiting() {
        return waitTicks > 0 || frozen;
    }

    /** @return ce que reçoit cette face */
    BusWord received(End end) {
        int index = ends.indexOf(end);
        return index < 0 || index >= received.length ? BusWord.NONE : received[index];
    }

    /** Relit les cartes. Ne recalcule rien si aucune n'a changé de sortie. */
    void refresh(ServerLevel level, Map<BlockPos, PcbBlockEntity> boards) {
        if (!missing.isEmpty()) {
            boolean unloaded = missing.stream().anyMatch(pos -> !level.isLoaded(pos));
            waitTicks = unloaded ? ARRIVAL_TICKS : Math.max(0, waitTicks - 1);
        }
        frozen = ends.stream().anyMatch(end -> !level.shouldTickBlocksAt(end.board()));
        BusWord[] now = new BusWord[ends.size()];
        for (int i = 0; i < now.length; i++) {
            PcbBlockEntity pcb = boards.get(ends.get(i).board());
            now[i] = pcb == null ? BusWord.NONE : pcb.busOut(ends.get(i).face()).firstRanks(width);
        }
        if (Arrays.equals(now, driven)) {
            return;
        }
        driven = now;
        received = othersOf(now);
        value = Arrays.stream(now).reduce(BusWord.NONE, BusWord::merge);
    }

    /** Pour chaque mot, la réunion de tous les autres : ceux d'avant, puis ceux d'après. */
    private static BusWord[] othersOf(BusWord[] words) {
        BusWord[] others = new BusWord[words.length];
        BusWord before = BusWord.NONE;
        for (int i = 0; i < words.length; i++) {
            others[i] = before;
            before = before.merge(words[i]);
        }
        BusWord after = BusWord.NONE;
        for (int i = words.length - 1; i >= 0; i--) {
            others[i] = others[i].merge(after);
            after = after.merge(words[i]);
        }
        return others;
    }
}
