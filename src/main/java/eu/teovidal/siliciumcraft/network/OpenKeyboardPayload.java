package eu.teovidal.siliciumcraft.network;

import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → client : ouvrir l'écran du bloc clavier. Ce joueur y est assis jusqu'à un {@link LeaveKeyboardPayload}.
 *
 * @param rack rack relié à ce clavier ; vide s'il n'y en a pas : l'écran le dit, et reste muet
 */
public record OpenKeyboardPayload(BlockPos pos, Optional<BlockPos> rack) implements CustomPacketPayload {

    public static final Type<OpenKeyboardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "open_keyboard"));

    public static final StreamCodec<ByteBuf, OpenKeyboardPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, OpenKeyboardPayload::pos,
                    ByteBufCodecs.optional(BlockPos.STREAM_CODEC), OpenKeyboardPayload::rack,
                    OpenKeyboardPayload::new);

    @Override
    public Type<OpenKeyboardPayload> type() {
        return TYPE;
    }
}
