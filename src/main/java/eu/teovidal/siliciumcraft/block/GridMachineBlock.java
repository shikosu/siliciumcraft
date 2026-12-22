package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Base des machines orientables avec <b>une seule</b> prise réseau (dynamo, convertisseurs).
 * À la pose, l'avant ({@link #FACING}) se tourne vers le joueur, comme un four.
 */
public abstract class GridMachineBlock extends BaseEntityBlock implements GridConnectable {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    protected GridMachineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** @return la face qui porte la prise réseau */
    public abstract Direction gridSide(BlockState state);

    @Override
    public final boolean connectsToGrid(BlockState state, Direction side) {
        return side == gridSide(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /**
     * Clic droit avec un objet en main. Si c'est un bloc à poser (un câble contre la prise, par
     * exemple), on saute l'action de la machine pour laisser la pose se faire, sans devoir
     * s'accroupir. Sinon, le jeu enchaîne sur {@code useWithoutItem}.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return stack.getItem() instanceof BlockItem
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Rotation par une structure ou un outil d'un autre mod. */
    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    /** {@code BaseEntityBlock} rend un bloc invisible par défaut ; on veut le modèle normal. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
