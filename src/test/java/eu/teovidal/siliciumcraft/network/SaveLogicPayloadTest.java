package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;

/** Le paquet d'enregistrement d'un plan logique transporte aussi son brochage. */
class SaveLogicPayloadTest {

    @Test
    @DisplayName("Aller-retour réseau avec brochage")
    void roundTrips() {
        SaveLogicPayload sent = new SaveLogicPayload(new BlockPos(1, -2, 3), InteractionHand.OFF_HAND,
                LogicDesign.EMPTY, new Pinout(Map.of("A", new PinSlot(BoardFace.BOTTOM, 31))));
        ByteBuf buffer = Unpooled.buffer();
        SaveLogicPayload.STREAM_CODEC.encode(buffer, sent);
        assertEquals(sent, SaveLogicPayload.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }
}
