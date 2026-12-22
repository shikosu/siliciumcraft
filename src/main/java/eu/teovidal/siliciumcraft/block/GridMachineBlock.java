package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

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
