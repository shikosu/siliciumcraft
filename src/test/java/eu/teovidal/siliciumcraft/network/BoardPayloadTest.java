package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;

/** Aller-retour réseau des paquets de l'écran d'une carte, et du brochage d'un plan électronique. */
class BoardPayloadTest {

    private static final BlockPos POS = new BlockPos(1, -2, 3);

    private static <T> void roundTrips(StreamCodec<ByteBuf, T> codec, T sent) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, sent);
        assertEquals(sent, codec.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    private static BoardStatusPayload status(List<BoardStatusPayload.Port> ports) {
        return new BoardStatusPayload(POS, BoardStatus.State.REFUSED, "ALU",
                Optional.of(new ErcIssue(ErcIssue.Code.BAD_CIRCUIT, new GridPoint(2, -3), "R1")), 12.0, 7.0e-3,
                1.0e-2, 0.5, 1_000_000_000L, ports, BoardSupply.TUBE_250V, 0.54,
                List.of(new BurntPart("resistor", "R3"), new BurntPart("npn", "Q1")),
                Optional.of(250.0), Optional.empty());
    }

    @Test
    @DisplayName("Paquets de l'écran : aller-retour")
    void boardPayloads() {
        roundTrips(OpenBoardPayload.STREAM_CODEC, new OpenBoardPayload(POS));
        roundTrips(WatchBoardPayload.STREAM_CODEC, new WatchBoardPayload(POS));
        roundTrips(SetSlowdownPayload.STREAM_CODEC, new SetSlowdownPayload(POS, -5));
        roundTrips(BoardStatusPayload.STREAM_CODEC, status(List.of(
                new BoardStatusPayload.Port(new BoardPort("D", 8, false), new PinSlot(BoardFace.TOP, 0),
                        Optional.of(new BusWord(1, 2, -1)), 15),
                new BoardStatusPayload.Port(new BoardPort("A", 1, true), new PinSlot(BoardFace.LEFT, 31),
                        Optional.empty(), BoardStatusPayload.NO_REDSTONE))));
    }

    @Test
    @DisplayName("Composants grillés : les huit premiers sont gardés, dans l'ordre")
    void burntPartsAreBounded() {
        List<Part> burnt = IntStream.rangeClosed(1, 6)
                .mapToObj(i -> new Part("resistor", 0, 0, Orientation.R0, "R" + i, Map.of())).toList();
        List<BurntPart> kept = BurntPart.append(BurntPart.append(List.of(), burnt), burnt);
        assertEquals(BurntPart.MAX_KEPT, kept.size());
        assertEquals(List.of("R1", "R2", "R3", "R4", "R5", "R6", "R1", "R2"),
                kept.stream().map(BurntPart::ref).toList());
        roundTrips(BurntPart.STREAM_CODEC, kept);
    }

    @Test
    @DisplayName("Une liste de ports plus longue qu'une carte est refusée au décodage")
    void boundedPorts() {
        BoardStatusPayload.Port port = new BoardStatusPayload.Port(new BoardPort("A", 1, true),
                new PinSlot(BoardFace.LEFT, 0), Optional.empty(), 0);
        List<BoardStatusPayload.Port> tooMany = java.util.Collections.nCopies(
                BoardStatusPayload.MAX_PORTS + 1, port);
        assertThrows(RuntimeException.class, () -> {
            ByteBuf buffer = Unpooled.buffer();
            BoardStatusPayload.STREAM_CODEC.encode(buffer, status(tooMany));
            BoardStatusPayload.STREAM_CODEC.decode(buffer);
        });
    }

    @Test
    @DisplayName("Un état inconnu est une erreur de décodage ordinaire")
    void unknownState() {
        ByteBuf buffer = Unpooled.buffer();
        BlockPos.STREAM_CODEC.encode(buffer, POS);
        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.encode(buffer, "EXPLODED");
        assertThrows(DecoderException.class, () -> BoardStatusPayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    @DisplayName("L'enregistrement d'un plan électronique transporte son brochage")
    void savesSchematicPinout() {
        roundTrips(SaveDesignPayload.STREAM_CODEC, new SaveDesignPayload(POS, InteractionHand.OFF_HAND,
                SchematicDesign.EMPTY, new Pinout(Map.of("A", new PinSlot(BoardFace.BOTTOM, 31)))));
    }
}
