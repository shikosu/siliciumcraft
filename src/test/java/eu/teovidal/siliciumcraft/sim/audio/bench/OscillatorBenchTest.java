package eu.teovidal.siliciumcraft.sim.audio.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;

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
}
