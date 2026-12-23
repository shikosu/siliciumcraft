package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.network.SaveDesignResultPayload;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.VarInt;

/** Plan logique : aller-retour, limites, données malveillantes et taille sur le réseau. */
class LogicCodecsTest {

    private static final GateModel NAND = new GateModel(new UUID(1, 2), "Ma NAND", GateType.NAND, 2,
            GateSpecs.combinational(12_000, 3.0e-12, 1.0e-7, 50), new Bom(Map.of("nmos", 2, "pmos", 2)));

    private static final LogicDesign DESIGN = design(List.of(
            new LogicElement.Gate(NAND.id()), new LogicElement.Gate(NAND.id(), new Repeat(32, List.of("1"))),
            new LogicElement.Chip("Puce", new Repeat(4, List.of("CLK"))), new LogicElement.Input(8), new LogicElement.Output(32),
            new LogicElement.Constant(4, -1), new LogicElement.Clock(500_000), new LogicElement.Clock(500_000, true),
            new LogicElement.Splitter(8), new LogicElement.Chip("Puce"), new LogicElement.Label("adresse", 5),
            new LogicElement.Slicer(32, List.of(new Slice(31, 12, true), new Slice(11, 0, false)))));

    private static LogicDesign design(List<LogicElement> elements) {
        List<LogicPart> parts = new ArrayList<>();
        for (int i = 0; i < elements.size(); i++) {
            parts.add(new LogicPart(elements.get(i), i, -i, Orientation.M90, "p" + i));
        }
        LogicSheet sheet = new LogicSheet("CPU", parts, List.of(new WireSegment(0, 0, 0, 5)));
        return new LogicDesign(sheet, List.of(sheet.withName("Puce")), List.of(NAND), Map.of());
    }

    private static ByteBuf encoded(LogicDesign design) {
        ByteBuf buffer = Unpooled.buffer();
        LogicCodecs.STREAM_CODEC.encode(buffer, design);
        return buffer;
    }

    private static boolean rejectedOnDisk(String part) {
        String json = "{\"sheet\":{\"name\":\"a\",\"parts\":[" + part + "],\"wires\":[]},"
                + "\"chips\":[],\"gate_models\":[]}";
        return LogicCodecs.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
    }

    private static String part(String element) {
        return "{\"element\":{" + element + "},\"x\":0,\"y\":0,\"ref\":\"a\"}";
    }

    @Test
    @DisplayName("Aller-retour disque et réseau de chaque sorte d'élément")
    void roundTrips() {
        Tag tag = LogicCodecs.CODEC.encodeStart(NbtOps.INSTANCE, DESIGN).getOrThrow();
        assertEquals(DESIGN, LogicCodecs.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow());
        ByteBuf buffer = encoded(DESIGN);
        assertEquals(DESIGN, LogicCodecs.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    @DisplayName("Puces de silicium : aller-retour ; un plan sans puce s'écrit comme avant")
    void silicon() {
        LogicDesign design = new LogicDesign(DESIGN.sheet(), DESIGN.chips(), DESIGN.gateModels(),
                Map.of("Puce", Lithography.T2));
        Tag tag = LogicCodecs.CODEC.encodeStart(NbtOps.INSTANCE, design).getOrThrow();
        assertEquals(design, LogicCodecs.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow());
        assertEquals(design, LogicCodecs.STREAM_CODEC.decode(encoded(design)));
        assertTrue(!LogicCodecs.CODEC.encodeStart(JsonOps.INSTANCE, DESIGN).getOrThrow().toString()
                .contains("silicon"));
    }

    @Test
    @DisplayName("Nomenclature : ancien plan lisible, et elle fait partie de l'identité de la porte")
    void gateBom() {
        GateModel bare = new GateModel(NAND.id(), NAND.name(), NAND.type(), 2, NAND.specs(), Bom.EMPTY);
        LogicDesign old = new LogicDesign(DESIGN.sheet(), DESIGN.chips(), List.of(bare), Map.of());
        var json = LogicCodecs.CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow();
        assertTrue(!json.toString().contains("\"bom\""));
        assertEquals(old, LogicCodecs.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertTrue(!NAND.isSameGate(bare) && !bare.isSameGate(NAND), "porte forgée sans transistor");
    }

    @Test
    @DisplayName("Disque : type inconnu, largeur, nom et taille hors limites refusés sans exception")
    void rejectsBadDiskData() {
        assertTrue(!rejectedOnDisk(part("\"type\":\"INPUT\",\"width\":32")));
        assertTrue(rejectedOnDisk(part("\"type\":\"MEMRISTOR\"")));
        assertTrue(rejectedOnDisk(part("\"type\":\"SPLITTER\",\"width\":1000000000")));
        assertTrue(rejectedOnDisk(part("\"type\":\"INPUT\",\"width\":0")));
        assertTrue(rejectedOnDisk(part("\"type\":\"CHIP\",\"sheet\":\"" + "x".repeat(33) + "\"")));
        String one = part("\"type\":\"INPUT\",\"width\":1");
        assertTrue(rejectedOnDisk(String.join(",", Collections.nCopies(513, one))));
    }

    @Test
    @DisplayName("Réseau : largeur, type et longueur de liste hors limites refusés")
    void rejectsBadPackets() {
        LogicDesign huge = design(List.of(new LogicElement.Splitter(1_000_000_000)));
        assertThrows(DecoderException.class, () -> LogicCodecs.STREAM_CODEC.decode(encoded(huge)));
        ByteBuf list = Unpooled.buffer();
        VarInt.write(list, 1); // nom d'un caractère
        list.writeByte('a');
        VarInt.write(list, Integer.MAX_VALUE); // nombre d'éléments annoncé
        assertThrows(DecoderException.class, () -> LogicCodecs.STREAM_CODEC.decode(list));
    }

    @Test
    @DisplayName("Mesures impossibles : erreur de codec, pas d'exception")
    void rejectsBadSpecs() {
        String json = LogicCodecs.CODEC.encodeStart(JsonOps.INSTANCE, DESIGN).getOrThrow().toString()
                .replace("\"fan_out\":50", "\"fan_out\":0");
        assertTrue(LogicCodecs.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError());
    }

    @Test
    @DisplayName("Une réponse à un long message d'erreur reste transmissible")
    void longDetailIsTruncated() {
        var payload = new SaveDesignResultPayload(false, List.of(new ErcIssue(
                ErcIssue.Code.BAD_CIRCUIT, new GridPoint(0, 0), "x".repeat(500))));
        SaveDesignResultPayload.STREAM_CODEC.encode(Unpooled.buffer(), payload);
    }

    /** Portes à deux entrées, chacune avec trois fils. */
    private static LogicDesign sized(int sheets, int partsPerSheet, int wiresPerSheet, String name) {
        List<LogicPart> parts = new ArrayList<>();
        for (int i = 0; i < partsPerSheet; i++) {
            parts.add(new LogicPart(new LogicElement.Gate(NAND.id()), i % 500, -i % 500,
                    Orientation.R0, "U" + i));
        }
        List<WireSegment> wires = Collections.nCopies(wiresPerSheet, new WireSegment(-500, -500, 500, -500));
        List<LogicSheet> chips = new ArrayList<>();
        for (int i = 0; i < sheets; i++) {
            chips.add(new LogicSheet(name + i, parts, wires));
        }
        LogicSheet top = chips.removeLast();
        return new LogicDesign(top, chips, List.of(NAND), Map.of());
    }

    @Test
    @DisplayName("Taille : un plan réaliste et un plan aux limites tiennent sous 8 Mio")
    void packetSizes() {
        int realistic = encoded(sized(64, 100, 300, "c")).readableBytes();
        int maximal = encoded(sized(65, 512, 1024, "c".repeat(30))).readableBytes();
        System.out.println("Plan 64×100 : " + realistic + " octets ; plan maximal : " + maximal + " octets");
        // Au-delà de 32 Kio (limite vanilla des paquets inconnus), mais loin de celles de NeoForge.
        assertTrue(realistic < 1 << 20);
        assertTrue(maximal < 8 << 20);
    }
}
