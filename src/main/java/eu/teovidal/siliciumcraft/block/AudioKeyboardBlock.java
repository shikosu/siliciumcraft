package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.network.OpenKeyboardPayload;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

/** Bloc clavier ({@code docs/15-AUDIO.md} §9) : un joueur à la fois s'y assied pour jouer sur le rack relié. */
public class AudioKeyboardBlock extends AudioPeripheralBlock {

    public static final MapCodec<AudioKeyboardBlock> CODEC = simpleCodec(AudioKeyboardBlock::new);

    public static final String BUSY_KEY = "message.siliciumcraft.audio_keyboard.busy";

    /** Encombrement du modèle en pixels : 16 de large, 5 de haut, 10 de profondeur, centré. */
    private static final VoxelShape SHAPE_NORTH_SOUTH = box(0, 0, 3, 16, 5, 13);
    private static final VoxelShape SHAPE_EAST_WEST = box(3, 0, 0, 13, 5, 16);

    public AudioKeyboardBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<AudioKeyboardBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NORTH_SOUTH : SHAPE_EAST_WEST;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        // Un robot d'un autre mod n'a pas d'écran à fermer : il garderait la place.
        if (player instanceof ServerPlayer serverPlayer && !player.isFakePlayer()
                && level.getBlockEntity(pos) instanceof AudioKeyboardBlockEntity keyboard) {
            if (keyboard.sit(serverPlayer)) {
                PacketDistributor.sendToPlayer(serverPlayer, new OpenKeyboardPayload(pos, keyboard.linkedRack()));
            } else {
                serverPlayer.displayClientMessage(Component.translatable(BUSY_KEY), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AudioKeyboardBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.AUDIO_KEYBOARD.get(),
                (tickLevel, pos, tickState, keyboard) -> keyboard.serverTick());
    }
}
