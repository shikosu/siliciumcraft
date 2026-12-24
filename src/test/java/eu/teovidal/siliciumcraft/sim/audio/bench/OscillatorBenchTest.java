package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class OscillatorBenchTest {

    /** Erreur numérique demandée à la mesure d'une note, en cents. */
    private static final double MAX_NUMERICAL_CENTS = 2.0;

    private static double cents(double fromHz, double toHz) {
        return AudioModule.CENTS_PER_OCTAVE * AudioModule.octaves(fromHz, toHz);
    }

    // ---- Oscillateurs fixes -----------------------------------------------------------------------------

    @Test
    void measuresARelaxationOscillator() {
        Oscillator module = Reports.accepted(Oscillator.class, Modules.relaxation());
        // f = 1/(2·R·C·ln 3) pour un AOP parfait ; le temps de commutation du vrai coûte quelques millièmes.
        Reports.assertClose(1.0 / (2.0 * 1.0e4 * 1.0e-7 * Math.log(3.0)), module.reference().frequencyHz(), 5.0e-3, "f");
        assertEquals(1, module.notes().size());
        assertEquals(0.0, module.rangeOctaves());
        // Créneau symétrique : la moyenne est nulle, et chaque moitié de la forme d'onde touche une butée.
        assertEquals(0.0, module.reference().meanV(), 0.05);
        assertEquals(module.reference().amplitudeV(), module.wave().get(AudioModule.WAVE_SAMPLES / 4), 0.05);
        assertEquals(-module.reference().amplitudeV(), module.wave().get(3 * AudioModule.WAVE_SAMPLES / 4), 0.05);
    }

    @Test
    void measuresASineOscillatorThatStartsSlowly() {
        // Gain 3,01 : l'amplitude ne gagne que 3 % par période, il en faut 170 pour atteindre les butées.
        Oscillator module = Reports.accepted(Oscillator.class, Modules.wien(3.01));
        // f = 1/(2π·R·C) = 1591,5 Hz. Le déphasage de l'AOP (3·f/GBW) et l'écrêtage la baissent un peu.
        Reports.assertClose(1.0 / (2.0 * Math.PI * Modules.WIEN_OHM * 1.0e-8), module.reference().frequencyHz(), 3.0e-3,
                "f");
        assertTrue(module.reference().amplitudeV() > 10.0, "établi, pas en train de monter");
    }

    @Test
    void measuresAVerySlowOscillator() {
        // 0,1 Hz : dix secondes par période, et un départ d'une cinquantaine de millivolts.
        double farads = 1.6e-4;
        Oscillator module = Reports.accepted(Oscillator.class, Modules.wien(3.3, farads));
        Reports.assertClose(1.0 / (2.0 * Math.PI * Modules.WIEN_OHM * farads), module.reference().frequencyHz(), 0.05,
                "f (l'écrêtage d'un gain de 3,3 la baisse de 3 %)");
    }

    @Test
    void tellsAnOscillatorThatDiesFromOneThatIsTooSlow() {
        Reports.refused(Reason.NO_OSCILLATION, Modules.wien(2.9));
        Reports.refused(Reason.NO_OSCILLATION, Modules.wien(2.999)); // s'éteint en 700 périodes
        Reports.refused(Reason.TOO_SLOW, Modules.wien(3.0005)); // il lui en faudrait 3 000 pour s'établir
    }

    // ---- Oscillateur 1 V/octave ---------------------------------------------------------------------------

    /**
     * LTspice 26.1.1, {@code src/test/resources/ltspice/ab1-exponential-oscillator.asc} : hauteur, en volts, et
     * fréquence moyenne sur 16 périodes, en hertz.
     */
    private static final double[][] LTSPICE = {{-5, 7.479}, {-3, 30.92}, {-1, 124.52}, {0, 249.06}, {1, 497.48},
            {3, 1974.4}, {5, 7714.8}};

    @Test
    void measuresAnExponentialOscillatorLikeLtspice() {
        Oscillator module = Reports.accepted(Oscillator.class, Modules.vco());
        assertEquals(11, module.notes().size());
        for (double[] reference : LTSPICE) {
            Oscillator.Note note = module.notes().get((int) reference[0] + 5);
            assertEquals(reference[0], note.pitchV());
            // De −5 à +3 V : 0,6 %, la butée du modèle d'AOP n'est pas au même endroit. À 7,8 kHz : 1,5 %, le
            // comparateur de LTspice met 2 µs de plus à sortir de saturation, sur une période de 128 µs.
            Reports.assertClose(reference[1], note.frequencyHz(), reference[0] == 5 ? 1.5e-2 : 6.0e-3,
                    "f à " + reference[0] + " V");
        }
    }

    @Test
    void measuresTheTuningError() {
        Oscillator module = Reports.accepted(Oscillator.class, Modules.vco());
        // Dix volts, dix octaves à peine : l'écart total est de 40 cents.
        assertEquals(10.0, module.rangeOctaves(), 0.05);
        // Autour de 0 V, le diviseur calculé pour 1 V/octave est juste.
        assertEquals(0.0, module.errorCents(module.notes().get(6)), 1.0);
        // À −5 V, le G_min du MOSFET ajoute 2,7 nA (2,7 V moyens · 1 nS) aux 62,5 nA du convertisseur : il les
        // détourne, et la note baisse de 1200·log2(1 − 0,043) = −76 cents. LTspice donne −69.
        assertEquals(-76.0, module.errorCents(module.notes().getFirst()), 8.0);
        assertEquals(Math.abs(module.errorCents(module.notes().getFirst())), module.worstErrorCents());
    }

    @Test
    void aDetunedOscillatorIsAcceptedWithItsDefect() {
        // Diviseur faux : la moitié de la tension arrive au transistor, soit une demi-octave par volt.
        Oscillator module = Reports.accepted(Oscillator.class, Modules.vco(2.0 * Modules.VCO_DIVIDER_OHM
                + Modules.JACK_OHM + Modules.VCO_BASE_OHM));
        assertEquals(5.0, module.rangeOctaves(), 0.05);
        assertEquals(-600.0, module.errorCents(module.notes().get(6)), 5.0);
    }

    // ---- Précision du calcul --------------------------------------------------------------------------------

    @Test
    void theNumericalErrorIsWellBelowTwoCents() {
        for (AudioSheet sheet : List.of(Modules.relaxation(), Modules.wien(3.1), Modules.vco())) {
            Oscillator used = new OscillatorBench(TestBoard.mount(sheet.design())).measure();
            Oscillator finer = new OscillatorBench(TestBoard.mount(sheet.design()),
                    OscillatorBench.TOLERANCE_SCALE / 10.0).measure();
            for (int i = 0; i < used.notes().size(); i++) {
                double errorCents = cents(finer.notes().get(i).frequencyHz(), used.notes().get(i).frequencyHz());
                assertTrue(Math.abs(errorCents) < MAX_NUMERICAL_CENTS / 10.0, "erreur " + errorCents + " cents");
            }
        }
    }

    @Test
    void theBoardSolverAloneWouldAlsoBeUnderTwoCents() {
        // Marge restante si le budget devait baisser : la tolérance des cartes, dix fois plus large.
        Oscillator coarse = new OscillatorBench(TestBoard.mount(Modules.relaxation().design()), 1.0).measure();
        Oscillator used = new OscillatorBench(TestBoard.mount(Modules.relaxation().design())).measure();
        assertEquals(0.0, cents(used.reference().frequencyHz(), coarse.reference().frequencyHz()),
                MAX_NUMERICAL_CENTS);
    }

    // ---- Lecture du rythme -----------------------------------------------------------------------------------

    /** Une forme d'onde qui passe deux fois par sa mi-hauteur n'est pas entendue une octave trop haut. */
    @Test
    void aWaveWithTwoRisesPerPeriodKeepsItsPeriod() {
        Curve curve = new Curve();
        double periodS = 1.0e-2;
        for (int i = 0; i <= 4000; i++) {
            double timeS = i * 5.0e-5;
            double phase = 2.0 * Math.PI * timeS / periodS;
            curve.add(timeS, Math.sin(phase) + 1.5 * Math.sin(2.0 * phase + 0.4));
        }
        Rhythm rhythm = Rhythm.find(curve, 0.0).orElseThrow();
        Reports.assertClose(periodS, rhythm.periodS(), 1.0e-5, "période");
        assertTrue(rhythm.steady());
    }

    /** Une période sur deux un peu plus haute : la hauteur entendue est celle du sous-harmonique, une octave plus bas. */
    @Test
    void aSubharmonicIsPartOfThePeriod() {
        for (double subharmonic : new double[] {5.0e-3, 0.05, 0.3}) {
            Curve curve = new Curve();
            double periodS = 2.0e-2; // celle du sous-harmonique
            for (int i = 0; i <= 8000; i++) {
                double phase = 2.0 * Math.PI * i / 400.0;
                curve.add(i * periodS / 400.0, Math.sin(2.0 * phase) + subharmonic * Math.sin(phase));
            }
            Rhythm rhythm = Rhythm.find(curve, 0.0).orElseThrow();
            assertTrue(rhythm.steady());
            Reports.assertClose(periodS, rhythm.periodS(), 1.0e-5, "sous-harmonique à " + subharmonic);
        }
    }

    /** Deux impulsions par période, à des instants réguliers, mais deux fois plus large l'une que l'autre. */
    @Test
    void pulsesOfTwoWidthsMakeOnePeriod() {
        Curve curve = new Curve();
        double periodS = 1.0e-2;
        for (int i = 0; i <= 20_000; i++) {
            double phase = (i % 1000) / 1000.0;
            boolean high = phase >= 0.1 && phase < 0.2 || phase >= 0.6 && phase < 0.8;
            curve.add(i * periodS / 1000.0, high ? 5.0 : 0.0);
        }
        Rhythm rhythm = Rhythm.find(curve, 0.0).orElseThrow();
        assertTrue(rhythm.steady());
        Reports.assertClose(periodS, rhythm.periodS(), 1.0e-5, "période");
    }

    // ---- Condensateur de liaison -------------------------------------------------------------------------------

    /** Astable à AOP : la diode D1 charge C1 à travers {@code upOhm}, D2 le décharge à travers {@code downOhm}. */
    private static AudioSheet pulses(double upOhm, double downOhm) {
        AudioSheet sheet = new AudioSheet().resistor("R1", 1.0e5, "OSC", "P").resistor("R2", 1.0e5, "P", "0")
                .add("diode", "D1", Map.of(), "OSC", "A").resistor("R3", upOhm, "A", "N")
                .add("diode", "D2", Map.of(), "B", "OSC").resistor("R4", downOhm, "N", "B")
                .capacitor("C1", 1.0e-8, "N", "0");
        return Modules.opAmp(sheet, "U1", "P", "N", "OSC");
    }

    /**
     * 10 µF et les 100 kΩ du jack : une constante de temps de 1 s, 860 périodes. Derrière le condensateur, la moyenne est nulle ;
     * la note, la crête et la forme sont celles du même oscillateur sans lui.
     */
    @Test
    void aCouplingCapacitorRemovesTheMeanAndNothingElse() {
        Oscillator direct = Reports.accepted(Oscillator.class,
                Modules.out(pulses(1.0e3, 1.0e5), "JO", JackSignal.AUDIO, "OSC"));
        Oscillator coupled = Reports.accepted(Oscillator.class, Modules.out(pulses(1.0e3, 1.0e5)
                .capacitor("CO", 1.0e-5, "OSC", "OUT"), "JO", JackSignal.AUDIO, "OUT"));
        double meanV = direct.reference().meanV();
        double amplitudeV = direct.reference().amplitudeV();
        assertTrue(meanV < -8.0, "le signal d'origine a une forte composante continue : " + meanV);
        assertEquals(0.0, coupled.reference().meanV(), 5.0e-3 * amplitudeV);
        Reports.assertClose(amplitudeV, coupled.reference().amplitudeV(), 2.0e-3, "crête");
        // Centré, le signal charge autrement les 125 Ω de l'AOP : ses deux niveaux bougent de 0,1 %, la note de 1,4 cent.
        Reports.assertClose(direct.reference().frequencyHz(), coupled.reference().frequencyHz(), 1.0e-3, "note");
        double worstV = 0.0;
        for (int i = 0; i < direct.wave().size(); i++) {
            worstV = Math.max(worstV, Math.abs(direct.wave().get(i) - meanV - coupled.wave().get(i)));
        }
        assertEquals(0.0, worstV, 0.02 * amplitudeV, "forme d'onde");
    }

    // ---- Plage de hauteur ----------------------------------------------------------------------------------------

    /** VCO dont un MOSFET met la sortie à la masse quand la hauteur est entre deux tensions. */
    private static AudioSheet vcoMutedBetween(double lowV, double highV) {
        AudioSheet sheet = Modules.vcoCore().resistor("RS", 1.0e4, "SAW", "CUT");
        divider(sheet, "LO", lowV);
        divider(sheet, "HI", highV);
        Modules.opAmp(sheet, "U4", "CV", "LO", "ABOVE");
        Modules.opAmp(sheet, "U5", "HI", "CV", "BELOW");
        sheet.resistor("RK", 1.0e5, "VCC", "K").add("diode", "D4", Map.of(), "K", "ABOVE")
                .add("diode", "D5", Map.of(), "K", "BELOW").add("nmos", "M4", Map.of(), "K", "CUT", "0");
        return Modules.out(Modules.opAmp(sheet, "U6", "CUT", "OUT", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    private static void divider(AudioSheet sheet, String net, double volts) {
        sheet.resistor("RT" + net, 1.0e4 * (12.0 - volts), "VCC", net).resistor("RB" + net, 1.0e4 * (12.0 + volts), net, "VEE");
    }

    /** Muet à 0 V, il laisse une fuite dans la sortie : c'est un silence comme un autre, on essaie plus loin. */
    @Test
    void anOscillatorTooQuietAtZeroVoltsIsTriedElsewhere() {
        Oscillator oscillator = Reports.accepted(Oscillator.class, vcoMutedBetween(-0.5, 0.5));
        assertEquals(1.0, oscillator.notes().getFirst().pitchV());
        assertEquals(5.0, oscillator.notes().getLast().pitchV());
    }

    /** Il marche à 0 V, mais se tait à ±1 V : sa plage utile commence à 2 V. */
    @Test
    void anOscillatorWithAGapKeepsItsLongestRange() {
        AudioSheet sheet = vcoMutedBetween(0.5, 1.5);
        divider(sheet, "MIN", -0.5);
        Modules.opAmp(sheet, "U7", "MIN", "CV", "LOW");
        sheet.resistor("RG", 1.0e4, "LOW", "G7").add("nmos", "M7", Map.of(), "G7", "CUT", "0");
        Oscillator oscillator = Reports.accepted(Oscillator.class, sheet);
        assertEquals(2.0, oscillator.notes().getFirst().pitchV());
        assertEquals(5.0, oscillator.notes().getLast().pitchV());
    }

    // ---- Refus -------------------------------------------------------------------------------------------------------

    @Test
    void refusesAnOutputThatIsTooQuiet() {
        AudioSheet sheet = new AudioSheet().oscillator().resistor("R8", 1.0e6, "OSC", "LOW").resistor("R9", 1.0e3, "LOW", "0");
        List<String> values = Reports.refused(Reason.TOO_QUIET, Modules.out(sheet, "JO", JackSignal.AUDIO, "LOW"));
        Reports.assertClose(1.06e-2, Double.parseDouble(values.get(0)), 0.02, "un millième de ±10,6 V");
        assertEquals("0.1", values.get(1));
    }

    @Test
    void refusesAPitchInputThatDoesNothing() {
        AudioSheet sheet = Modules.in(new AudioSheet().oscillator(), "JP", JackSignal.PITCH, "CV").resistor("R9", 1.0e5, "CV", "0");
        List<String> values = Reports.refused(Reason.PITCH_RANGE, Modules.out(sheet, "JO", JackSignal.AUDIO, "OSC"));
        assertTrue(Double.parseDouble(values.get(0)) < 1.0e-3, values::toString);
        assertEquals("1", values.get(1));
    }

    /** Un PMOS bloqué par une hauteur positive relève les seuils du comparateur : la période s'allonge. */
    @Test
    void refusesAPitchThatFalls() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JP", JackSignal.PITCH, "CV").resistor("R9", 1.0e5, "CV", "0")
                .resistor("R1", 1.0e5, "OSC", "P").resistor("R2", 1.0e5, "P", "T").resistor("R4", 1.0e6, "T", "0")
                .add("pmos", "M1", Map.of(), "CV", "T", "0").resistor("R3", 1.0e4, "OSC", "N").capacitor("C1", 1.0e-7, "N", "0");
        Modules.opAmp(sheet, "U1", "P", "N", "OSC");
        List<String> values = Reports.refused(Reason.PITCH_FALLS, Modules.out(sheet, "JO", JackSignal.AUDIO, "OSC"));
        assertTrue(Double.parseDouble(values.get(0)) > 1.0, values::toString);
    }
}
