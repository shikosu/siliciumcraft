package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Joueur → serveur : l'écran du clavier est fermé, la place est libre et les touches sont lâchées.
 */
public record LeaveKeyboardPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<LeaveKeyboardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "leave_keyboard"));

    public static final StreamCodec<ByteBuf, LeaveKeyboardPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(LeaveKeyboardPayload::new, LeaveKeyboardPayload::pos);

    @Override
    public Type<LeaveKeyboardPayload> type() {
        return TYPE;
    }
}
