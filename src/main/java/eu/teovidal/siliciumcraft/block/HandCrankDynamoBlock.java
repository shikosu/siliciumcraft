package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Dynamo à manivelle : manivelle à l'avant, prise réseau à l'arrière. */
public class HandCrankDynamoBlock extends GridMachineBlock {

    public static final MapCodec<HandCrankDynamoBlock> CODEC = simpleCodec(HandCrankDynamoBlock::new);

    /** Encombrement en pixels, selon l'axe du rotor (nord-sud ou est-ouest). */
    private static final VoxelShape SHAPE_NORTH_SOUTH = Block.box(1, 0, 0, 15, 15, 16);
    private static final VoxelShape SHAPE_EAST_WEST = Block.box(0, 0, 1, 16, 15, 15);

    public HandCrankDynamoBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<HandCrankDynamoBlock> codec() {
        return CODEC;
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NORTH_SOUTH : SHAPE_EAST_WEST;
    }

    /**
     * Clic droit. La méthode est appelée côté client puis côté serveur : seul le serveur
     * agit, le client se contente d'annoncer un succès pour animer le bras du joueur.
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HandCrankDynamoBlockEntity dynamo) {
            dynamo.crank();
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.3F, 0.8F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HandCrankDynamoBlockEntity(pos, state);
    }

    /**
     * Notion Minecraft, <b>ticker</b> : la fonction que le jeu appelle 20 fois par seconde
     * pour cette BlockEntity. Renvoyer {@code null} signifie « rien à faire » ; c'est le cas
     * côté client, qui ne calcule jamais le réseau.
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.HAND_CRANK_DYNAMO.get(),
                (tickLevel, pos, tickState, dynamo) -> dynamo.serverTick());
    }
}
