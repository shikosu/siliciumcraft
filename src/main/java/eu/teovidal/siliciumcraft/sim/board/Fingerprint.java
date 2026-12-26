package eu.teovidal.siliciumcraft.sim.board;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logicsheet.BitWiring;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPin;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSymbols;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicWiring;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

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
            writeSheet(out, design.sheet(), UnaryOperator.identity());
            Map<String, LogicSheet> chips = new TreeMap<>();
            design.chips().forEach(chip -> chips.put(chip.name(), chip));
            out.writeInt(chips.size());
            for (LogicSheet chip : chips.values()) {
                out.writeUTF(chip.name()); // une puce est désignée par son nom
                writeSheet(out, chip, UnaryOperator.identity());
            }
            Map<String, GateModel> models = new TreeMap<>();
            design.gateModels().forEach(model -> models.put(model.id().toString(), model));
            out.writeInt(models.size());
            for (GateModel model : models.values()) {
                writeModel(out, model);
            }
            if (!design.silicon().isEmpty()) { // sinon rien : les empreintes déjà gravées restent valables
                out.writeUTF("silicon");
                out.writeInt(design.silicon().size());
                for (Map.Entry<String, Lithography> chip : new TreeMap<>(design.silicon()).entrySet()) {
                    out.writeUTF(chip.getKey());
                    out.writeUTF(chip.getValue().name());
                }
            }
            writePinout(out, pinout);
        });
    }

    /**
     * Empreinte d'une puce : ce qui est gravé dans le silicium, c'est-à-dire le circuit et non son dessin.
     * Seules y entrent les portes, les sous-circuits, les ports et ce qui les relie : déplacer une pièce,
     * retracer un fil, remplacer des fils par des étiquettes ou un éclateur par un autre n'y change rien.
     * Le brochage de la carte n'y figure pas, ni les noms des sous-circuits : importer une puce dans un
     * plan peut les renommer. Une horloge y est une simple entrée : le quartz est sur la carte, pas dans la
     * puce.
     *
     * @throws IllegalArgumentException si la hiérarchie est récursive, incomplète ou démesurée
     */
    public static String silicon(LogicDesign design) {
        return new Silicon(design, new HashMap<>()).of(design.sheet());
    }

    /** Empreinte de la puce que serait ce sous-circuit, gravé seul. */
    public static String silicon(LogicDesign design, String chipName) {
        return silicon(design, chipName, new HashMap<>());
    }

    /**
     * @param known empreintes déjà calculées pour ce plan, par nom de sous-circuit, complétées par cet
     *              appel ; {@code null} pour celles en cours
     */
    static String silicon(LogicDesign design, String chipName, Map<String, String> known) {
        return new Silicon(design, known).chip(chipName);
    }

    /** Un calcul d'empreinte silicium, à travers la hiérarchie. */
    private static final class Silicon {
        private final LogicDesign design;
        private final Map<String, String> known;
        /** Broches lues : un plan hostile est abandonné avant de coûter cher. */
        private long pins;

        private Silicon(LogicDesign design, Map<String, String> known) {
            this.design = design;
            this.known = known;
        }

        private String chip(String name) {
            if (known.containsKey(name)) {
                if (known.get(name) == null) {
                    throw new IllegalArgumentException("Sous-circuit qui se contient lui-même : " + name);
                }
                return known.get(name);
            }
            known.put(name, null);
            String fingerprint = of(design.chip(name).orElseThrow(
                    () -> new IllegalArgumentException("Sous-circuit absent : " + name)));
            known.put(name, fingerprint);
            return fingerprint;
        }

        private String of(LogicSheet drawn) {
            LogicSheet sheet = drawn.withClocksAsInputs();
            Map<LogicPart, List<LogicPin>> pinsOf = new LinkedHashMap<>();
            for (LogicPart part : sheet.parts()) {
                if (!part.element().repeat().isValid()) {
                    throw new IllegalArgumentException("Répétition hors limites : " + part.ref());
                }
                List<LogicPin> list = LogicSymbols.pins(part.element(), design);
                pins += list.size() * (long) part.element().repeat().copies();
                if (pins > LogicLimits.MAX_TOTAL_PINS) {
                    throw new IllegalArgumentException("Plan trop grand");
                }
                pinsOf.put(part, list);
            }
            BitWiring wiring = BitWiring.of(LogicWiring.netMap(sheet, design), pinsOf);
            if (wiring.slotCount() > LogicLimits.MAX_TOTAL_BITS) {
                throw new IllegalArgumentException("Plan trop grand");
            }

            // Niveaux imposés par les constantes : bit 0 pour un 0, bit 1 pour un 1.
            Map<Integer, Integer> levels = new HashMap<>();
            Map<String, GateModel> models = new TreeMap<>();
            Map<String, String> inside = new HashMap<>();
            List<LogicPart> blocks = new ArrayList<>();
            pinsOf.forEach((part, list) -> {
                switch (part.element()) {
                    case LogicElement.Constant constant -> {
                        for (int bit = 0; bit < constant.width(); bit++) {
                            levels.merge(wiring.group(part, list.getFirst(), bit),
                                    1 << (constant.value() >>> bit & 1), (a, b) -> a | b);
                        }
                    }
                    case LogicElement.Gate gate -> {
                        design.gateModel(gate.modelId())
                                .ifPresent(model -> models.put(model.id().toString(), model));
                        blocks.add(part);
                    }
                    case LogicElement.Chip chip -> {
                        inside.put(chip.sheetName(), chip(chip.sheetName()));
                        blocks.add(part);
                    }
                    case LogicElement.Input input -> blocks.add(part);
                    case LogicElement.Output output -> blocks.add(part);
                    // Du câblage seulement : déjà dans les connexions.
                    case LogicElement.Splitter splitter -> { }
                    case LogicElement.Slicer slicer -> { }
                    case LogicElement.Label label -> { }
                    case LogicElement.Clock clock -> throw new IllegalStateException("Horloge remplacée");
                }
            });
            // Le repère est unique sur la feuille : il donne un ordre qui ne dépend pas du dessin.
            blocks.sort(Comparator.comparing(LogicPart::ref));

            return digest(out -> {
                out.writeUTF("silicon2");
                Map<Integer, Integer> numbers = new HashMap<>();
                out.writeInt(blocks.size());
                for (LogicPart part : blocks) {
                    out.writeUTF(part.ref());
                    List<LogicPin> list = new ArrayList<>(pinsOf.get(part));
                    switch (part.element()) {
                        case LogicElement.Gate gate ->
                                out.writeUTF("gate " + gate.modelId() + " x" + gate.repeat().copies());
                        case LogicElement.Chip chip -> {
                            out.writeUTF("chip " + inside.get(chip.sheetName()) + " x" + chip.repeat().copies());
                            // L'ordre des broches suit la position des ports dans la puce : par nom, lui non.
                            list.sort(Comparator.comparing(LogicPin::name));
                        }
                        case LogicElement.Input input -> out.writeUTF("input");
                        case LogicElement.Output output -> out.writeUTF("output");
                        default -> throw new IllegalStateException("Pas un bloc : " + part);
                    }
                    out.writeInt(list.size());
                    for (LogicPin pin : list) {
                        out.writeUTF(pin.name());
                        out.writeInt(pin.width());
                        for (int bit = 0; bit < pin.width(); bit++) {
                            int group = wiring.group(part, pin, bit);
                            Integer number = numbers.get(group);
                            if (number == null) { // fils numérotés dans l'ordre de leur première lecture
                                number = numbers.size();
                                numbers.put(group, number);
                                out.writeInt(number);
                                out.writeByte(levels.getOrDefault(group, 0));
                            } else {
                                out.writeInt(number);
                            }
                        }
                    }
                }
                out.writeInt(models.size());
                for (GateModel model : models.values()) {
                    writeModel(out, model);
                }
            });
        }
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

    /** @param chipId ce qui désigne un sous-circuit dans l'empreinte, d'après son nom */
    private static void writeSheet(DataOutputStream out, LogicSheet sheet, UnaryOperator<String> chipId)
            throws IOException {
        out.writeInt(sheet.parts().size());
        for (LogicPart part : sheet.parts()) {
            out.writeInt(part.x());
            out.writeInt(part.y());
            out.writeUTF(part.orientation().name());
            out.writeUTF(part.ref());
            switch (part.element()) {
                case LogicElement.Gate gate -> out.writeUTF("gate " + gate.modelId() + suffix(gate.repeat()));
                case LogicElement.Input input -> out.writeUTF("input " + input.width());
                case LogicElement.Output output -> out.writeUTF("output " + output.width());
                case LogicElement.Constant constant ->
                        out.writeUTF("constant " + constant.width() + " " + constant.value());
                case LogicElement.Clock clock -> out.writeUTF(clock.quartz()
                        ? "quartz " + clock.halfPeriodPs() : "clock"); // sans quartz : simple entrée sur la carte
                case LogicElement.Splitter splitter -> out.writeUTF("splitter " + splitter.width());
                case LogicElement.Slicer slicer ->
                        out.writeUTF("slicer " + slicer.width() + " " + Slice.format(slicer.slices()));
                case LogicElement.Label label -> out.writeUTF("label " + label.width() + " " + label.name());
                case LogicElement.Chip chip ->
                        out.writeUTF("chip " + chipId.apply(chip.sheetName()) + suffix(chip.repeat()));
            }
        }
        writeWires(out, sheet.wires());
    }

    /** Rien sans répétition : les empreintes déjà calculées restent valables. */
    private static String suffix(Repeat repeat) {
        return repeat.equals(Repeat.ONCE) ? "" : " x" + repeat.copies() + " " + repeat.common();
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
