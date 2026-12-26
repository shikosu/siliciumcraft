package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Broken;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Burnt;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Check;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.OutOfRange;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Rule;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogReferences;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;

/** Ce que le banc analogique refuse, et ce qu'il en dit. */
class AnalogBenchTest {

    private static ChallengeVerdict run(String challenge, SchematicDesign design) {
        return ChallengeBench.run(ChallengeCatalog.find(challenge).orElseThrow(), design);
    }

    private static ChallengeVerdict run(String challenge, AnalogPen pen) {
        return run(challenge, pen.design());
    }

    private static <T extends ChallengeFailure> T failure(Class<T> type, ChallengeVerdict verdict) {
        return assertInstanceOf(type, assertInstanceOf(ChallengeVerdict.Failed.class, verdict).failure());
    }

    private static AnalogPen cmos() {
        return new AnalogPen(Technology.CMOS);
    }

    private static AnalogPen audio() {
        return new AnalogPen(Technology.AUDIO);
    }

    @Test
    @DisplayName("La bonne alimentation et les bonnes broches")
    void supplyAndPorts() {
        assertEquals(new Broken(Rule.WRONG_SUPPLY, "±12 V ≠ 5 V"), failure(Broken.class, run("loaded_divider",
                audio().resistor("R1", 750, "VCC", "OUT").resistor("R2", 820, "OUT", "GND"))));
        assertEquals(new Broken(Rule.MISSING_PORTS, "IN, OUT"), failure(Broken.class, run("low_pass",
                audio().resistor("R1", 1.0e3, "VCC", "GND"))));
        assertEquals(new Broken(Rule.EXTRA_INPUTS, "IN"), failure(Broken.class, run("loaded_divider",
                cmos().resistor("R1", 750, "IN", "OUT"))));
    }

    /** 1 kΩ et 1 kΩ : 2,5 V à vide, mais 500 Ω de résistance interne, donc 2,25 V sous 0,5 mA. */
    @Test
    @DisplayName("Hors tolérance : la condition, la mesure et les bornes")
    void outOfRangeIsExplained() {
        OutOfRange failure = failure(OutOfRange.class, run("loaded_divider",
                cmos().resistor("R1", 1.0e3, "VCC", "OUT").resistor("R2", 1.0e3, "OUT", "GND")));
        assertEquals(Check.OUTPUT_VOLTAGE, failure.check());
        // À 0,25 mA il vaut déjà 2,375 V, la borne basse : le premier refus peut tomber là ou à 0,5 mA.
        assertTrue(failure.condition().startsWith("I = 0"), failure.condition());
        assertEquals(2.375, failure.min(), 1.0e-9);
        assertEquals(2.625, failure.max(), 1.0e-9);
        assertTrue(failure.value() < 2.375);
    }

    @Test
    @DisplayName("Un pont de 2 Ω tient la tension, mais il brûle")
    void burntPartsAreNamed() {
        Burnt burnt = failure(Burnt.class, run("loaded_divider",
                cmos().resistor("R1", 1.0, "VCC", "OUT").resistor("R2", 1.0, "OUT", "GND")));
        assertEquals("R1", burnt.ref());
        assertEquals("W", burnt.unit());
        assertEquals(6.25, burnt.value(), 0.01); // (2,5 V)² / 1 Ω
    }

    @Test
    @DisplayName("Une tension fixe n'est ni un oscillateur ni un trigger")
    void constantOutputs() {
        AnalogPen still = cmos().resistor("R1", 1.0e3, "VCC", "OUT").resistor("R2", 1.0e3, "OUT", "GND");
        assertEquals(Rule.NO_OSCILLATION, failure(Broken.class, run("oscillator", still)).rule());
        AnalogPen deaf = cmos().resistor("R1", 1.0e3, "VCC", "OUT").resistor("R2", 1.0e3, "OUT", "GND")
                .resistor("R3", 1.0e5, "IN", "GND");
        assertEquals(Rule.NEVER_SWITCHES, failure(Broken.class, run("schmitt_trigger", deaf)).rule());
    }

    /** Un simple comparateur à 2,5 V : ses deux seuils sont confondus, donc le seuil haut est trop bas. */
    @Test
    @DisplayName("Un comparateur sans hystérésis n'est pas un trigger")
    void comparatorHasNoHysteresis() {
        OutOfRange failure = failure(OutOfRange.class, run("schmitt_trigger",
                cmos().resistor("R1", 1.0e4, "VCC", "REF").resistor("R2", 1.0e4, "REF", "GND")
                        .opAmp("op_amp", "U1", "IN", "REF", "OUT")));
        assertEquals(Check.HIGH_THRESHOLD, failure.check());
        assertEquals(2.5, failure.value(), 0.01);
    }

    /** Deux Zener tête-bêche écrêtent la sortie vers 4 V : le gain en petits signaux n'en sait rien. */
    @Test
    @DisplayName("Un amplificateur qui écrête à 5 V est refusé par l'essai en grand signal")
    void clippingIsSeen() {
        OutOfRange failure = failure(OutOfRange.class, run("amplifier",
                audio().opAmp("op_amp_audio", "U1", "IN", "FB", "A").resistor("R1", 9.0e3, "A", "FB")
                        .resistor("R2", 1.0e3, "FB", "GND").resistor("R3", 100.0, "A", "OUT")
                        .zener("DZ1", 3.3, "M", "OUT").zener("DZ2", 3.3, "M", "GND")));
        assertTrue(failure.check() == Check.SWING || failure.check() == Check.DISTORTION, failure.toString());
    }

    @Test
    @DisplayName("Un montage qui siffle n'a pas de point de repos")
    void whistlingHasNoRestPoint() {
        AnalogPen comparator = audio().opAmp("op_amp_audio", "U1", "P", "N", "OUT")
                .resistor("R1", 1.0e4, "OUT", "P").resistor("R2", 1.0e4, "P", "GND")
                .resistor("R3", 1.0e4, "OUT", "N").capacitor("C1", 1.0e-8, "N", "GND");
        assertEquals(new Broken(Rule.NO_REST_POINT, "VCC = 9 V, I = 0 mA"),
                failure(Broken.class, run("voltage_reference", comparator)));
    }

    @Test
    @DisplayName("Un plafond de calcul, et un essai qui s'interrompt")
    void workIsBounded() {
        Challenge oscillator = ChallengeCatalog.find("oscillator").orElseThrow();
        assertEquals(new ChallengeVerdict.Failed(new Broken(Rule.OVERWORKED, "")),
                ChallengeBench.run(oscillator, AnalogReferences.oscillator(), 10_000_000L));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> run("oscillator", AnalogReferences.oscillator()));
        } finally {
            assertTrue(Thread.interrupted());
        }
    }
}
