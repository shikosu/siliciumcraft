package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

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
        AudioSheet sheet = Modules.in(Modules.relaxation(), "JG", JackSignal.GATE, "GATE")
                .resistor("R9", 1.0e4, "GATE", "0");
        assertEquals(List.of("GATE", "AUDIO"), Reports.refused(Reason.UNKNOWN_JACKS, sheet));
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
    void theNumberOfStepsIsCapped() {
        TestBoard board = TestBoard.mount(Modules.relaxation().design());
        for (int i = 0; i < TestBoard.MAX_STEPS; i++) {
            board.countStep();
        }
        RejectedException stopped = assertThrows(RejectedException.class, board::countStep);
        assertEquals(Reason.TRIAL_TOO_LONG, stopped.report().reason());
    }

    @Test
    void ordinaryModulesStayFarBelowTheCap() {
        for (AudioSheet sheet : List.of(Modules.relaxation(), Modules.vco(), Modules.sallenKey(), Modules.mosfetFilter(),
                Modules.differentialVca(true), Modules.attackRelease(), Modules.ladder(16, 1.0e5, false))) {
            AudioReport report = AudioBench.test(sheet.design());
            assertTrue(report instanceof AudioReport.Accepted accepted
                    && accepted.solverSteps() < TestBoard.MAX_STEPS / 5, report::toString);
        }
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
                () -> new AudioModule.Envelope(0.0, 5.0, 5.0, 0.1, 0.0, 0.1, tooMany, tooMany, 0.0));
    }

    @Test
    void bitsAreSortedByNumberAndNotByLetter() {
        TestBoard board = TestBoard.mount(Modules.ladder(16, 1.0e4, false).design());
        assertEquals("D2", board.bitName(2));
        assertEquals("D10", board.bitName(10));
        assertEquals(List.of(), board.inputs());
    }
}
