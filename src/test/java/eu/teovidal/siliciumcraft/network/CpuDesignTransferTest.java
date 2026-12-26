package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;

/** Le plus gros plan qu'on sache dessiner, un processeur, passe-t-il le disque et le réseau ? */
class CpuDesignTransferTest {

    @Test
    @DisplayName("Un processeur dessiné fait l'aller-retour NBT et réseau ; tailles affichées")
    void roundTripsACpu() throws IOException {
        LogicDesign design = CpuDesign.build();

        SaveLogicPayload sent = new SaveLogicPayload(BlockPos.ZERO, InteractionHand.MAIN_HAND, design, Pinout.EMPTY);
        ByteBuf buffer = Unpooled.buffer();
        SaveLogicPayload.STREAM_CODEC.encode(buffer, sent);
        int network = buffer.readableBytes();
        assertEquals(sent, SaveLogicPayload.STREAM_CODEC.decode(buffer));

        Tag tag = LogicCodecs.CODEC.encodeStart(NbtOps.INSTANCE, design).getOrThrow();
        assertEquals(design, LogicCodecs.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow());
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        NbtIo.writeAnyTag(tag, new DataOutputStream(raw));
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(packed)) {
            raw.writeTo(gzip);
        }
        System.out.printf("réseau %d octets ; NBT %d octets (%d compressés), %d comptés par NbtAccounter%n",
                network, raw.size(), packed.size(), tag.sizeInBytes());
    }
}
