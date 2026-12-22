package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * Câble de cuivre de 1,5 mm².
 *
 * <p>{@link PipeBlock} (la base de la plante de chorus) fournit les six propriétés
 * {@code north … down} et la forme « cœur + bras ». Ces propriétés servent à l'affichage
 * et à la collision ; le calcul électrique, lui, est fait par le réseau
 * ({@code GridNetwork}) à partir de la même règle de raccordement.
 *
 * <p>Notion Minecraft, <b>BlockState</b> : un bloc et une valeur pour chacune de ses
 * propriétés. Toutes les combinaisons sont créées au démarrage (ici 2⁶ = 64) et un monde
 * ne stocke que leur numéro. {@code setValue} ne modifie donc rien : il renvoie un autre
 * état déjà existant, comme un {@code with} de C#.
 */
public class CableBlock extends PipeBlock implements EntityBlock, GridConnectable {

    /** Codec exigé par le jeu pour décrire le bloc en JSON ; aucun champ propre à ajouter. */
    public static final MapCodec<CableBlock> CODEC = simpleCodec(CableBlock::new);

    /** Demi-largeur du câble en blocs : 3/16, soit une section de 6×6 pixels. */
    private static final float APOTHEM = 3.0F / 16.0F;

    public CableBlock(Properties properties) {
        super(APOTHEM, properties);
        BlockState state = stateDefinition.any();
        for (Direction side : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(side), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<CableBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    /** Un câble se raccorde par toutes ses faces. */
    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        return true;
    }

    /** À la pose : un bras vers chaque voisin qui présente une prise. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction side : Direction.values()) {
            BlockState neighbour = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            state = withArm(state, side, neighbour);
        }
        return state;
    }

    /** Appelée quand le voisin du côté {@code side} change : on met à jour le bras de ce côté. */
    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return withArm(state, side, neighbour);
    }

    private static BlockState withArm(BlockState state, Direction side, BlockState neighbour) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(side),
                GridConnectable.canConnect(neighbour, side.getOpposite()));
    }

    /** Un câble est trop fin pour arrêter la lumière du ciel ({@code PipeBlock} l'arrête par défaut). */
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CableBlockEntity(pos, state);
    }
}
