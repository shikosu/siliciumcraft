package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;

/** Aller-retour des codecs et refus des données hors limites. */
class CodecsTest {

    /** Un type inconnu et un paramètre inconnu : ceux d'une version future. */
    private static final SchematicDesign DESIGN = new SchematicDesign("Ma NAND", "CMOS",
            List.of(new Part("resistor", 3, -4, Orientation.M90, "R1", Map.of("ohms", 4700.0)),
                    new Part("memristor", 0, 0, Orientation.R0, "X1", Map.of("state", 0.5))),
            List.of(new WireSegment(0, 0, 0, 5), new WireSegment(-2, 1, 7, 1)),
            List.of(new GridPoint(1, 2)));

    private static final Invention INVENTION = new Invention(UUID.randomUUID(), "Ma NAND", "Dev",
            new InventionReport.Accepted(GateType.NAND, 2, LogicFamily.CMOS_5V,
                    GateSpecs.combinational(12_000, 3.0e-12, 1.0e-7, 50), 2.4, 2.1),
            new Bom(Map.of("nmos", 2, "pmos", 2)));

    private static <T> T diskRoundTrip(Codec<T> codec, T value) {
        Tag tag = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow();
        return codec.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    private static <T> T networkRoundTrip(StreamCodec<ByteBuf, T> codec, T value) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, value);
        T decoded = codec.decode(buffer);
        assertEquals(0, buffer.readableBytes(), "tout le paquet doit être lu");
        return decoded;
    }

    /** Un montage d'exemple est un plan comme un autre : il s'enregistre et passe sur le réseau. */
    @ParameterizedTest
    @EnumSource(ModuleExample.class)
    void anExampleIsAnOrdinaryPlan(ModuleExample example) {
        SchematicDesign design = example.design().withName("x".repeat(SchematicLimits.MAX_NAME_LENGTH));
        assertEquals(design, diskRoundTrip(SchematicCodecs.CODEC, design));
        assertEquals(design, networkRoundTrip(SchematicCodecs.STREAM_CODEC, design));
    }

    private static boolean rejectedOnDisk(String json) {
        return SchematicCodecs.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
    }

    private static String json(String parts, String wires) {
        return "{\"name\":\"a\",\"family\":\"CMOS\",\"parts\":[" + parts + "],\"wires\":[" + wires + "]}";
    }

    @Test
    @DisplayName("Schéma : aller-retour disque et réseau, types inconnus conservés")
    void designRoundTrips() {
        assertEquals(DESIGN, diskRoundTrip(SchematicCodecs.CODEC, DESIGN));
        assertEquals(DESIGN, networkRoundTrip(SchematicCodecs.STREAM_CODEC, DESIGN));
        assertEquals(SchematicDesign.EMPTY,
                diskRoundTrip(SchematicCodecs.CODEC, SchematicDesign.EMPTY));
    }

    @Test
    @DisplayName("Disque : fil oblique et tailles excessives donnent une erreur, sans exception")
    void diskRejects() {
        assertTrue(rejectedOnDisk(json("", "[0,0,1,1]")), "fil oblique");
        assertTrue(rejectedOnDisk(json("", "[0,0,0]")), "fil incomplet");
        String wires = String.join(",", Collections.nCopies(SchematicLimits.MAX_WIRES + 1, "[0,0,0,1]"));
        assertTrue(rejectedOnDisk(json("", wires)), "trop de fils");
        String longRef = "{\"kind\":\"resistor\",\"x\":0,\"y\":0,\"ref\":\"R12345678\"}";
        assertTrue(rejectedOnDisk(json(longRef, "")), "repère trop long");
    }

    @Test
    @DisplayName("Disque : une orientation inconnue ne perd pas le plan")
    void unknownOrientationFallsBack() {
        String part = "{\"kind\":\"diode\",\"x\":1,\"y\":1,\"ref\":\"D1\",\"orientation\":\"R45\"}";
        SchematicDesign design = SchematicCodecs.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json(part, ""))).getOrThrow();
        assertEquals(Orientation.R0, design.parts().getFirst().orientation());
    }

    @Test
    @DisplayName("Réseau : les tailles sont bornées à l'encodage et au décodage")
    void networkRejectsOversize() {
        List<WireSegment> wires = new ArrayList<>(
                Collections.nCopies(SchematicLimits.MAX_WIRES + 1, new WireSegment(0, 0, 0, 1)));
        assertThrows(EncoderException.class, () -> SchematicCodecs.STREAM_CODEC
                .encode(Unpooled.buffer(), DESIGN.withWires(wires)));

        // Paquet forgé : nom et famille vides, puis un nombre de composants absurde.
        ByteBuf forged = Unpooled.buffer();
        VarInt.write(forged, 0);
        VarInt.write(forged, 0);
        VarInt.write(forged, Integer.MAX_VALUE);
        assertThrows(DecoderException.class, () -> SchematicCodecs.STREAM_CODEC.decode(forged));

        ByteBuf longName = Unpooled.buffer();
        VarInt.write(longName, 10_000);
        assertThrows(DecoderException.class, () -> SchematicCodecs.STREAM_CODEC.decode(longName));
    }

    @Test
    @DisplayName("Réseau : un fil oblique forgé donne une DecoderException")
    void networkRejectsObliqueWire() {
        ByteBuf forged = Unpooled.buffer();
        VarInt.write(forged, 0); // nom
        VarInt.write(forged, 0); // famille
        VarInt.write(forged, 0); // composants
        VarInt.write(forged, 1); // fils
        for (int coordinate : new int[] {0, 0, 1, 1}) {
            VarInt.write(forged, coordinate);
        }
        assertThrows(DecoderException.class, () -> SchematicCodecs.STREAM_CODEC.decode(forged));
    }

    @Test
    @DisplayName("Inventions : aller-retour ; des mesures impossibles sont refusées proprement")
    void inventionRoundTrips() {
        assertEquals(INVENTION, diskRoundTrip(Invention.CODEC, INVENTION));
        assertEquals(INVENTION, networkRoundTrip(Invention.STREAM_CODEC, INVENTION));
        PlayerInventions known = PlayerInventions.EMPTY.with(INVENTION);
        assertEquals(known, diskRoundTrip(PlayerInventions.CODEC, known));
        assertEquals(known, networkRoundTrip(PlayerInventions.STREAM_CODEC, known));

        Tag tag = Invention.CODEC.encodeStart(NbtOps.INSTANCE, INVENTION).getOrThrow();
        ((net.minecraft.nbt.CompoundTag) tag).getCompound("result").getCompound("specs").putInt("fan_out", 0);
        assertTrue(Invention.CODEC.parse(NbtOps.INSTANCE, tag).isError());
    }

    @Test
    @DisplayName("Inventions : un ancien JSON sans nomenclature reste lisible")
    void inventionWithoutBomIsReadable() {
        Invention old = new Invention(INVENTION.id(), "a", "Dev", INVENTION.result(), Bom.EMPTY);
        var json = Invention.CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow();
        assertTrue(!json.getAsJsonObject().has("bom"), "le champ vide ne s'écrit pas");
        assertEquals(old, Invention.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

        json.getAsJsonObject().add("bom", JsonParser.parseString("{\"nmos\":0}"));
        assertTrue(Invention.CODEC.parse(JsonOps.INSTANCE, json).isError(), "compte nul");
    }

    @Test
    @DisplayName("Au plus 64 inventions par joueur")
    void inventionsAreCapped() {
        List<Invention> full = Collections.nCopies(PlayerInventions.MAX, INVENTION);
        assertTrue(new PlayerInventions(full).isFull());
        assertThrows(IllegalArgumentException.class, () -> new PlayerInventions(full).with(INVENTION));
    }

    @Test
    @DisplayName("Rapport du banc : accepté, refusé ou non lancé")
    void benchReportRoundTrips() {
        for (Optional<InventionReport> report : List.of(Optional.<InventionReport>of(INVENTION.result()),
                Optional.<InventionReport>of(new InventionReport.Rejected(
                        InventionReport.Reason.NO_NOISE_MARGIN, List.of("-0.20", "1.30"))),
                Optional.<InventionReport>empty())) {
            BenchReportPayload payload = new BenchReportPayload("a",
                    List.of(new ErcIssue(ErcIssue.Code.NO_GROUND, new GridPoint(-3, 4), "R1.2")), report);
            assertEquals(payload, networkRoundTrip(BenchReportPayload.STREAM_CODEC, payload));
        }
    }
}
