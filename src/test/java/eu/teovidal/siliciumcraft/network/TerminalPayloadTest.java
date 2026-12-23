package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.Optional;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TerminalPayloadTest {

    private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, value);
        T decoded = codec.decode(buffer);
        assertEquals(0, buffer.readableBytes());
        return decoded;
    }

    @Test
    @DisplayName("L'état de l'ordinateur et un morceau de fichier traversent le réseau")
    void roundTrips() {
        Monitor monitor = new Monitor(0x1234, IntStream.range(0, 32).boxed().toList(),
                Optional.of(CpuTrap.Cause.EBREAK), -1, true, 1.0e6);
        ComputerStatusPayload status = new ComputerStatusPayload(new BlockPos(1, 2, 3),
                Optional.of(ChassisStatus.NO_POWER),
                Optional.of(monitor), 0.5, 0.02);
        assertEquals(status, roundTrip(ComputerStatusPayload.STREAM_CODEC, status));
        ComputerStatusPayload alone = new ComputerStatusPayload(BlockPos.ZERO, Optional.empty(), Optional.empty(),
                0, 0);
        assertEquals(alone, roundTrip(ComputerStatusPayload.STREAM_CODEC, alone));

        UploadChunkPayload chunk = new UploadChunkPayload(BlockPos.ZERO, InteractionHand.OFF_HAND, "é.s", true,
                40_000, 16_384, new byte[] {1, 2, 3});
        UploadChunkPayload decoded = roundTrip(UploadChunkPayload.STREAM_CODEC, chunk);
        assertArrayEquals(chunk.data(), decoded.data());
        assertEquals(InteractionHand.OFF_HAND, decoded.hand());
        assertEquals(40_000, decoded.total());
    }

    @Test
    @DisplayName("Un paquet trop gros est refusé par le codec")
    void oversized() {
        String full = String.join("", Collections.nCopies(TerminalInputPayload.MAX_KEYS + 1, "a"));
        assertThrows(RuntimeException.class, () -> roundTrip(TerminalInputPayload.STREAM_CODEC,
                new TerminalInputPayload(BlockPos.ZERO, full.getBytes())));
        assertThrows(RuntimeException.class, () -> roundTrip(UploadChunkPayload.STREAM_CODEC,
                new UploadChunkPayload(BlockPos.ZERO, InteractionHand.MAIN_HAND, "", false, 1, 0,
                        new byte[ChunkAssembler.CHUNK_BYTES + 1])));
    }
}
