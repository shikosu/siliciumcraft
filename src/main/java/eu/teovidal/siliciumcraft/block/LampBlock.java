package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Lampe à incandescence 12 V / 10 W ; {@link #LIT} est piloté par {@link LampBlockEntity}. */
public class LampBlock extends BaseEntityBlock implements GridConnectable {

    public static final MapCodec<LampBlock> CODEC = simpleCodec(LampBlock::new);

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Niveau de lumière d'une lampe allumée (0 à 15). */
    private static final int LIT_LIGHT_LEVEL = 15;

    /** Socle et ampoule, en pixels (16 par bloc). */
    private static final VoxelShape SHAPE =
            Shapes.or(Block.box(2, 0, 2, 14, 6, 14), Block.box(4, 6, 4, 12, 15.5, 12));

    public LampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    /** Fonction donnée aux propriétés du bloc : lumière émise selon l'état. */
    public static int lightLevel(BlockState state) {
        return state.getValue(LIT) ? LIT_LIGHT_LEVEL : 0;
    }

    @Override
    protected MapCodec<LampBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    /** La lampe se raccorde par n'importe quelle face. */
    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        return true;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** {@code BaseEntityBlock} rend un bloc invisible par défaut ; on veut le modèle JSON normal. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LampBlockEntity(pos, state);
    }
}
