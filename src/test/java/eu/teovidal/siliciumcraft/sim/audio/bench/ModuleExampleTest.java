package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.CompiledBoard;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcChecker;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicEditor;
import eu.teovidal.siliciumcraft.sim.sheet.NetMap;
import eu.teovidal.siliciumcraft.sim.sheet.SheetGeometry.Box;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Les plans d'exemple : dessins propres, mêmes circuits que ceux des essais, et acceptés par le banc. */
class ModuleExampleTest {

    // ---- Le circuit que forme un dessin ---------------------------------------------------------------------

    /**
     * @return une ligne par équipotentielle, avec les broches qu'elle relie. Les deux bouts d'une résistance ou d'un
     *         condensateur ordinaire se valent : ils n'ont pas de nom
     */
    private static List<String> nets(SchematicDesign design) {
        NetMap nets = CircuitExtractor.netsOf(design);
        Map<Integer, List<String>> pins = new TreeMap<>();
        for (Part part : design.parts()) {
            ComponentKind kind = ComponentCatalog.find(part.kind()).orElseThrow();
            for (Pin pin : kind.pins()) {
                String name = switch (part.kind()) {
                    case "resistor", "capacitor" -> part.ref();
                    case "ground", "supply", "supply_negative" -> part.kind();
                    default -> part.ref() + "." + pin.name();
                };
                if (part.kind().equals("output")) {
                    continue; // simple nom d'équipotentielle dans les essais
                }
                List<String> net = pins.computeIfAbsent(nets.netAt(part.positionOf(pin)).orElseThrow(),
                        any -> new ArrayList<>());
                if (!kind.role().isLabel() || !net.contains(name)) {
                    net.add(name);
                }
            }
        }
        return pins.values().stream().map(net -> net.stream().sorted().toList().toString()).sorted().toList();
    }

    /** @return les composants par repère, avec leur type et leurs valeurs ; le signal d'essai d'un jack ne compte pas */
    private static Map<String, String> parts(SchematicDesign design) {
        Map<String, String> parts = new TreeMap<>();
        for (Part part : design.parts()) {
            if (ComponentCatalog.find(part.kind()).orElseThrow().role() == ComponentKind.Role.CIRCUIT) {
                Map<String, Double> values = new TreeMap<>(part.values());
                values.keySet().removeAll(List.of("offset", "amplitude", "frequency"));
                assertEquals(null, parts.put(part.ref(), part.kind() + values), part.ref());
            }
        }
        return parts;
    }

    private static void assertSameCircuit(AudioSheet expected, ModuleExample example) {
        assertEquals(parts(expected.design()), parts(example.design()));
        assertEquals(String.join("\n", nets(expected.design())), String.join("\n", nets(example.design())));
    }

    /** L'oscillateur de docs/16 §7. */
    private static AudioSheet simpleOscillator() {
        AudioSheet sheet = new AudioSheet().resistor("R1", 1.0e5, "SQ", "H").resistor("R2", 1.0e5, "H", "0")
                .resistor("R3", 1.0e4, "SQ", "C").capacitor("C1", 1.0e-7, "C", "0")
                .resistor("R4", 1.0e4, "SQ", "OUT").resistor("R5", 1.0e4, "OUT", "0");
        return Modules.out(Modules.opAmp(sheet, "U1", "H", "C", "SQ"), "JO", JackSignal.AUDIO, "OUT");
    }

    /** Les montages de docs/16 : leurs mesures, comparées à la théorie, sont dans {@link OtaModulesTest}. */
    @Test
    void theExamplesAreTheDocumentedModules() {
        assertSameCircuit(simpleOscillator(), ModuleExample.RELAXATION);
        assertSameCircuit(OtaModulesTest.vco(), ModuleExample.VCO);
        assertSameCircuit(OtaModulesTest.vcf(), ModuleExample.VCF);
        assertSameCircuit(OtaModulesTest.resonantVcf(), ModuleExample.VCF_RESONANT);
        assertSameCircuit(OtaModulesTest.jfetVcf(), ModuleExample.VCF_JFET);
        assertSameCircuit(OtaModulesTest.vca(), ModuleExample.VCA);
        assertSameCircuit(OtaModulesTest.attackRelease(), ModuleExample.ATTACK_RELEASE);
        assertSameCircuit(OtaModulesTest.adsr(), ModuleExample.ADSR);
        assertSameCircuit(Modules.ladder(8, 1.0e5, false, 1.0e3, 1.5e4), ModuleExample.CONVERTER);
    }

    // ---- Le dessin ----------------------------------------------------------------------------------------------

    /** Ce qu'on retire de chaque côté de la boîte d'un composant pour ne garder que son corps, en pas de grille. */
    private static final double EDGE = 0.5;

    private static boolean overlap(Box a, Box b) {
        return a.minX() < b.maxX() && b.minX() < a.maxX() && a.minY() < b.maxY() && b.minY() < a.maxY();
    }

    private static boolean sharePin(Part a, Part b) {
        return !Collections.disjoint(SchematicEditor.pinPositions(SchematicDesign.EMPTY.withParts(List.of(a))),
                SchematicEditor.pinPositions(SchematicDesign.EMPTY.withParts(List.of(b))));
    }

    @ParameterizedTest
    @EnumSource(ModuleExample.class)
    void theDrawingIsClean(ModuleExample example) {
        SchematicDesign design = example.design();
        assertEquals(List.of(), DesignValidator.validate(design));
        assertEquals(List.of(), ErcChecker.check(design));
        SchematicEditor.branches(design).forEach((point, count) ->
                assertTrue(count != 1, () -> "Bout de fil ou broche en l'air en " + point));
        for (Part part : design.parts()) {
            Box box = SchematicEditor.bounds(part);
            Box body = new Box(box.minX() + EDGE, box.minY() + EDGE, box.maxX() - EDGE, box.maxY() - EDGE);
            for (Part other : design.parts()) {
                // Une masse ou un rail touche la broche où il est posé ; rien d'autre ne se recouvre.
                assertTrue(part == other || !overlap(body, SchematicEditor.bounds(other)) || sharePin(part, other),
                        () -> other + " sur " + part);
            }
            for (WireSegment wire : design.wires()) {
                assertTrue(!overlap(body, new Box(wire.x1(), wire.y1(), wire.x2(), wire.y2())),
                        () -> wire + " à travers " + part);
            }
        }
        // Seul le convertisseur a des broches : les autres modules n'ont que des jacks.
        List<String> bits = BoardPort.of(design).stream().map(BoardPort::name).toList();
        assertEquals(example == ModuleExample.CONVERTER ? IntStream.range(0, 8).mapToObj(bit -> "D" + bit).toList()
                : List.of(), bits);
    }

    /** La machine à graver compile la carte avant d'accepter un plan, et compte les composants à souder. */
    @ParameterizedTest
    @EnumSource(ModuleExample.class)
    void aBoardCanBeMadeOfIt(ModuleExample example) throws ErcException {
        SchematicDesign design = example.design();
        BoardDesign board = new BoardDesign.Analog(design, Pinout.EMPTY.complete(BoardPort.of(design)).orElseThrow());
        CompiledBoard.compile(board);
        assertFalse(board.parts().toString().isEmpty());
    }

    // ---- Le banc --------------------------------------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ModuleExample.class)
    void theBenchAcceptsIt(ModuleExample example) {
        AudioReport report = AudioBench.test(example.design());
        AudioModule module = assertInstanceOf(AudioReport.Accepted.class, report, report::toString).module();
        Class<? extends AudioModule> expected = switch (example) {
            case RELAXATION, VCO -> Oscillator.class;
            case VCF, VCF_RESONANT, VCF_JFET -> Filter.class;
            case VCA -> ControlledAmplifier.class;
            case ATTACK_RELEASE, ADSR -> Envelope.class;
            case CONVERTER -> Converter.class;
        };
        assertInstanceOf(expected, module);
    }

    /** Le texte du filtre résonant annonce un pic à 520 Hz, 4,5 fois au-dessus de la bande passante. */
    @Test
    void theResonantFilterPeaksWhereItsTextSays() {
        Filter filter = assertInstanceOf(Filter.class, assertInstanceOf(AudioReport.Accepted.class,
                AudioBench.test(ModuleExample.VCF_RESONANT.design())).module());
        Filter.Point rest = filter.points().stream().filter(point -> point.commandV() == 0.0).findFirst().orElseThrow();
        assertEquals(4.5, rest.resonance(), 0.05);
        int highest = rest.gains().indexOf(Collections.max(rest.gains()));
        assertEquals(520.0, AudioModule.responseHz(highest), 520.0 * 0.13); // une case vaut un tiers d'octave
    }

    /** Le texte de l'ADSR annonce 4,3 V, 2,5 V et 0,3 s. */
    @Test
    void theEnvelopeStopsWhereItsTextSays() {
        Envelope envelope = assertInstanceOf(Envelope.class, assertInstanceOf(AudioReport.Accepted.class,
                AudioBench.test(ModuleExample.ADSR.design())).module());
        assertEquals(4.3, envelope.peakV(), 0.05);
        assertEquals(2.5, envelope.sustainV(), 0.05);
        assertEquals(0.3, envelope.releaseS(), 0.01);
    }

    /** f = 1 / (2·R3·C1·ln 3) = 455,1 Hz pour un AOP parfait, et ±10,6 V divisés par deux, jack compris. */
    @Test
    void theFirstOscillatorSpeaksTheAudioLevel() {
        Oscillator module = assertInstanceOf(Oscillator.class, assertInstanceOf(AudioReport.Accepted.class,
                AudioBench.test(ModuleExample.RELAXATION.design())).module());
        assertEquals(1, module.notes().size());
        assertEquals(1.0 / (2.0 * 1.0e4 * 1.0e-7 * Math.log(3.0)), module.notes().getFirst().frequencyHz(), 5.0);
        assertEquals(5.0, module.notes().getFirst().amplitudeV(), 0.25);
    }
}
