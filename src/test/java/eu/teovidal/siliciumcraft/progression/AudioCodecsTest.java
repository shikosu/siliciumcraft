package eu.teovidal.siliciumcraft.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.network.AudioReportPayload;
import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;

/** Aller-retour des codecs audio et refus des données hors limites. */
class AudioCodecsTest {

    private static AudioInvention invention(AudioModule module) {
        return new AudioInvention(UUID.randomUUID(), "Dev", module, new AudioSheet().sallenKey().design());
    }

    private static <T> T networkRoundTrip(StreamCodec<ByteBuf, T> codec, T value) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, value);
        T decoded = codec.decode(buffer);
        assertEquals(0, buffer.readableBytes());
        return decoded;
    }

    @Test
    @DisplayName("Les six modules font l'aller-retour, sur le disque et sur le réseau, sans arrondi")
    void everyModuleRoundTrips() {
        for (AudioModule module : AudioSamples.modules()) {
            AudioInvention invention = invention(module);
            Tag tag = AudioInvention.CODEC.encodeStart(NbtOps.INSTANCE, invention).getOrThrow();
            assertEquals(invention, AudioInvention.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow());
            assertEquals(invention, networkRoundTrip(AudioInvention.STREAM_CODEC, invention));
            AudioReportPayload payload = new AudioReportPayload("VCO", new AudioReport.Accepted(module, 1234));
            assertEquals(payload, networkRoundTrip(AudioReportPayload.STREAM_CODEC, payload));
        }
    }

    @Test
    void refusalRoundTrips() {
        AudioReportPayload payload = new AudioReportPayload("VCA", new AudioReport.Rejected(
                AudioReport.Reason.BIT_ORDER, List.of("D1", "0.5", "D0", "1")));
        assertEquals(payload, networkRoundTrip(AudioReportPayload.STREAM_CODEC, payload));
    }

    @Test
    void longRefusalValuesAreCut() {
        AudioReportPayload payload = new AudioReportPayload("", new AudioReport.Rejected(
                AudioReport.Reason.SEVERAL_OUTPUTS, List.of("J1, ".repeat(1000))));
        assertEquals(payload, networkRoundTrip(AudioReportPayload.STREAM_CODEC, payload));
    }

    /** Le module écrit en JSON, modifié, doit être refusé par une erreur et non par une exception. */
    private static void assertRefused(AudioModule module, Consumer<JsonObject> damage) {
        JsonObject json = AudioCodecs.MODULE.encodeStart(JsonOps.INSTANCE, module).getOrThrow().getAsJsonObject();
        damage.accept(json);
        assertTrue(AudioCodecs.MODULE.parse(JsonOps.INSTANCE, json).isError(), json::toString);
    }

    @Test
    void typesHaveStableIdentifiers() {
        List<String> ids = AudioSamples.modules().stream().map(module -> AudioCodecs.MODULE
                .encodeStart(JsonOps.INSTANCE, module).getOrThrow().getAsJsonObject().get("type").getAsString())
                .toList();
        assertEquals(List.of("oscillator", "filter", "controlled_amplifier", "envelope", "converter", "percussion"),
                ids);
    }

    @Test
    void refusesDamagedModulesOnDisk() {
        AudioModule oscillator = AudioSamples.modules().get(0);
        assertRefused(oscillator, json -> json.addProperty("type", "vocoder"));
        assertRefused(oscillator, json -> json.addProperty("power_w", Double.NaN));
        assertRefused(oscillator, json -> json.addProperty("power_w", Double.POSITIVE_INFINITY));
        assertRefused(oscillator, json -> json.addProperty("power_w", 1.0e18));
        assertRefused(oscillator, json -> json.getAsJsonArray("wave").set(3, new JsonPrimitive(-1.0e18)));
        assertRefused(oscillator, json -> json.getAsJsonArray("wave").add(new JsonPrimitive(0.0))); // trop longue
        assertRefused(oscillator, json -> json.getAsJsonArray("wave").remove(0)); // trop courte
        assertRefused(oscillator, json -> {
            JsonElement note = json.getAsJsonArray("notes").get(0);
            for (int i = 0; i < AudioModule.MAX_COMMANDS; i++) {
                json.getAsJsonArray("notes").add(note.deepCopy());
            }
        });
    }

    /** Sans ces refus, l'écran des mesures diviserait par zéro ou chercherait un point qui n'existe pas. */
    @Test
    void refusesModulesThatCannotBeDrawn() {
        List<AudioModule> modules = AudioSamples.modules();
        for (double hz : new double[] {0.0, -5.0}) {
            assertRefused(modules.get(0), json -> json.getAsJsonArray("notes").get(0).getAsJsonObject()
                    .addProperty("frequency_hz", hz));
        }
        assertRefused(modules.get(1), json -> json.getAsJsonArray("points").get(1).getAsJsonObject()
                .addProperty("command_v", -100.0));
        assertRefused(modules.get(2), json -> json.getAsJsonArray("points").get(1).getAsJsonObject()
                .addProperty("control_v", -100.0));
        for (String curve : List.of("opened", "closed", "closed_at_peak")) {
            assertRefused(modules.get(3), json -> json.getAsJsonArray(curve).get(0).getAsJsonObject()
                    .addProperty("time_s", 5.0e-7));
            assertRefused(modules.get(3), json -> json.getAsJsonArray(curve).get(1).getAsJsonObject()
                    .addProperty("time_s", 0.0));
        }
        assertRefused(modules.get(4), json -> json.addProperty("full_v", -1.0));
    }

    /** Un rack désigne une entrée par son signal : avec deux entrées son, un tel filtre faisait taire tous les racks. */
    @Test
    void refusesAFilterCommandedByASound() {
        AudioModule filter = AudioSamples.modules().get(1);
        for (String signal : List.of("AUDIO", "GATE", "LIGHT")) {
            assertRefused(filter, json -> json.addProperty("command", signal));
        }
    }

    /** Un coup abîmé bloquerait la voix ou le tracé ; une grille incomplète ferait lire un coup qui n'existe pas. */
    @Test
    void refusesADamagedPercussion() {
        AudioModule percussion = AudioSamples.modules().get(5);
        assertRefused(percussion, json -> json.getAsJsonArray("hits").remove(1));
        assertRefused(percussion, json -> firstHit(json).addProperty("accent_v", 3.0));
        assertRefused(percussion, json -> json.getAsJsonArray("commands").set(0, new JsonPrimitive("CONTROL")));
        assertRefused(percussion, json -> json.getAsJsonArray("commands").set(0, new JsonPrimitive("GATE")));
        assertRefused(percussion, json -> firstHit(json).getAsJsonArray("points").set(0, new JsonPrimitive(1 << 16)));
        assertRefused(percussion, json -> firstHit(json).getAsJsonArray("points").set(1, new JsonPrimitive(5)));
        assertRefused(percussion, json -> firstHit(json).getAsJsonArray("points")
                .set(1, new JsonPrimitive(1 << 16 | 0x8000))); // −32768, hors du format
        assertRefused(percussion, json -> {
            for (int i = 0; i < AudioModule.MAX_HIT_POINTS; i++) {
                firstHit(json).getAsJsonArray("points").add(new JsonPrimitive(1 << 16));
            }
        });
        for (double impossible : new double[] {0.0, -1.0, Double.NaN}) {
            assertRefused(percussion, json -> firstHit(json).getAsJsonObject("tail")
                    .addProperty("damping_per_s", impossible));
        }
        assertRefused(percussion, json -> firstHit(json).getAsJsonObject("tail").addProperty("frequency_hz", 1.0e6));
    }

    private static JsonObject firstHit(JsonObject percussion) {
        return percussion.getAsJsonArray("hits").get(0).getAsJsonObject();
    }

    /**
     * Un item voyage avec chaque inventaire. La fiche la plus lourde a {@link AudioModule#MAX_PERCUSSION_POINTS} points
     * de 4 octets, soit 49 152 octets, plus les en-têtes de ses {@link AudioModule#MAX_HITS} coups.
     */
    @Test
    void theLargestPercussionStaysSmall() {
        int pointsPerHit = AudioModule.MAX_PERCUSSION_POINTS / AudioModule.MAX_HITS;
        List<AudioModule.Percussion.Hit> hits = new ArrayList<>();
        for (int i = 0; i < AudioModule.MAX_HITS; i++) { // grille de 4 accents et 4 hauteurs
            hits.add(new AudioModule.Percussion.Hit(i / 4, i % 4, IntStream.range(0, pointsPerHit)
                    .mapToObj(n -> new AudioModule.Percussion.Point(n * 1.0e-3, Math.sin(n))).toList(),
                    new AudioModule.Percussion.Tail(50.0, 5.0)));
        }
        assertEquals(AudioModule.MAX_PERCUSSION_POINTS, hits.stream().mapToInt(hit -> hit.points().size()).sum());
        ByteBuf buffer = Unpooled.buffer();
        AudioCodecs.MODULE_STREAM.encode(buffer, new AudioModule.Percussion(
                List.of(JackSignal.PITCH, JackSignal.CONTROL), 0.0, hits, 0.1));
        int maxBytes = 50_000;
        assertTrue(buffer.readableBytes() < maxBytes, () -> buffer.readableBytes() + " octets");
    }

    @Test
    void refusesAnImpossibleHarmonic() {
        for (AudioModule module : AudioSamples.modules().subList(1, 3)) {
            for (Map.Entry<String, Double> impossible : List.of(Map.entry("level", -0.1), Map.entry("level", 1.0e18),
                    Map.entry("level", Double.NaN), Map.entry("phase_rad", 3.2), Map.entry("phase_rad", Double.NaN))) {
                assertRefused(module, json -> json.getAsJsonArray("harmonics").get(1).getAsJsonObject()
                        .addProperty(impossible.getKey(), impossible.getValue()));
            }
            assertRefused(module, json -> {
                JsonElement harmonic = json.getAsJsonArray("harmonics").get(0);
                for (int i = 0; i < AudioModule.MAX_HARMONICS; i++) {
                    json.getAsJsonArray("harmonics").add(harmonic.deepCopy());
                }
            });
        }
    }

    @Test
    void refusesDamagedModulesOnTheNetwork() {
        ByteBuf unknown = Unpooled.buffer();
        VarInt.write(unknown, 7);
        unknown.writeBytes("vocoder".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(DecoderException.class, () -> AudioCodecs.MODULE_STREAM.decode(unknown));

        // Une liste annoncée trop longue est refusée avant toute allocation.
        ByteBuf huge = Unpooled.buffer();
        VarInt.write(huge, "oscillator".length());
        huge.writeBytes("oscillator".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        VarInt.write(huge, Integer.MAX_VALUE);
        assertThrows(DecoderException.class, () -> AudioCodecs.MODULE_STREAM.decode(huge));

        AudioModule.Converter broken = new AudioModule.Converter(
                eu.teovidal.siliciumcraft.sim.schematic.JackSignal.PITCH, 0.0,
                Collections.nCopies(8, 0.1), 1.0, 0.0, 0.0, Double.NaN, 0.0);
        ByteBuf buffer = Unpooled.buffer();
        AudioCodecs.MODULE_STREAM.encode(buffer, broken);
        assertThrows(DecoderException.class, () -> AudioCodecs.MODULE_STREAM.decode(buffer));
    }
}
