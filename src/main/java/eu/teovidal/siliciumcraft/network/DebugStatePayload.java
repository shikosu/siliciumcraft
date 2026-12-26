package eu.teovidal.siliciumcraft.network;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.HostDebugger;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.DebugView;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur vers client : ce que montre le débogueur, envoyé aux seuls joueurs qui l'ont ouvert. */
public record DebugStatePayload(BlockPos pos, HostDebugger.Snapshot state) implements CustomPacketPayload {

    /** Une étiquette par ligne, par cible de saut et par point d'arrêt, au plus. */
    private static final int MAX_LABELS = 2 * DebugView.CODE_WORDS + Computer.MAX_BREAKPOINTS;

    public static final Type<DebugStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "debug_state"));

    public static final StreamCodec<FriendlyByteBuf, DebugStatePayload> STREAM_CODEC =
            StreamCodec.of(DebugStatePayload::write, DebugStatePayload::read);

    private static void write(FriendlyByteBuf buffer, DebugStatePayload payload) {
        DebugView view = payload.state.view();
        buffer.writeBlockPos(payload.pos);
        buffer.writeInt(view.codeStart());
        writeInts(buffer, view.code());
        buffer.writeInt(view.memoryStart());
        buffer.writeByteArray(view.memory());
        writeInts(buffer, view.breakpoints());
        buffer.writeVarInt(payload.state.labels().size());
        for (SymbolTable.Entry label : payload.state.labels()) {
            buffer.writeInt(label.address());
            buffer.writeUtf(label.name(), SymbolTable.MAX_NAME_LENGTH);
        }
        buffer.writeBoolean(payload.state.followsPc());
    }

    private static DebugStatePayload read(FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        int codeStart = buffer.readInt();
        List<Integer> code = readInts(buffer, DebugView.CODE_WORDS);
        int memoryStart = buffer.readInt();
        byte[] memory = buffer.readByteArray(DebugView.MEMORY_BYTES);
        List<Integer> breakpoints = readInts(buffer, Computer.MAX_BREAKPOINTS);
        int count = readCount(buffer, MAX_LABELS);
        List<SymbolTable.Entry> labels = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            labels.add(new SymbolTable.Entry(buffer.readInt(), buffer.readUtf(SymbolTable.MAX_NAME_LENGTH)));
        }
        return new DebugStatePayload(pos, new HostDebugger.Snapshot(
                new DebugView(codeStart, code, memoryStart, memory, breakpoints), labels, buffer.readBoolean()));
    }

    private static void writeInts(FriendlyByteBuf buffer, List<Integer> values) {
        buffer.writeVarInt(values.size());
        values.forEach(buffer::writeInt);
    }

    private static int readCount(FriendlyByteBuf buffer, int max) {
        int count = buffer.readVarInt();
        if (count < 0 || count > max) {
            throw new DecoderException("Trop d'éléments : " + count);
        }
        return count;
    }

    private static List<Integer> readInts(FriendlyByteBuf buffer, int max) {
        int count = readCount(buffer, max);
        List<Integer> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(buffer.readInt());
        }
        return values;
    }

    @Override
    public Type<DebugStatePayload> type() {
        return TYPE;
    }
}
