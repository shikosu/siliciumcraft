package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.VarInt;

/** Brochage et référence de plan : aller-retour et données malveillantes. */
class BoardCodecsTest {

    private static final Pinout PINOUT = new Pinout(Map.of("A", new PinSlot(BoardFace.LEFT, 0),
            "Q", new PinSlot(BoardFace.TOP, 31)));

    @Test
    @DisplayName("Aller-retour disque et réseau")
    void roundTrips() {
        assertEquals(PINOUT, BoardCodecs.PINOUT.parse(NbtOps.INSTANCE,
                BoardCodecs.PINOUT.encodeStart(NbtOps.INSTANCE, PINOUT).getOrThrow()).getOrThrow());
        DesignRef ref = new DesignRef("Compteur", "a".repeat(64));
        assertEquals(ref, BoardCodecs.DESIGN_REF.parse(NbtOps.INSTANCE,
                BoardCodecs.DESIGN_REF.encodeStart(NbtOps.INSTANCE, ref).getOrThrow()).getOrThrow());
        ByteBuf buffer = Unpooled.buffer();
        BoardCodecs.PINOUT_STREAM.encode(buffer, PINOUT);
        BoardCodecs.DESIGN_REF_STREAM.encode(buffer, ref);
        assertEquals(PINOUT, BoardCodecs.PINOUT_STREAM.decode(buffer));
        assertEquals(ref, BoardCodecs.DESIGN_REF_STREAM.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    @DisplayName("Rang ou face impossible, carte de taille absurde : refusés sans exception inattendue")
    void rejectsBadData() {
        for (String slot : new String[] {"{\"face\":\"LEFT\",\"rank\":32}", "{\"face\":\"BACK\",\"rank\":0}"}) {
            assertTrue(BoardCodecs.PINOUT.parse(JsonOps.INSTANCE,
                    JsonParser.parseString("{\"A\":" + slot + "}")).isError(), slot);
        }
        ByteBuf huge = Unpooled.buffer();
        VarInt.write(huge, Integer.MAX_VALUE);
        assertThrows(DecoderException.class, () -> BoardCodecs.PINOUT_STREAM.decode(huge));
    }
}
