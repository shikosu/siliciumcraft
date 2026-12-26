package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.block.BusCableBlock;
import eu.teovidal.siliciumcraft.block.SignalConnectable;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Lecture du connecteur de signal d'une machine. */
final class Connector {

    private Connector() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @return ce que reçoit cette face ; vide si rien n'y est raccordé. Un câble qui n'est pas encore
     *         rattaché à son réseau, au chargement d'un monde, donne un mot vide : la machine attend au
     *         lieu de se croire sans câble.
     */
    static Optional<BusWord> read(ServerLevel level, SignalDevice device, Direction side) {
        BlockPos neighbour = device.getBlockPos().relative(side);
        if (level.isLoaded(neighbour) && (!hasPins(level.getBlockState(neighbour), side.getOpposite())
                || level.getBlockEntity(neighbour) instanceof SignalDevice other && !other.drives())) {
            return Optional.empty();
        }
        return Optional.of(BoardManager.get(level).signals().read(device, side).orElse(BusWord.NONE));
    }

    private static boolean hasPins(BlockState state, Direction side) {
        return state.getBlock() instanceof BusCableBlock
                || state.getBlock() instanceof SignalConnectable device && device.connectsToSignals(state, side);
    }
}
