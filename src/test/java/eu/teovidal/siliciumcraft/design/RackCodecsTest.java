package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

class RackCodecsTest {

    @Test
    void settingsSurviveTheDiskAndTheNetwork() {
        RackSettings settings = new RackSettings(
                List.of(new RackSettings.Cable(0, 1, JackSignal.AUDIO), new RackSettings.Cable(RackSource.GATE_B.origin(), 3, JackSignal.PITCH)),
                List.of(new RackSettings.Level(2, JackSignal.CONTROL, 1.0 / 3.0)),
                List.of(new RackSettings.Pot(7, 3, 0.1)),
                new BusTaps(List.of(0, 8, 16, 24, 0, 0, 0, 8), List.of(31, 0)), 1, 0.7);
        for (RackSettings original : List.of(settings, RackSettings.EMPTY)) {
            assertEquals(original, RackCodecs.SETTINGS.encodeStart(NbtOps.INSTANCE, original)
                    .flatMap(tag -> RackCodecs.SETTINGS.parse(NbtOps.INSTANCE, tag)).getOrThrow());
            ByteBuf buffer = Unpooled.buffer();
            RackCodecs.SETTINGS_STREAM.encode(buffer, original);
            assertEquals(original, RackCodecs.SETTINGS_STREAM.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        }
    }

    /** Une sauvegarde abîmée donne une erreur de codec, jamais une exception. */
    @Test
    void damagedSettingsAreErrors() {
        for (String json : List.of("{\"volume\":2.0}", "{\"output\":8}",
                "{\"taps\":{\"converters\":[0,0,0,0,0,0,0,3],\"gates\":[0,0]}}",
                "{\"taps\":{\"converters\":[0,0,0,0,0,0,0,0],\"gates\":[0,32]}}",
                "{\"cables\":[{\"from\":12,\"to\":0,\"input\":\"AUDIO\"}]}",
                "{\"levels\":[{\"slot\":0,\"input\":\"PITCH\",\"volts\":1e300}]}",
                "{\"cables\":[{\"from\":0,\"to\":9,\"input\":\"AUDIO\"}]}",
                "{\"cables\":[{\"from\":0,\"to\":1,\"input\":\"LIGHT\"}]}",
                "{\"cables\":[{\"from\":0,\"to\":1,\"input\":\"AUDIO\"},{\"from\":2,\"to\":1,\"input\":\"AUDIO\"}]}")) {
            assertTrue(RackCodecs.SETTINGS.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError(), json);
        }
    }

    @Test
    void editsSurviveTheNetwork() {
        for (RackEdit edit : List.of(new RackEdit.Plug(0, 7, JackSignal.GATE), new RackEdit.Unplug(3, JackSignal.AUDIO),
                new RackEdit.PlugOutput(RackSettings.NO_OUTPUT), new RackEdit.SetLevel(1, JackSignal.PITCH, -1.0 / 12.0),
                new RackEdit.TurnPot(2, 3, 0.1), new RackEdit.SetVolume(0.9),
                new RackEdit.TapConverter(6, 24), new RackEdit.TapGate(1, 31))) {
            ByteBuf buffer = Unpooled.buffer();
            RackCodecs.EDIT.encode(buffer, edit);
            assertEquals(edit, RackCodecs.EDIT.decode(buffer));
            assertEquals(0, buffer.readableBytes(), "octets oubliés après " + edit);
        }
    }

    @Test
    void signalsSurviveTheNetwork() {
        ByteBuf buffer = Unpooled.buffer();
        BusWord word = new BusWord(0x80000001, 0x7FFF0000, 6);
        RackCodecs.BUS_WORD.encode(buffer, word);
        assertEquals(word, RackCodecs.BUS_WORD.decode(buffer));
        for (int semitone : new int[] {-60, 0, 60}) {
            RackSignals.Key key = new RackSignals.Key(semitone, semitone == 0);
            RackCodecs.KEY.encode(buffer, key);
            assertEquals(key, RackCodecs.KEY.decode(buffer));
        }
        assertEquals(0, buffer.readableBytes());
        assertThrows(DecoderException.class, () -> RackCodecs.KEY.decode(Unpooled.buffer().writeByte(61).writeBoolean(true)));
    }

    @Test
    void anUnknownEditIsRefused() {
        assertThrows(DecoderException.class, () -> RackCodecs.EDIT.decode(Unpooled.buffer().writeByte(8)));
    }
}
