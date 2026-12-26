package eu.teovidal.siliciumcraft.block.display;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.energy.NetworkIndex;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * Panneaux d'un monde : des afficheurs accolés dans le plan de leur façade et tournés pareil. Le bus qui en touche un
 * sert à tous ceux qui n'en touchent aucun. Rien n'est sauvegardé, et aucun chunk n'est chargé.
 */
public final class DisplayWalls {

    /** Un panneau, et le mot de ses bus pendant le tick en cours. */
    private static final class Wall implements NetworkIndex.Network<DisplayBlockEntity> {

        private final List<DisplayBlockEntity> nodes = new ArrayList<>();
        private long readAt = Long.MIN_VALUE;
        private BusWord word = BusWord.NONE;

        /** Parcours en largeur dans les quatre directions de la façade. */
        private Wall(DisplayBlockEntity start, Map<BlockPos, DisplayBlockEntity> members) {
            Direction facing = facing(start);
            Set<BlockPos> seen = new HashSet<>();
            nodes.add(start);
            seen.add(start.getBlockPos());
            for (int i = 0; i < nodes.size(); i++) { // la liste grandit pendant le parcours
                for (Direction side : Direction.values()) {
                    if (side.getAxis() == facing.getAxis()) {
                        continue;
                    }
                    DisplayBlockEntity next = members.get(nodes.get(i).getBlockPos().relative(side));
                    if (next != null && facing(next) == facing && seen.add(next.getBlockPos())) {
                        nodes.add(next);
                    }
                }
            }
        }

        private static Direction facing(DisplayBlockEntity display) {
            return display.getBlockState().getValue(DisplayBlock.FACING);
        }

        @Override
        public List<DisplayBlockEntity> nodes() {
            return nodes;
        }

        private BusWord bus(ServerLevel level) {
            if (readAt != level.getGameTime()) {
                readAt = level.getGameTime();
                word = nodes.stream().map(node -> node.ownBus(level)).flatMap(Optional::stream)
                        .reduce(BusWord.NONE, BusWord::merge);
            }
            return word;
        }
    }

    private final NetworkIndex<DisplayBlockEntity, Wall> index = new NetworkIndex<>();

    public static DisplayWalls get(ServerLevel level) {
        return level.getData(ModAttachments.DISPLAY_WALLS);
    }

    void add(DisplayBlockEntity display) {
        index.add(display);
    }

    void remove(DisplayBlockEntity display) {
        index.remove(display);
    }

    void changed(BlockPos pos) {
        index.changed(pos);
    }

    /** @return le mot des bus du panneau de cet afficheur */
    BusWord bus(ServerLevel level, DisplayBlockEntity display) {
        index.rebuild(Wall::new, dissolved -> { });
        Wall wall = index.networkAt(display.getBlockPos());
        return wall == null ? BusWord.NONE : wall.bus(level);
    }
}
