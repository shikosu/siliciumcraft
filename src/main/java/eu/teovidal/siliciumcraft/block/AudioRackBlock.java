package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.item.RackModuleItem;
import eu.teovidal.siliciumcraft.network.OpenRackPayload;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Rack de synthé ({@code docs/15-AUDIO.md} §8) : 8 emplacements sur la face avant, alimentation par l'arrière, bus sur
 * les quatre autres faces.
 */
@EventBusSubscriber(modid = SiliciumCraft.MODID)
public class AudioRackBlock extends GridMachineBlock implements SignalConnectable {

    public static final MapCodec<AudioRackBlock> CODEC = simpleCodec(AudioRackBlock::new);

    /** Voyant : le rack joue. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public AudioRackBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected MapCodec<AudioRackBlock> codec() {
        return CODEC;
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

    @Override
    public boolean connectsToSignals(BlockState state, Direction side) {
        return side.getAxis() != state.getValue(FACING).getAxis();
    }

    /** Un module se pose dans l'emplacement libre visé ; le cordon, lui, agit par {@code Item.useOn}. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof AudioCableItem) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.getItem() instanceof RackModuleItem && level.getBlockEntity(pos) instanceof AudioRackBlockEntity rack) {
            var slot = RackGeometry.slotAt(state.getValue(FACING), hit);
            if (slot.isPresent() && rack.module(slot.getAsInt()).isEmpty() && RackModuleItem.isReadable(stack)) {
                if (!level.isClientSide) {
                    rack.insert(slot.getAsInt(), stack.consumeAndReturn(1, player));
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** Accroupi avec un objet en main gauche, le jeu n'appelle pas le bloc visé : le module resterait coincé. */
    @SubscribeEvent
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().isEmpty()
                && event.getLevel().getBlockState(event.getPos()).getBlock() instanceof AudioRackBlock) {
            event.setUseBlock(TriState.TRUE);
        }
    }

    /** Accroupi, main vide, sur un module : il revient dans la main. Sinon la façade s'ouvre. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof AudioRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        var slot = RackGeometry.slotAt(state.getValue(FACING), hit);
        if (player.isSecondaryUseActive() && player.getMainHandItem().isEmpty() && slot.isPresent()
                && !rack.module(slot.getAsInt()).isEmpty()) {
            if (!level.isClientSide) {
                player.setItemInHand(InteractionHand.MAIN_HAND, rack.extract(slot.getAsInt()));
            }
        } else if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new OpenRackPayload(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof AudioRackBlockEntity rack) {
            Containers.dropContents(level, pos, rack.modules());
            rack.releaseKey();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AudioRackBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.AUDIO_RACK.get(),
                (tickLevel, pos, tickState, rack) -> rack.serverTick());
    }
}
