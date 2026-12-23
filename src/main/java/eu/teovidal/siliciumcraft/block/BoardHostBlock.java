package eu.teovidal.siliciumcraft.block;

import java.util.EnumSet;
import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Bloc à broches ({@code docs/08-MONDE.md}) : carte posée ou châssis. L'alimentation arrive par
 * l'arrière ; les cinq autres faces portent les signaux.
 *
 * <p>Le bloc ne fait que répondre aux questions du jeu (quel signal de redstone sort par cette
 * face ?) avec des valeurs déjà calculées : la simulation est faite une fois par tick par le
 * {@code BoardManager}.
 */
public abstract class BoardHostBlock extends GridMachineBlock implements SignalConnectable {

    /** Voyant : la carte est correctement alimentée. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    protected BoardHostBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    /**
     * Gauche et droite sont celles du joueur qui regarde l'avant de la carte : devant une carte
     * tournée vers le nord, il regarde vers le sud, et sa gauche est à l'est.
     *
     * @return la direction du monde vers laquelle regarde cette face de la carte
     */
    public static Direction directionOf(BlockState state, BoardFace face) {
        Direction front = state.getValue(FACING);
        return switch (face) {
            case FRONT -> front;
            case LEFT -> front.getClockWise();
            case RIGHT -> front.getCounterClockWise();
            case TOP -> Direction.UP;
            case BOTTOM -> Direction.DOWN;
        };
    }

    /** @return la face de la carte tournée vers cette direction ; vide pour l'alimentation */
    public static Optional<BoardFace> faceAt(BlockState state, Direction side) {
        for (BoardFace face : BoardFace.values()) {
            if (directionOf(state, face) == side) {
                return Optional.of(face);
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean connectsToSignals(BlockState state, Direction side) {
        return faceAt(state, side).isPresent();
    }

    // ---- Redstone ---------------------------------------------------------------------

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /**
     * La poudre de redstone se raccorde à toutes les faces, sauf l'alimentation.
     *
     * @param direction de la poudre vers la carte ; {@code null} si elle est au-dessus ou en dessous
     */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos,
                                      @Nullable Direction direction) {
        return direction != null && direction.getOpposite() != gridSide(state);
    }

    /** @param side direction qui va du bloc qui interroge vers la carte (convention du jeu) */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return level.getBlockEntity(pos) instanceof BoardHostBlockEntity host
                ? faceAt(state, side.getOpposite()).map(host::redstoneOut).orElse(0) : 0;
    }

    /** Comme un répéteur, une carte alimente « fortement » le bloc plein qu'elle touche. */
    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return getSignal(state, level, pos, side);
    }

    /** Un voisin a changé : la carte relira ses entrées au prochain tick, sans rien calculer ici. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BoardHostBlockEntity host) {
            host.redstoneChanged();
        }
    }

    /**
     * Prévient le bloc touché par cette face, et les voisins de ce bloc (il peut leur transmettre le
     * signal). Même méthode que {@code DiodeBlock.updateNeighborsInFront}, le répéteur du jeu.
     */
    static void notifyRedstone(Level level, BlockPos pos, BlockState state, Direction side) {
        BlockPos neighbor = pos.relative(side);
        // isLoaded : prévenir un bloc d'un chunk absent le ferait charger.
        if (level.isLoaded(neighbor)
                && !EventHooks.onNeighborNotify(level, pos, state, EnumSet.of(side), false).isCanceled()) {
            level.neighborChanged(neighbor, state.getBlock(), pos);
            level.updateNeighborsAtExceptFromFacing(neighbor, state.getBlock(), side.getOpposite());
        }
    }

    /** Carte retirée : son signal disparaît, y compris derrière les blocs pleins qu'elle alimentait. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                            boolean movedByPiston) {
        boolean removed = !state.is(newState.getBlock());
        super.onRemove(state, level, pos, newState, movedByPiston); // retire la BlockEntity
        if (removed && !movedByPiston) {
            for (BoardFace face : BoardFace.values()) {
                notifyRedstone(level, pos, state, directionOf(state, face));
            }
        }
    }
}
