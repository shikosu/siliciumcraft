package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client vers serveur : ce que le joueur fait dans le débogueur.
 *
 * @param address adresse visée, si {@code target} est vide
 * @param target  étiquette ou adresse tapée ; c'est le serveur qui connaît les étiquettes
 */
public record DebuggerPayload(BlockPos pos, Action action, int address, String target)
        implements CustomPacketPayload {

    public enum Action { OPEN, CLOSE, BREAKPOINT, CODE, FOLLOW, MEMORY }

    public static final int MAX_TARGET_LENGTH = 40;

    public static final Type<DebuggerPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "debugger"));

    /** Un numéro hors de la liste, ou un texte trop long, est refusé au décodage. */
    public static final StreamCodec<ByteBuf, DebuggerPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DebuggerPayload::pos,
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), DebuggerPayload::action,
            ByteBufCodecs.INT, DebuggerPayload::address,
            ByteBufCodecs.stringUtf8(MAX_TARGET_LENGTH), DebuggerPayload::target,
            DebuggerPayload::new);

    @Override
    public Type<DebuggerPayload> type() {
        return TYPE;
    }
}
