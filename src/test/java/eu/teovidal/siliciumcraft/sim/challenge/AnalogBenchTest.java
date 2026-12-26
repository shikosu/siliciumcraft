package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.OperatingPoint;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Conditions;
import eu.teovidal.siliciumcraft.sim.challenge.AnalogRig.Load;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Broken;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Burnt;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Check;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.OutOfRange;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Rule;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogReferences;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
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

    private static double measure(Metric metric, ChallengeVerdict verdict) {
        return assertInstanceOf(ChallengeVerdict.Passed.class, verdict, verdict.toString()).measures().get(metric)
                .orElseThrow();
    }

    private static AnalogRig rig(SchematicDesign design) {
        return new AnalogRig(CircuitExtractor.forBoard(design), AnalogRig.MAX_WORK_NS);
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

    // ---- Filtres -----------------------------------------------------------------------------------

    private static double tunedHenrys(double hertz, double farads) {
        return 1.0 / (Math.pow(2.0 * Math.PI * hertz, 2.0) * farads);
    }

    /**
     * 1,6 kΩ, puis 2,53 mH et 100 nF en série vers la masse, accordés à 10 kHz. LTspice : −3 dB à 1 kHz, −98 dB à
     * 10 kHz, mais −3,15 dB à 100 kHz. Au-delà, il ne manque plus que les 0,14 dB pris par la charge.
     */
    @Test
    @DisplayName("Un réjecteur n'est pas un passe-bas : les aigus reviennent")
    void notchIsNotALowPass() {
        OutOfRange failure = failure(OutOfRange.class, run("low_pass", audio().resistor("R1", 1.6e3, "IN", "OUT")
                .part("inductor", "L1", Map.of("henrys", tunedHenrys(1.0e4, 1.0e-7)), "OUT", "M")
                .capacitor("C1", 1.0e-7, "M", "GND")));
        assertEquals(Check.GAIN, failure.check());
        assertEquals("f = 1000000 Hz", failure.condition());
        assertTrue(failure.value() > -0.2, failure.toString());
    }

    /** Sallen-Key à gain unité dont le gain passe exactement à −3,01 dB à 1 kHz ; {@code q} fait la bosse. */
    private static AnalogPen sallenKey(double q) {
        double k = 1.0 / (q * q) - 2.0; // |H|⁻² = u² + k·u + 1, avec u = (f/f0)² ; elle vaut 2 à 1 kHz
        double u = (-k + Math.sqrt(k * k + 4.0)) / 2.0;
        double c2 = 1.0e-8;
        double c1 = 4.0 * q * q * c2;
        double ohms = Math.sqrt(u) / (2.0 * Math.PI * 1.0e3 * Math.sqrt(c1 * c2));
        return audio().resistor("R1", ohms, "IN", "A").resistor("R2", ohms, "A", "P").capacitor("C1", c1, "A", "OUT")
                .capacitor("C2", c2, "P", "GND").opAmp("op_amp_audio", "U1", "P", "OUT", "OUT");
    }

    @Test
    @DisplayName("La coupure se compte depuis le gain à 10 Hz, pas depuis le sommet d'une bosse permise")
    void bumpDoesNotMoveTheCutoff() {
        for (double q : new double[] {0.6, Math.sqrt(0.5), 0.85, 0.95}) { // bosses : 0, 0, 0,40 et 0,96 dB
            ChallengeVerdict verdict = run("low_pass", sallenKey(q));
            assertEquals(0.0, measure(Metric.ERROR, verdict), 2.0e-3, "Q = " + q);
            assertTrue(measure(Metric.REJECTION, verdict) > 30.0, "Q = " + q + " : " + verdict);
        }
        OutOfRange failure = failure(OutOfRange.class, run("low_pass", sallenKey(1.1))); // bosse de 1,83 dB
        assertEquals(Check.GAIN, failure.check());
        assertEquals(1.0, failure.max(), 0.01);
    }

    /**
     * Circuit bouchon à 1 kHz, Q = 10. Le second a un piège à 10 kHz : 2,53 mH, 100 nF et 10 Ω en série. Il arrête
     * 56 dB à 10 kHz ; mais il résonne avec C1 à 12,9 kHz, où le gain remonte à −20,8 dB, contre −0,8 dB au sommet.
     */
    @Test
    @DisplayName("Un piège à 10 kHz ne cache pas ce qu'un passe-bande laisse passer à côté")
    void trapDoesNotHideALeakOfTheBandPass() {
        AnalogPen plain = audio().resistor("R1", 6.7e3, "IN", "OUT").capacitor("C1", 2.533e-7, "OUT", "GND")
                .part("inductor", "L1", Map.of("henrys", 0.1), "OUT", "GND");
        assertEquals(39.9, measure(Metric.REJECTION, run("band_pass", plain)), 0.3);
        AnalogPen trapped = audio().resistor("R1", 6.7e3, "IN", "OUT").capacitor("C1", 1.523e-7, "OUT", "GND")
                .part("inductor", "L1", Map.of("henrys", 0.1), "OUT", "GND")
                .part("inductor", "L2", Map.of("henrys", tunedHenrys(1.0e4, 1.0e-7)), "OUT", "M")
                .capacitor("C2", 1.0e-7, "M", "N").resistor("R2", 10.0, "N", "GND");
        assertEquals(20.0, measure(Metric.REJECTION, run("band_pass", trapped)), 0.1);
    }

    // ---- Puissance ---------------------------------------------------------------------------------

    /** Astable de faible consommation, alimenté par {@code rail}. */
    private static AnalogPen smallAstable(String rail) {
        return cmos().resistor("R1", 2.2e4, rail, "C1").resistor("R2", 3.32e5, rail, "B1")
                .resistor("R3", 3.32e5, rail, "B2").resistor("R4", 2.2e4, rail, "OUT")
                .capacitor("CA", 2.2e-9, "C1", "B2").capacitor("CB", 2.2e-9, "OUT", "B1")
                .npn("Q1", "C1", "B1", "GND").npn("Q2", "OUT", "B2", "GND");
    }

    /** Des PMOS coupent l'alimentation vers 15 ms ; un condensateur de 10 µF fait vivre l'oscillateur ensuite. */
    @Test
    @DisplayName("Un oscillateur coupé de son alimentation ne passe pas pour sobre")
    void dyingOscillatorIsRefused() {
        double honest = measure(Metric.POWER, run("oscillator", smallAstable("VCC")));
        assertEquals(1.9e-3, honest, 0.3e-3);
        AnalogPen dying = smallAstable("VI")
                .part("pmos", "M1", Map.of(), "G", "VI", "VCC").part("pmos", "M2", Map.of(), "G", "VI", "VCC")
                .resistor("R9", 1.0e5, "VCC", "G").capacitor("C9", 1.0e-7, "G", "GND")
                .capacitor("C8", 1.0e-5, "VI", "GND");
        assertEquals(new Broken(Rule.RUNS_DOWN, "VCC = 4.5 V"), failure(Broken.class, run("oscillator", dying)));
    }

    /** Au repos, l'amplificateur de référence prend 33,7 mW ; pendant l'essai à 5 V, un cinquième de plus. */
    @Test
    @DisplayName("La puissance d'un amplificateur est la plus grande des deux : au repos ou en plein signal")
    void amplifierPowerIncludesTheLoudTrial() {
        SchematicDesign amplifier = AnalogReferences.amplifier();
        AnalogRig rig = rig(amplifier);
        Conditions quiet = Conditions.of(12.0, new Load.Ohms(1.0e4), "");
        OperatingPoint rest = rig.rest(quiet);
        AnalogRig.Trace loud = rig.drive(rest, quiet.with(new Waveform.Sine(0.0, 0.5, 1.0e3)), 0.010, 5.0e-6);
        double loudW = loud.energyJ()[loud.energyJ().length - 1] / 0.010;
        assertTrue(loudW > 1.2 * rig.supplyPowerW(rest));
        assertEquals(loudW, measure(Metric.POWER, run("amplifier", amplifier)), 0.02 * loudW);
    }

    // ---- Trigger -----------------------------------------------------------------------------------

    /** Le trigger de référence, sortie sur S, puis un inverseur CMOS vers {@code out}. */
    private static AnalogPen bufferedTrigger(String rail, String out) {
        return cmos().opAmp("op_amp", "U1", "REF", "IN", "S").resistor("R1", 2.5e4, "VCC", "REF")
                .resistor("R2", 3.18e4, "REF", "GND").resistor("R3", 3.5e4, "S", "REF")
                .part("nmos", "M7", Map.of(), "S", out, "GND").part("pmos", "M8", Map.of(), "S", out, rail);
    }

    @Test
    @DisplayName("Les niveaux d'un trigger se vérifient jusqu'au bord des seuils")
    void levelsHoldUpToTheThresholds() {
        measure(Metric.ERROR, run("schmitt_trigger", bufferedTrigger("VCC", "OUT")));
        // OUT = (T + IN) / 2 : juste avant 3 V, le niveau bas vaut près de 1,6 V.
        AnalogPen dragged = bufferedTrigger("VCC", "T").resistor("RA", 1.0e3, "T", "OUT")
                .resistor("RB", 1.0e3, "IN", "OUT");
        OutOfRange low = failure(OutOfRange.class, run("schmitt_trigger", dragged));
        assertEquals(Check.LOW_LEVEL, low.check());
        assertEquals(1.0, low.max());
        assertEquals(1.58, low.value(), 0.05);
        assertTrue(low.condition().startsWith("IN = 2.9") || low.condition().startsWith("IN = 3.0"), low.condition());
        // Avec moins de IN et un pont vers la masse : 3,2 V pour IN = 5 V, mais 2,4 V juste au-dessus de 2 V.
        SchematicDesign sagging = bufferedTrigger("VCC", "T").resistor("RA", 2.0e3, "T", "OUT")
                .resistor("RB", 3.0e3, "IN", "OUT").resistor("RC", 3.0e3, "OUT", "GND").design();
        AnalogRig rig = rig(sagging);
        assertEquals(3.2, rig.outputV(rig.rest(Conditions.of(5.0, new Load.Ohms(1.0e4), "")
                .with(new Waveform.Constant(5.0)))), 0.1);
        OutOfRange high = failure(OutOfRange.class, run("schmitt_trigger", sagging));
        assertEquals(Check.HIGH_LEVEL, high.check());
        assertEquals(2.4, high.value(), 0.1);
        assertTrue(high.condition().startsWith("IN = 1.9") || high.condition().startsWith("IN = 2.0"), high.condition());
    }

    /** À côté du trigger, un inverseur que IN laisse à moitié ouvert : il ne consomme qu'entre les deux états. */
    @Test
    @DisplayName("La puissance d'un trigger est la plus grande de tout le balayage")
    void triggerPowerIsTheHighestOfTheSweep() {
        SchematicDesign design = bufferedTrigger("VCC", "OUT")
                .part("nmos", "M1", Map.of(), "IN", "Z", "GND").part("pmos", "M2", Map.of(), "IN", "Z", "VCC")
                .resistor("R9", 1.0e5, "Z", "GND").design();
        double powerW = measure(Metric.POWER, run("schmitt_trigger", design));
        AnalogRig rig = rig(design);
        double highestW = 0.0;
        for (double volts : new double[] {0.0, 1.0, 2.0, 2.5, 3.0, 4.0, 5.0}) {
            highestW = Math.max(highestW, rig.supplyPowerW(rig.rest(Conditions.of(5.0, new Load.Ohms(1.0e4), "")
                    .with(new Waveform.Constant(volts)))));
        }
        assertTrue(powerW >= 0.999 * highestW, powerW + " W, contre " + highestW + " W mesurés à la main");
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
