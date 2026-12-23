package eu.teovidal.siliciumcraft.block.industry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Recherche des machines au bout du câble réseau d'un poste, de proche en proche. */
final class SupervisionNetwork {

    /** Machines par poste, au plus. */
    static final int MAX_MACHINES = 24;
    /** Câbles parcourus, au plus. */
    static final int MAX_CABLES = 256;

    private SupervisionNetwork() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return les machines reliées, de la plus proche à la plus lointaine */
    static List<Supervised> find(Level level, BlockPos station) {
        List<Supervised> machines = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(station));
        Deque<BlockPos> toVisit = new ArrayDeque<>();
        explore(level, station, seen, toVisit, machines);
        for (int cables = 0; cables < MAX_CABLES && !toVisit.isEmpty(); cables++) {
            explore(level, toVisit.remove(), seen, toVisit, machines);
        }
        return machines;
    }

    private static void explore(Level level, BlockPos from, Set<BlockPos> seen, Deque<BlockPos> toVisit,
                                List<Supervised> machines) {
        BlockState state = level.getBlockState(from);
        for (Direction side : Direction.values()) {
            BlockPos next = from.relative(side);
            if (state.getBlock() instanceof NetworkConnectable device && !device.connectsToNetwork(state, side)
                    || !level.isLoaded(next)) {
                continue;
            }
            BlockState neighbour = level.getBlockState(next);
            if (neighbour.getBlock() instanceof NetworkCableBlock) {
                if (seen.add(next)) {
                    toVisit.add(next);
                }
            } else if (neighbour.getBlock() instanceof NetworkConnectable device
                    && device.connectsToNetwork(neighbour, side.getOpposite())) {
                BlockPos main = neighbour.getBlock() instanceof AssemblyMachineBlock
                        ? AssemblyMachineBlock.mainPos(next, neighbour) : next;
                if (seen.add(main) && machines.size() < MAX_MACHINES && level.isLoaded(main)
                        && level.getBlockEntity(main) instanceof Supervised machine) {
                    machines.add(machine);
                }
            }
        }
    }
}
