import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioBench;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.engine.AudioPatch;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.audio.engine.VoiceFactory;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry.Box;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Tire du mod ce que le guide imprime : le dessin des montages d'exemple, leurs mesures au banc audio, celles de
 * variantes (autres valeurs, potentiomètres), et le son d'une voix complète. Seul le paquetage {@code sim} est utilisé :
 * le jeu n'a pas besoin de tourner. Lancé par {@code outils/exporter.sh}.
 */
public final class ExportGuide {

    private static final int RATE = ModuleVoice.RATE_HZ;

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        Map<String, Object> drawings = new java.util.LinkedHashMap<>();
        Map<String, Object> measures = new java.util.LinkedHashMap<>();
        for (ModuleExample example : ModuleExample.values()) {
            drawings.put(example.id(), drawing(example.design()));
            measures.put(example.id(), report(AudioBench.test(example.design())));
        }
        write(out.resolve("montages.json"), drawings);
        write(out.resolve("mesures.json"), measures);
        write(out.resolve("variantes.json"), variants());
        write(out.resolve("voix.json"), voice());
        ExportPatchs.write(out);
    }

    // ---- Dessins --------------------------------------------------------------------------------------------

    private static Map<String, Object> drawing(SchematicDesign design) {
        Map<String, Object> sheet = new java.util.LinkedHashMap<>();
        Box box = SchematicEditor.bounds(design);
        sheet.put("box", List.of(box.minX(), box.minY(), box.maxX(), box.maxY()));
        sheet.put("wires", design.wires().stream().map(ExportGuide::wire).toList());
        List<Object> junctions = new ArrayList<>();
        SchematicEditor.branches(design).forEach((point, count) -> {
            if (count > 2) {
                junctions.add(List.of(point.x(), point.y()));
            }
        });
        sheet.put("junctions", junctions);
        List<Object> parts = new ArrayList<>();
        for (Part part : design.parts()) {
            Map<String, Object> p = new java.util.LinkedHashMap<>();
            Box b = SchematicEditor.bounds(part);
            p.put("kind", part.kind());
            p.put("ref", part.ref());
            p.put("at", List.of(part.x(), part.y()));
            p.put("orientation", part.orientation().name());
            p.put("box", List.of(b.minX(), b.minY(), b.maxX(), b.maxY()));
            p.put("values", new java.util.TreeMap<>(part.values()));
            p.put("strokes", ComponentCatalog.find(part.kind()).orElseThrow().symbol().apply(part).stream()
                    .map(stroke -> stroke(stroke, part)).toList());
            parts.add(p);
        }
        sheet.put("parts", parts);
        sheet.put("bom", Bom.of(design).counts());
        return sheet;
    }

    private static List<Integer> wire(WireSegment w) {
        return List.of(w.x1(), w.y1(), w.x2(), w.y2());
    }

    private static Map<String, Object> stroke(Stroke stroke, Part part) {
        Orientation o = part.orientation();
        return switch (stroke) {
            case Stroke.Polyline line -> Map.of("line", line.vertices().stream().map(v -> List.of(
                    o.applyX(v.x(), v.y()) + part.x(), o.applyY(v.x(), v.y()) + part.y())).toList());
            case Stroke.Circle c -> Map.of("circle", List.of(o.applyX(c.centerX(), c.centerY()) + part.x(),
                    o.applyY(c.centerX(), c.centerY()) + part.y(), c.radius()));
            case Stroke.Text t -> Map.of("text", t.text(), "at", List.of(o.applyX(t.x(), t.y()) + part.x(),
                    o.applyY(t.x(), t.y()) + part.y()));
        };
    }

    // ---- Mesures ----------------------------------------------------------------------------------------------

    private static Map<String, Object> report(AudioReport report) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        switch (report) {
            case AudioReport.Rejected r -> {
                m.put("refus", r.reason().name());
                m.put("valeurs", r.values());
            }
            case AudioReport.Accepted a -> {
                m.put("puissance_w", a.module().powerW());
                switch (a.module()) {
                    case AudioModule.Oscillator o -> {
                        m.put("sorte", "oscillateur");
                        m.put("notes", o.notes().stream().map(n -> Map.of("v", n.pitchV(), "hz", n.frequencyHz(),
                                "crete", n.amplitudeV(), "moyenne", n.meanV(), "cents", o.errorCents(n))).toList());
                        m.put("onde", o.wave());
                    }
                    case AudioModule.Filter f -> {
                        m.put("sorte", "filtre");
                        m.put("genre", f.kind().name());
                        m.put("points", f.points().stream().map(p -> Map.of("v", p.commandV(), "fc", p.cutoffHz(),
                                "gain", p.passGain(), "resonance", p.resonance(), "pente", p.slopeDbPerOctave(),
                                "gains", p.gains())).toList());
                        m.put("distorsion", AudioModule.distortion(f.harmonics()));
                    }
                    case AudioModule.ControlledAmplifier v -> {
                        m.put("sorte", "ampli");
                        m.put("loi", v.law().name());
                        m.put("points", v.points().stream().map(p -> Map.of("v", p.controlV(), "gain", p.gain(),
                                "repos", p.restV())).toList());
                        m.put("fuite", v.leak());
                        m.put("distorsion", AudioModule.distortion(v.harmonics()));
                    }
                    case AudioModule.Envelope e -> {
                        m.put("sorte", "enveloppe");
                        m.put("repos", e.restV());
                        m.put("sommet", e.peakV());
                        m.put("maintien", e.sustainV());
                        m.put("attaque", e.attackS());
                        m.put("declin", e.decayS());
                        m.put("relachement", e.releaseS());
                        m.put("ouverte", curve(e.opened()));
                        m.put("fermee", curve(e.closed()));
                        m.put("coupee", curve(e.closedAtPeak()));
                    }
                    case AudioModule.Converter c -> {
                        m.put("sorte", "convertisseur");
                        m.put("zero", c.zeroV());
                        m.put("bits", c.bitV());
                        m.put("plein", c.fullV());
                        m.put("inl", c.integralErrorLsb());
                        m.put("dnl", c.differentialErrorLsb());
                        m.put("etablissement", c.settlingS());
                    }
                }
            }
        }
        return m;
    }

    private static List<List<Double>> curve(List<AudioModule.Envelope.Point> points) {
        return points.stream().map(p -> List.of(p.timeS(), p.volts())).toList();
    }

    // ---- Variantes ----------------------------------------------------------------------------------------------

    static SchematicDesign with(SchematicDesign design, Map<String, Double> changes) {
        for (String ref : changes.keySet()) {
            if (design.parts().stream().noneMatch(p -> p.ref().equals(ref))) {
                throw new IllegalArgumentException("repère absent : " + ref);
            }
        }
        return map(design, part -> {
            Double value = changes.get(part.ref());
            if (value == null) {
                return part;
            }
            Map<String, Double> values = new HashMap<>(part.values());
            values.put(values.containsKey("farads") ? "farads" : "ohms", value);
            return new Part(part.kind(), part.x(), part.y(), part.orientation(), part.ref(), values);
        });
    }

    private static SchematicDesign map(SchematicDesign design, UnaryOperator<Part> change) {
        return design.withParts(design.parts().stream().map(change).toList());
    }

    /** Remplace une résistance par un potentiomètre monté en rhéostat : curseur relié à la broche 1. */
    private static SchematicDesign pot(SchematicDesign design, String ref, double trackOhms, double position) {
        Part old = design.parts().stream().filter(p -> p.ref().equals(ref)).findFirst().orElseThrow();
        List<WireSegment> wires = new ArrayList<>(design.wires());
        // Curseur en (0, −2), broche 1 en (−2, 0) : un coude les relie.
        Part pot = new Part("potentiometer", old.x(), old.y(), old.orientation(), "RV1",
                Map.of("ohms", trackOhms, "position", position));
        Orientation o = old.orientation();
        int[][] path = {{0, -2}, {-2, -2}, {-2, 0}};
        for (int i = 1; i < path.length; i++) {
            wires.add(new WireSegment(
                    (int) o.applyX(path[i - 1][0], path[i - 1][1]) + old.x(),
                    (int) o.applyY(path[i - 1][0], path[i - 1][1]) + old.y(),
                    (int) o.applyX(path[i][0], path[i][1]) + old.x(),
                    (int) o.applyY(path[i][0], path[i][1]) + old.y()));
        }
        return map(design, p -> p == old ? pot : p).withWires(wires);
    }

    private static List<Object> variants() {
        List<Object> all = new ArrayList<>();
        SchematicDesign relaxation = ModuleExample.RELAXATION.design();
        for (double r3 : new double[] {4.7e3, 1.0e4, 1.032e4, 2.2e4, 4.7e4, 1.0e5}) {
            add(all, "relaxation", Map.of("R3", r3), with(relaxation, Map.of("R3", r3)));
        }
        for (double c1 : new double[] {1.0e-8, 2.2e-8, 4.7e-8, 1.0e-6, 1.0e-5}) {
            add(all, "relaxation", Map.of("C1", c1), with(relaxation, Map.of("C1", c1)));
        }
        add(all, "lfo", Map.of("R3", 1.0e5, "C1", 1.0e-6), with(relaxation, Map.of("R3", 1.0e5, "C1", 1.0e-6)));
        add(all, "lfo", Map.of("R3", 1.0e5, "C1", 1.0e-5), with(relaxation, Map.of("R3", 1.0e5, "C1", 1.0e-5)));
        add(all, "lfo-doux", Map.of("R3", 1.0e5, "C1", 1.0e-6, "R5", 1.0e3),
                with(relaxation, Map.of("R3", 1.0e5, "C1", 1.0e-6, "R5", 1.0e3)));
        for (double talon : new double[] {4.7e3}) { // une résistance fixe garde la note sous l'ultrason
            for (double track : new double[] {0.0, 2.5e4, 5.0e4, 1.0e5}) {
                add(all, "relaxation-talon", Map.of("R3", talon + track), with(relaxation, Map.of("R3", talon + track)));
            }
        }
        add(all, "vco-lent", Map.of("C1", 1.0e-6), with(ModuleExample.VCO.design(), Map.of("C1", 1.0e-6)));
        for (double position : new double[] {0.0, 0.1, 0.25, 0.5, 0.75, 1.0}) {
            add(all, "relaxation-pot-R3", Map.of("piste", 1.0e5, "position", position),
                    pot(relaxation, "R3", 1.0e5, position));
        }
        SchematicDesign vco = ModuleExample.VCO.design();
        for (double c1 : new double[] {1.95e-9, 3.9e-9, 7.8e-9, 1.56e-8}) {
            add(all, "vco", Map.of("C1", c1), with(vco, Map.of("C1", c1)));
        }
        SchematicDesign vcf = ModuleExample.VCF.design();
        for (double c : new double[] {2.2e-10, 4.7e-10, 1.0e-9, 2.2e-9}) {
            add(all, "vcf", Map.of("C1", c, "C2", c), with(vcf, Map.of("C1", c, "C2", c)));
        }
        SchematicDesign resonant = ModuleExample.VCF_RESONANT.design();
        for (double r : new double[] {1.0e5, 1.8e5, 2.7e5, 4.7e5, 1.0e6}) {
            add(all, "vcf_resonant", Map.of("R20", r), with(resonant, Map.of("R20", r)));
        }
        SchematicDesign vca = ModuleExample.VCA.design();
        for (double r : new double[] {1.0e4, 2.7e4, 4.7e4}) {
            add(all, "vca", Map.of("R7", r), with(vca, Map.of("R7", r)));
        }
        SchematicDesign ar = ModuleExample.ATTACK_RELEASE.design();
        for (double r1 : new double[] {1.0e3, 1.0e4, 1.0e5}) {
            add(all, "attack_release", Map.of("R1", r1), with(ar, Map.of("R1", r1)));
        }
        for (double r2 : new double[] {4.7e4, 1.0e5, 4.7e5, 1.0e6}) {
            add(all, "attack_release", Map.of("R2", r2), with(ar, Map.of("R2", r2)));
        }
        for (double position : new double[] {0.0, 0.1, 0.5, 1.0}) {
            add(all, "attack_release-pot-R2", Map.of("piste", 1.0e6, "position", position),
                    pot(ar, "R2", 1.0e6, position));
        }
        SchematicDesign adsr = ModuleExample.ADSR.design();
        for (double r2 : new double[] {2.2e4, 4.7e4, 1.0e5, 2.2e5}) {
            add(all, "adsr", Map.of("R2", r2), with(adsr, Map.of("R2", r2)));
        }
        for (double r3 : new double[] {4.7e4, 1.0e5, 2.2e5, 4.7e5}) {
            add(all, "adsr", Map.of("R3", r3), with(adsr, Map.of("R3", r3)));
        }
        for (double c1 : new double[] {4.7e-7, 1.0e-6, 2.2e-6}) {
            add(all, "adsr", Map.of("C1", c1), with(adsr, Map.of("C1", c1)));
        }
        for (double c2 : new double[] {2.2e-6, 4.7e-6, 1.0e-5, 2.2e-5}) {
            add(all, "adsr", Map.of("C2", c2), with(adsr, Map.of("C2", c2)));
        }
        return all;
    }

    private static void add(List<Object> all, String name, Map<String, Double> values, SchematicDesign design) {
        Map<String, Object> entry = new java.util.LinkedHashMap<>();
        entry.put("montage", name);
        entry.put("valeurs", new java.util.TreeMap<>(values));
        Map<String, Object> measured = new java.util.LinkedHashMap<>(report(AudioBench.test(design)));
        measured.remove("onde");
        if (measured.get("points") instanceof List<?> points) { // les courbes entières ne servent pas ici
            measured.put("points", points.stream().map(p -> {
                Map<String, Object> light = new java.util.TreeMap<>();
                ((Map<?, ?>) p).forEach((k, v) -> {
                    if (!k.equals("gains")) {
                        light.put((String) k, v);
                    }
                });
                return light;
            }).toList());
        }
        measured.keySet().removeAll(List.of("ouverte", "fermee", "coupee"));
        entry.put("mesures", measured);
        all.add(entry);
    }

    // ---- Voix complète --------------------------------------------------------------------------------------------

    private static AudioModule module(SchematicDesign design) {
        return ((AudioReport.Accepted) AudioBench.test(design)).module();
    }

    /** VCO → VCF → VCA, enveloppe sur l'ampli : ce qui passe dans chaque cordon, à l'instant voulu. */
    private static Map<String, Object> voice() {
        AudioModule vco = module(ModuleExample.VCO.design());
        AudioModule vcf = module(ModuleExample.VCF.design());
        AudioModule vca = module(ModuleExample.VCA.design());
        AudioModule adsr = module(ModuleExample.ADSR.design());
        AudioModule ar = module(ModuleExample.ATTACK_RELEASE.design());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("puissance_w", vco.powerW() + vcf.powerW() + vca.powerW() + adsr.powerW());
        result.put("adsr", note(List.of(vco, vcf, vca, adsr), 0.0, 2.0, 0.5, 1.2));
        result.put("ar", note(List.of(vco, vcf, vca, ar), 0.0, 2.0, 0.5, 2.5));
        // Le même montage, l'enveloppe sur la coupure du filtre aussi.
        result.put("filtre-suit", brightness(List.of(vco, vcf, vca, adsr)));
        return result;
    }

    private static Map<String, Object> note(List<AudioModule> modules, double pitchV, double cutoffV, double gateS,
                                            double lengthS) {
        AudioPatch patch = new AudioPatch(modules.stream().map(VoiceFactory::create).toList(), List.of(
                new AudioPatch.Cable(0, 1, JackSignal.AUDIO), new AudioPatch.Cable(1, 2, JackSignal.AUDIO),
                new AudioPatch.Cable(3, 2, JackSignal.CONTROL)));
        patch.setInput(0, JackSignal.PITCH, pitchV);
        patch.setInput(1, JackSignal.PITCH, cutoffV);
        double[][] signals = run(patch, 0.1, gateS, lengthS);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        // Une fenêtre de trois périodes, au milieu du maintien.
        int from = (int) ((0.1 + 0.4) * RATE);
        int count = (int) (3.0 * RATE / 262.73);
        for (int m = 0; m < 3; m++) {
            result.put(List.of("vco", "vcf", "vca").get(m), window(signals[m], from, count, 1));
        }
        result.put("enveloppe", window(signals[3], 0, signals[3].length, 240));
        result.put("contour", contour(signals[2], 240));
        result.put("pas_s", 240.0 / RATE);
        return result;
    }

    /** Porte fermée, puis ouverte {@code gateS} secondes ; tous les signaux. */
    private static double[][] run(AudioPatch patch, double before, double gateS, double lengthS) {
        int block = ModuleVoice.MAX_BLOCK;
        int blocks = (int) (lengthS * RATE / block);
        double[][] signals = new double[4][blocks * block];
        for (int b = 0; b < blocks; b++) {
            double t = (double) b * block / RATE;
            patch.setInput(3, JackSignal.GATE, t >= before && t < before + gateS ? 5.0 : 0.0);
            patch.process(block);
            for (int m = 0; m < 4; m++) {
                patch.copyOutput(m, signals[m], b * block, block);
            }
        }
        return signals;
    }

    /** Harmoniques 1 à 12 de la sortie, à trois instants, quand l'enveloppe ouvre aussi le filtre. */
    private static List<Object> brightness(List<AudioModule> modules) {
        AudioPatch patch = new AudioPatch(modules.stream().map(VoiceFactory::create).toList(), List.of(
                new AudioPatch.Cable(0, 1, JackSignal.AUDIO), new AudioPatch.Cable(1, 2, JackSignal.AUDIO),
                new AudioPatch.Cable(3, 2, JackSignal.CONTROL), new AudioPatch.Cable(3, 1, JackSignal.PITCH)));
        patch.setInput(0, JackSignal.PITCH, -1.0);
        double[][] signals = run(patch, 0.1, 2.5, 3.0);
        List<Object> all = new ArrayList<>();
        for (double t : new double[] {0.15, 0.6, 2.4}) {
            double hz = 131.21;
            int from = (int) (t * RATE);
            int n = (int) Math.round(Math.floor(0.05 * hz) * RATE / hz);
            List<Double> levels = new ArrayList<>();
            for (int k = 1; k <= 12; k++) {
                double re = 0.0;
                double im = 0.0;
                for (int i = 0; i < n; i++) {
                    double angle = 2.0 * Math.PI * k * hz * i / RATE;
                    re += signals[2][from + i] * Math.cos(angle);
                    im -= signals[2][from + i] * Math.sin(angle);
                }
                levels.add(2.0 * Math.hypot(re, im) / n);
            }
            all.add(Map.of("t", t - 0.1, "enveloppe", signals[3][from], "harmoniques", levels));
        }
        return all;
    }

    private static List<Double> window(double[] signal, int from, int count, int step) {
        List<Double> out = new ArrayList<>();
        for (int i = from; i < Math.min(signal.length, from + count); i += step) {
            out.add(Math.round(signal[i] * 1.0e4) / 1.0e4);
        }
        return out;
    }

    /** Crête du son sur chaque tranche. */
    private static List<Double> contour(double[] signal, int step) {
        List<Double> out = new ArrayList<>();
        for (int i = 0; i + step <= signal.length; i += step) {
            double peak = Arrays.stream(signal, i, i + step).map(Math::abs).max().orElse(0.0);
            out.add(Math.round(peak * 1.0e4) / 1.0e4);
        }
        return out;
    }

    // ---- JSON ---------------------------------------------------------------------------------------------------

    static void write(Path file, Object value) throws IOException {
        Files.writeString(file, json(value) + "\n");
        System.out.println(file.getFileName() + " : " + Files.size(file) / 1024 + " Ko");
    }

    private static String json(Object value) {
        return switch (value) {
            case null -> "null";
            case Map<?, ?> map -> map.entrySet().stream().map(e -> json(e.getKey().toString()) + ":" + json(e.getValue()))
                    .collect(Collectors.joining(",", "{", "}"));
            case List<?> list -> list.stream().map(ExportGuide::json).collect(Collectors.joining(",", "[", "]"));
            case Double d -> Double.isFinite(d) ? String.format(Locale.ROOT, "%.7g", d).replaceAll("^(-?\\d+)\\.0+$", "$1") : "null";
            case Number n -> n.toString();
            default -> "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        };
    }
}
