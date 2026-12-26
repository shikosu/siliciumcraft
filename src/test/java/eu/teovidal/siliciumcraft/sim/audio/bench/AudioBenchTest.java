package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/** Règles communes du banc : jacks, raisons de refus, budget, déterminisme. */
class AudioBenchTest {

    // ---- Jacks ----------------------------------------------------------------------------------------------

    @Test
    void refusesASchematicOfAnotherTechnology() {
        SchematicDesign audio = Modules.relaxation().design();
        SchematicDesign other = new SchematicDesign(audio.name(), "TTL", audio.parts(), audio.wires(), List.of());
        assertEquals(new AudioReport.Rejected(Reason.NOT_AUDIO, List.of()), AudioBench.test(other));
    }

    @Test
    void refusesAModuleWithoutOutput() {
        Reports.refused(Reason.NO_OUTPUT, new AudioSheet().oscillator());
    }

    @Test
    void refusesASensor() {
        SchematicDesign design = Modules.relaxation().design();
        List<Part> parts = new ArrayList<>(design.parts());
        parts.add(new Part("thermistor", 100, 100, Orientation.R0, "TH1", Map.of()));
        assertEquals(new AudioReport.Rejected(Reason.SENSOR, List.of("TH1")),
                AudioBench.test(design.withParts(parts)));
    }

    @Test
    void refusesTwoOutputs() {
        assertEquals(List.of("JO, J2"),
                Reports.refused(Reason.SEVERAL_OUTPUTS, Modules.out(Modules.relaxation(), "J2", JackSignal.CONTROL, "N")));
    }

    @Test
    void refusesTwoInputsForTheSameSignal() {
        AudioSheet sheet = Modules.in(Modules.sallenKey(), "J2", JackSignal.AUDIO, "IN2")
                .resistor("R9", 1.0e4, "IN2", "0");
        assertEquals(List.of("AUDIO", "JA, J2"), Reports.refused(Reason.DUPLICATE_INPUT, sheet));
    }

    @Test
    void refusesJacksThatNoModuleHas() {
        AudioSheet sheet = Modules.in(Modules.sallenKey(), "JG", JackSignal.GATE, "GATE")
                .resistor("R9", 1.0e4, "GATE", "0");
        assertEquals(List.of("AUDIO, GATE", "AUDIO"), Reports.refused(Reason.UNKNOWN_JACKS, sheet));
    }

    /** Une entrée porte et une sortie audio annoncent une percussion : elle doit se taire porte fermée. */
    @Test
    void anOscillatorWithAGateIsNotAPercussion() {
        Reports.refused(Reason.OSCILLATES, Modules.in(Modules.relaxation(), "JG", JackSignal.GATE, "GATE")
                .resistor("R9", 1.0e4, "GATE", "0"));
    }

    // ---- Calcul ----------------------------------------------------------------------------------------------

    @Test
    void namesTheComponentThatBurns() {
        // 24 V sur 100 Ω : 5,8 W pour une résistance d'un quart de watt.
        List<String> values = Reports.refused(Reason.COMPONENT_BURNT,
                Modules.relaxation().resistor("R9", 100.0, "VCC", "VEE"));
        assertEquals("R9", values.get(3));
        assertEquals("W", values.get(2));
    }

    @Test
    void namesAComponentThatWouldBurnAfterTheTrial() {
        // 24 V sur 1 kΩ : 0,58 W, soit 2,3 fois la limite. L'essai dure 20 ms, la résistance met 20 s à griller.
        List<String> values = Reports.refused(Reason.COMPONENT_BURNT,
                Modules.relaxation().resistor("R9", 1.0e3, "VCC", "VEE"));
        assertEquals("R9", values.get(3));
    }

    @Test
    void measuresThePowerTakenFromTheRails() {
        AudioModule bare = Reports.accepted(AudioModule.Oscillator.class, Modules.relaxation());
        AudioModule loaded = Reports.accepted(AudioModule.Oscillator.class,
                Modules.relaxation().resistor("R9", 1.0e4, "VCC", "VEE"));
        // 24 V sur 10 kΩ prennent 57,6 mW de plus.
        assertEquals(24.0 * 24.0 / 1.0e4, loaded.powerW() - bare.powerW(), 5.0e-4);
    }

    // ---- Budget ------------------------------------------------------------------------------------------------

    @Test
    void theWorkIsCapped() {
        WorkBudget budget = TestBoard.mount(Modules.relaxation().design()).budget();
        budget.spendIteration();
        long iterations = WorkBudget.MAX_WORK_NS / budget.spentNs();
        for (long i = 1; i < iterations; i++) {
            budget.spendIteration();
        }
        RejectedException stopped = assertThrows(RejectedException.class, budget::spendIteration);
        assertEquals(Reason.TRIAL_TOO_LONG, stopped.report().reason());
    }

    @Test
    void ordinaryModulesStayFarBelowTheCap() {
        for (AudioSheet sheet : List.of(Modules.relaxation(), Modules.vco(), Modules.sallenKey(), Modules.mosfetFilter(),
                Modules.differentialVca(true), Modules.attackRelease(), Modules.ladder(16, 1.0e5, false))) {
            TestBoard board = TestBoard.mount(sheet.design());
            AudioBench.measure(board);
            assertTrue(board.budget().spentNs() < WorkBudget.MAX_WORK_NS / 4,
                    board.outputSignal() + " : " + board.budget().spentNs() + " ns");
        }
    }

    /** Un VCO suivi de quatre cellules Sallen-Key : 35 nœuds, l'un des plus gros modules qu'un joueur dessinera. */
    @Test
    void aVcoWithFourFilterStagesFitsUnderTheCap() {
        AudioSheet sheet = Modules.vcoCore();
        for (int i = 0; i < 4; i++) {
            sheet.resistor("RA" + i, 1.0e4, i == 0 ? "SAW" : "S" + (i - 1), "A" + i).resistor("RB" + i, 1.0e4, "A" + i, "P" + i)
                    .capacitor("CA" + i, 1.0e-9, "A" + i, "S" + i).capacitor("CB" + i, 5.0e-10, "P" + i, "0");
            Modules.opAmp(sheet, "UF" + i, "P" + i, "S" + i, "S" + i);
        }
        TestBoard board = TestBoard.mount(Modules.out(sheet, "JO", JackSignal.AUDIO, "S3").design());
        assertEquals(35, board.nodeCount());
        assertEquals(11, ((AudioModule.Oscillator) AudioBench.measure(board)).notes().size());
    }

    /**
     * Le pire schéma connu pour un filtre : il siffle à toutes les commandes, et 220 JFET ne servent qu'à alourdir le
     * calcul. Il occupait le fil 88 s. Le travail est compté, pas chronométré : ce test ne dépend pas de la machine.
     */
    @Test
    void theWorstWhistlingSchematicIsRefusedQuickly() {
        AudioSheet sheet = whistling();
        Modules.in(sheet, "JC", JackSignal.CONTROL, "CV").resistor("R8", 1.0e4, "CV", "0");
        for (int i = 0; i < 13; i++) {
            sheet.resistor("RX" + i, 1.0e6, i == 0 ? "OSC" : "Y" + (i - 1), "Y" + i);
        }
        SchematicDesign design = sheet.add("jfet_n", "Z0", Map.of(), "VEE", "VCC", "VEE").design();
        List<Part> parts = new ArrayList<>(design.parts());
        Part first = parts.stream().filter(part -> part.ref().equals("Z0")).findFirst().orElseThrow();
        for (int i = 1; parts.size() < SchematicLimits.MAX_PARTS; i++) {
            parts.add(first.withRef("Z" + i));
        }
        TestBoard board = TestBoard.mount(
                new SchematicDesign(design.name(), design.family(), parts, design.wires(), design.probes()));
        RejectedException refusal = assertThrows(RejectedException.class, () -> AudioBench.measure(board));
        assertEquals(Reason.OSCILLATES, refusal.report().reason());
        assertTrue(board.budget().spentNs() < WorkBudget.MAX_WORK_NS / 2, () -> board.budget().spentNs() + " ns");
    }

    /** @return un module à entrée audio dont la sortie siffle toute seule */
    private static AudioSheet whistling() {
        AudioSheet sheet = Modules.in(new AudioSheet().oscillator(), "JA", JackSignal.AUDIO, "IN")
                .resistor("R9", 1.0e4, "IN", "0");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "OSC");
    }

    @Test
    void stopsInTheMiddleOfATrial() throws InterruptedException {
        TestBoard board = TestBoard.mount(Modules.vco().design());
        AtomicReference<RuntimeException> end = new AtomicReference<>();
        Thread trial = new Thread(() -> {
            try {
                AudioBench.measure(board); // plus d'une seconde de calcul
            } catch (RuntimeException stopped) {
                end.set(stopped);
            }
        });
        trial.start();
        Thread.sleep(100);
        trial.interrupt();
        trial.join(5_000);
        assertInstanceOf(CancellationException.class, end.get());
        assertTrue(board.budget().steps() > 0, "le calcul avait commencé");
    }

    @Test
    void stopsWhenTheThreadIsInterrupted() {
        SchematicDesign design = Modules.vco().design();
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> AudioBench.test(design));
        } finally {
            Thread.interrupted(); // rend le fil de test propre
        }
    }

    @Test
    void theSameSchematicAlwaysGivesTheSameReport() {
        for (AudioSheet sheet : List.of(Modules.wien(3.1), Modules.mosfetFilter(), Modules.attackRelease(),
                Modules.ladder(8, 1.0e4, false))) {
            assertEquals(AudioBench.test(sheet.design()), AudioBench.test(sheet.design()));
        }
    }

    // ---- Tailles ------------------------------------------------------------------------------------------------

    @Test
    void aReportFromAModifiedItemCannotBeOversized() {
        List<AudioModule.Envelope.Point> tooMany = Collections.nCopies(AudioModule.MAX_CURVE_POINTS + 1,
                new AudioModule.Envelope.Point(0.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new AudioModule.Envelope(0.0, 5.0, 5.0, 0.1, 0.0, 0.1, tooMany, tooMany, tooMany, 0.0));
    }

    @Test
    void bitsAreSortedByNumberAndNotByLetter() {
        TestBoard board = TestBoard.mount(Modules.ladder(16, 1.0e4, false).design());
        List<String> names = board.bitsByName().stream().map(board::bitName).toList();
        assertEquals("D2", names.get(2));
        assertEquals("D10", names.get(10));
        assertEquals(List.of(), board.inputs());
    }

    /** « D2 » avant « D10 », « D10 » avant « D1A » et « D1A » avant « D2 » : l'ancienne règle tournait en rond. */
    @Test
    void theOrderOfTheLabelsDoesNotChangeTheOrderOfTheBits() {
        List<String> expected = List.of("7", "10", "CLK", "D", "D0", "D01", "D1", "D2", "D10", "D1A", "D1A3", "E1");
        List<String> names = new ArrayList<>(expected);
        Random random = new Random(1);
        for (int trial = 0; trial < 200; trial++) {
            Collections.shuffle(names, random);
            assertEquals(expected, names.stream().sorted(TestBoard.BIT_ORDER).toList(), () -> "départ : " + names);
        }
        for (String a : names) { // un ordre total : seuls deux noms identiques sont à égalité
            for (String b : names) {
                assertEquals(a.equals(b), TestBoard.BIT_ORDER.compare(a, b) == 0, a + " et " + b);
            }
        }
    }

    @Test
    void theOrderOfThePartsDoesNotChangeTheOrderOfTheBits() {
        List<String> names = new ArrayList<>(List.of("D0", "D1", "D2", "D3", "D10", "D11", "D1A", "D1B"));
        Random random = new Random(2);
        for (int trial = 0; trial < 20; trial++) {
            AudioSheet sheet = new AudioSheet();
            for (String name : names) {
                sheet.add("input", name, Map.of(), "N" + name).resistor("R" + name, 1.0e4, "N" + name, "OUT");
            }
            sheet.resistor("RL", 1.0e4, "OUT", "0");
            TestBoard board = TestBoard.mount(Modules.out(sheet, "JO", JackSignal.CONTROL, "OUT").design());
            assertEquals(List.of("D0", "D1", "D2", "D3", "D10", "D11", "D1A", "D1B"),
                    board.bitsByName().stream().map(board::bitName).toList());
            Collections.shuffle(names, random);
        }
    }

    // ---- Schémas impossibles à calculer ---------------------------------------------------------------------------
    // Rien ne provoque FLOATING_PART : sur une carte, l'isolement relie chaque nœud à la masse par 1 GΩ.

    @Test
    void refusesACircuitWithoutGround() {
        Reports.refused(Reason.NO_GROUND, new AudioSheet().resistor("R1", 1.0e4, "VCC", "A").resistor("R2", 1.0e4, "A", "VEE")
                .resistor("R3", 1.0e4, "B", "VEE").add("jack", "JO", Map.of(), "A", "B"));
    }

    @Test
    void refusesARailInShortCircuit() {
        Reports.refused(Reason.SHORT_CIRCUIT, Modules.relaxation().add("ammeter", "A1", Map.of(), "VCC", "0"));
    }

    @Test
    void refusesTooManyNodes() {
        AudioSheet sheet = Modules.relaxation();
        for (int i = 0; i < 70; i++) {
            sheet.resistor("RX" + i, 1.0e3, i == 0 ? "OSC" : "Y" + (i - 1), "Y" + i);
        }
        assertEquals(List.of("78 > 64"), Reports.refused(Reason.TOO_LARGE, sheet));
    }

    @Test
    void refusesATube() {
        assertEquals(List.of("V1"),
                Reports.refused(Reason.TUBE, Modules.relaxation().add("vacuum_diode", "V1", Map.of(), "OSC", "0")));
    }

    /**
     * Broche de courant d'un OTA reliée tout droit à la masse : 12 V sur deux jonctions, et la sortie revient sur
     * l'entrée. La valeur du condensateur n'y change rien.
     */
    @Test
    void refusesACircuitThatDoesNotConverge() {
        AudioSheet sheet = new AudioSheet().capacitor("C1", 4.7e-6, "0", "VCC")
                .add("ota", "U1", Map.of(), "A", "B", "0", "A", "VCC", "VEE")
                .add("ota", "U2", Map.of(), "0", "C", "D", "0", "VCC", "VEE");
        assertEquals(List.of("U1"),
                Reports.refused(Reason.NOT_CONVERGED, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT")));
    }

    @Test
    void refusesACircuitWhoseMatrixCannotBeSolved() {
        AudioSheet sheet = new AudioSheet().add("nmos", "M1", Map.of(), "VCC", "VEE", "A")
                .add("ota", "U1", Map.of(), "B", "VCC", "B", "0", "VCC", "VEE")
                .add("ota", "U2", Map.of(), "A", "0", "C", "VCC", "VCC", "VEE");
        Reports.refused(Reason.BAD_SCALE, Modules.out(sheet, "JO", JackSignal.AUDIO, "OUT"));
    }
}
