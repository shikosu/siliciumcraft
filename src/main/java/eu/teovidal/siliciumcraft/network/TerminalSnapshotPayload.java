package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur vers client : tout l'écran d'un terminal ({@link TerminalBuffer#save}).
 *
 * @param open {@code true} : le joueur vient d'utiliser le bloc, ouvrir l'écran
 */
public record TerminalSnapshotPayload(BlockPos pos, byte[] screen, boolean open) implements CustomPacketPayload {

    public static final Type<TerminalSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "terminal_snapshot"));

    public static final StreamCodec<ByteBuf, TerminalSnapshotPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TerminalSnapshotPayload::pos,
            ByteBufCodecs.byteArray(TerminalBuffer.SAVED_BYTES), TerminalSnapshotPayload::screen,
            ByteBufCodecs.BOOL, TerminalSnapshotPayload::open,
            TerminalSnapshotPayload::new);

    @Override
    public Type<TerminalSnapshotPayload> type() {
        return TYPE;
    }
}
