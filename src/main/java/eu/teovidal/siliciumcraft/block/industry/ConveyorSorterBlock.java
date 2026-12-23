package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import eu.teovidal.siliciumcraft.block.SignalConnectable;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Aiguillage : un segment à trois sorties. Chacune peut avoir un filtre, posé d'un clic sur son bord ; un
 * câble de bus sur le dessous choisit la sortie à la place des filtres.
 */
public class ConveyorSorterBlock extends ConveyorBlock implements SignalConnectable {

    public static final MapCodec<ConveyorSorterBlock> CODEC = simpleCodec(ConveyorSorterBlock::new);

    /** Distance du centre à laquelle commence le bord du dessus, en blocs. */
    private static final double EDGE_START = 0.25;

    private static final String FILTER_SET = "message.siliciumcraft.filter.set";
    private static final String FILTER_CLEARED = "message.siliciumcraft.filter.cleared";

    public ConveyorSorterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends ConveyorSorterBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean sendsTo(BlockState state, Direction side) {
        return side.getAxis().isHorizontal() && side != state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean connectsToSignals(BlockState state, Direction side) {
        return side == Direction.DOWN;
    }

    /**
     * @return la sortie visée : celle du côté cliqué, ou du bord le plus proche sur le dessus, car des
     *         convoyeurs voisins cachent les côtés ; {@code null} au centre et du côté de l'entrée
     */
    @Nullable
    private Direction exitAt(BlockState state, BlockHitResult hit) {
        Direction side = hit.getDirection();
        if (side == Direction.UP) {
            Vec3 fromCenter = hit.getLocation().subtract(hit.getBlockPos().getCenter());
            if (Math.max(Math.abs(fromCenter.x), Math.abs(fromCenter.z)) < EDGE_START) {
                return null;
            }
            side = Direction.getNearest(fromCenter.x, 0, fromCenter.z);
        }
        return sendsTo(state, side) ? side : null;
    }

    /** Un clic sur le bord d'une sortie, objet en main, lui donne ce filtre. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        Direction side = exitAt(state, hitResult);
        if (stack.isEmpty() || side == null
                || !(level.getBlockEntity(pos) instanceof ConveyorSorterBlockEntity sorter)
                || stack.getItem() instanceof BlockItem && player.isSecondaryUseActive()) {
            return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
        }
        if (Block.byItem(stack.getItem()) instanceof IndustrialPart) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // on prolonge la ligne
        }
        if (!level.isClientSide) {
            sorter.setFilter(side, new ItemStack(stack.getItem())); // sans contenu ni nom : on compare l'objet
            player.displayClientMessage(Component.translatable(FILTER_SET, stack.getHoverName()), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Un clic à main vide sur le bord d'une sortie retire son filtre. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        Direction side = exitAt(state, hitResult);
        if (side == null || !(level.getBlockEntity(pos) instanceof ConveyorSorterBlockEntity sorter)) {
            return super.useWithoutItem(state, level, pos, player, hitResult);
        }
        if (!level.isClientSide) {
            sorter.setFilter(side, ItemStack.EMPTY);
            player.displayClientMessage(Component.translatable(FILTER_CLEARED), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConveyorSorterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CONVEYOR_SORTER.get(), level.isClientSide
                ? (tickLevel, pos, tickState, sorter) -> sorter.clientTick()
                : (tickLevel, pos, tickState, sorter) -> sorter.serverTick());
    }
}
