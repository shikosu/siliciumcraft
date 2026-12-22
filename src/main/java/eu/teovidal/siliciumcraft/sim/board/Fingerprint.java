package eu.teovidal.siliciumcraft.sim.board;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Empreinte SHA-256 d'un plan et de son brochage. Une plaque gravée retient celle de son plan : si
 * le plan change, l'empreinte change et la plaque ne lui correspond plus.
 *
 * <p>Tout est écrit champ par champ, les dictionnaires triés par clé : l'ordre d'un {@code Map.of}
 * change à chaque lancement de Java, et l'empreinte aussi si on ne triait pas. Le nom du plan et les
 * noms des portes n'en font pas partie : renommer ne change pas le cuivre.
 */
public final class Fingerprint {

    /** Écriture d'un plan dans le calcul de l'empreinte. */
    private interface Content {
        void write(DataOutputStream out) throws IOException;
    }

    private Fingerprint() {
    }

    /** @return l'empreinte, en 64 chiffres hexadécimaux */
    public static String of(LogicDesign design, Pinout pinout) {
        return digest(out -> {
            out.writeUTF("logic");
            writeSheet(out, design.sheet());
            Map<String, LogicSheet> chips = new TreeMap<>();
            design.chips().forEach(chip -> chips.put(chip.name(), chip));
            out.writeInt(chips.size());
            for (LogicSheet chip : chips.values()) {
                out.writeUTF(chip.name()); // une puce est désignée par son nom
                writeSheet(out, chip);
            }
            Map<String, GateModel> models = new TreeMap<>();
            design.gateModels().forEach(model -> models.put(model.id().toString(), model));
            out.writeInt(models.size());
            for (GateModel model : models.values()) {
                writeModel(out, model);
            }
            writePinout(out, pinout);
        });
    }

    /** @return l'empreinte, en 64 chiffres hexadécimaux */
    public static String of(SchematicDesign design, Pinout pinout) {
        return digest(out -> {
            out.writeUTF("schematic");
            out.writeUTF(design.family());
            out.writeInt(design.parts().size());
            for (Part part : design.parts()) {
                out.writeUTF(part.kind());
                out.writeInt(part.x());
                out.writeInt(part.y());
                out.writeUTF(part.orientation().name());
                out.writeUTF(part.ref());
                Map<String, Double> values = new TreeMap<>(part.values());
                out.writeInt(values.size());
                for (Map.Entry<String, Double> value : values.entrySet()) {
                    out.writeUTF(value.getKey());
                    out.writeDouble(value.getValue());
                }
            }
            writeWires(out, design.wires());
            writePinout(out, pinout);
        });
    }

    private static void writeSheet(DataOutputStream out, LogicSheet sheet) throws IOException {
        out.writeInt(sheet.parts().size());
        for (LogicPart part : sheet.parts()) {
            out.writeInt(part.x());
            out.writeInt(part.y());
            out.writeUTF(part.orientation().name());
            out.writeUTF(part.ref());
            switch (part.element()) {
                case LogicElement.Gate gate -> out.writeUTF("gate " + gate.modelId());
                case LogicElement.Input input -> out.writeUTF("input " + input.width());
                case LogicElement.Output output -> out.writeUTF("output " + output.width());
                case LogicElement.Constant constant ->
                        out.writeUTF("constant " + constant.width() + " " + constant.value());
                case LogicElement.Clock clock -> out.writeUTF("clock"); // simple entrée sur la carte
                case LogicElement.Splitter splitter -> out.writeUTF("splitter " + splitter.width());
                case LogicElement.Chip chip -> out.writeUTF("chip " + chip.sheetName());
            }
        }
        writeWires(out, sheet.wires());
    }

    private static void writeModel(DataOutputStream out, GateModel model) throws IOException {
        out.writeUTF(model.id().toString());
        out.writeUTF(model.type().name());
        out.writeInt(model.inputCount());
        GateSpecs specs = model.specs();
        out.writeLong(specs.propagationDelayPs());
        out.writeLong(specs.setupTimePs());
        out.writeLong(specs.clockToOutputPs());
        out.writeDouble(specs.switchingEnergyJ());
        out.writeDouble(specs.staticPowerW());
        out.writeInt(specs.fanOut());
        out.writeInt(model.bom().counts().size()); // déjà trié
        for (Map.Entry<String, Integer> line : model.bom().counts().entrySet()) {
            out.writeUTF(line.getKey());
            out.writeInt(line.getValue());
        }
    }

    private static void writeWires(DataOutputStream out, List<WireSegment> wires) throws IOException {
        out.writeInt(wires.size());
        for (WireSegment wire : wires) {
            out.writeInt(wire.start().x());
            out.writeInt(wire.start().y());
            out.writeInt(wire.end().x());
            out.writeInt(wire.end().y());
        }
    }

    private static void writePinout(DataOutputStream out, Pinout pinout) throws IOException {
        out.writeInt(pinout.slots().size()); // déjà trié
        for (Map.Entry<String, PinSlot> slot : pinout.slots().entrySet()) {
            out.writeUTF(slot.getKey());
            out.writeUTF(slot.getValue().face().name());
            out.writeInt(slot.getValue().firstRank());
        }
    }

    private static String digest(Content content) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            content.write(new DataOutputStream(
                    new DigestOutputStream(OutputStream.nullOutputStream(), sha256)));
            return HexFormat.of().formatHex(sha256.digest());
        } catch (NoSuchAlgorithmException | IOException impossible) {
            // SHA-256 est imposé à toute JVM, et on n'écrit que vers la mémoire.
            throw new UncheckedIOException(new IOException(impossible));
        }
    }
}
