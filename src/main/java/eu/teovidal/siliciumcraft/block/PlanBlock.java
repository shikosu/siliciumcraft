package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Base des blocs sur lesquels on pose un plan (établis, banc de test). Orientables,
 * l'avant vers le joueur ; sans BlockEntity : tout est dans le plan.
 */
public abstract class PlanBlock extends HorizontalDirectionalBlock {

    protected PlanBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** @return le genre de plan que ce bloc accepte */
    protected DeferredItem<?> plan() {
        return ModItems.SCHEMATIC_PLAN;
    }

    /** Action du bloc sur le plan tenu dans cette main, côté serveur. */
    protected abstract void usePlan(ServerPlayer player, BlockPos pos, InteractionHand hand);

    /** @return la clé du message d'aide affiché quand on n'a pas de plan en main */
    protected abstract String helpKey();

    /**
     * Forme d'un établi : une table et un panneau à l'arrière. Dimensions en pixels, 16 par bloc.
     *
     * @param front direction de l'avant du bloc
     * @param top   hauteur de la table
     * @param rim   hauteur du haut du panneau
     * @param depth épaisseur du panneau
     */
    protected static VoxelShape table(Direction front, double top, double rim, double depth) {
        VoxelShape panel = switch (front) {
            case SOUTH -> Block.box(0, top, 0, 16, rim, depth);
            case EAST -> Block.box(0, top, 0, depth, rim, 16);
            case WEST -> Block.box(16 - depth, top, 0, 16, rim, 16);
            default -> Block.box(0, top, 16 - depth, 16, rim, 16);
        };
        return Shapes.or(Block.box(0, 0, 0, 16, top, 16), panel);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(plan().get())) {
            if (player instanceof ServerPlayer serverPlayer) {
                usePlan(serverPlayer, pos, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // Un bloc se pose contre l'établi ; une fiche s'apprend : on laisse l'item agir.
        return stack.getItem() instanceof BlockItem || stack.is(ModItems.INVENTION_SHEET)
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        // Plan dans l'autre main : laisser le jeu réessayer avec elle.
        if (player.getOffhandItem().is(plan().get())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable(helpKey()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
