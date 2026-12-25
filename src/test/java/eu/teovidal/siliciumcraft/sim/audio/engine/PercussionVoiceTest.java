package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.Drums;
import eu.teovidal.siliciumcraft.sim.audio.bench.HardSheets;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class PercussionVoiceTest {

    private static final int RATE_HZ = ModuleVoice.RATE_HZ;
    private static final double TANK_OHM = 1.0e4;
    private static Percussion kick;

    @BeforeAll
    static void measure() {
        kick = Drums.measured(Drums.kick(0.5, 0.5, 1.0, 1.0));
    }

    /** Joue pendant cette durée, entrées données échantillon par échantillon. */
    private static double[] play(ModuleVoice voice, double durationS, Map<JackSignal, IntToDoubleFunction> inputs) {
        double[] result = new double[(int) Math.round(durationS * RATE_HZ)];
        double[][] lines = new double[voice.inputs().size()][ModuleVoice.MAX_BLOCK];
        double[] output = new double[ModuleVoice.MAX_BLOCK];
        for (int done = 0; done < result.length; done += ModuleVoice.MAX_BLOCK) {
            int count = Math.min(ModuleVoice.MAX_BLOCK, result.length - done);
            for (int jack = 0; jack < lines.length; jack++) {
                IntToDoubleFunction input = inputs.getOrDefault(voice.inputs().get(jack), i -> 0.0);
                for (int i = 0; i < count; i++) {
                    lines[jack][i] = input.applyAsDouble(done + i);
                }
            }
            voice.process(lines, output, count);
            System.arraycopy(output, 0, result, done, count);
        }
        return result;
    }

    private static Map<JackSignal, IntToDoubleFunction> struck(double accentV) {
        return Map.of(JackSignal.GATE, i -> 5.0, JackSignal.CONTROL, i -> accentV);
    }

    private static double peak(double[] sound, double fromS, double toS) {
        double peak = 0.0;
        for (int i = (int) (fromS * RATE_HZ); i < Math.min(sound.length, toS * RATE_HZ); i++) {
            peak = Math.max(peak, Math.abs(sound[i]));
        }
        return peak;
    }

    private static double steepest(double[] sound) {
        double steepest = 0.0;
        for (int i = 1; i < sound.length; i++) {
            steepest = Math.max(steepest, Math.abs(sound[i] - sound[i - 1]));
        }
        return steepest;
    }

    @Test
    @DisplayName("Le circuit bouchon rejoué suit sa formule à 1 % de la crête")
    void replaysAMeasuredHit() {
        double[] sound = play(new PercussionVoice(Drums.measured(Drums.tank(TANK_OHM))), 0.2, struck(0.0));
        for (int i = 0; i < sound.length; i++) {
            assertEquals(Drums.tankV(TANK_OHM, (double) i / RATE_HZ), sound[i], 5.0e-3, "échantillon " + i);
        }
    }

    /** Un accent que le banc n'a pas mesuré : le vrai circuit, calculé exprès, dit si le mélange est juste. */
    @Test
    @DisplayName("Entre deux accents mesurés, le niveau du kick est juste à 1,5 dB près")
    void blendsTwoMeasuredAccents() {
        double accentV = 2.9;
        assertTrue(kick.accentsV().stream().noneMatch(measured -> Math.abs(measured - accentV) < 0.1));
        double[] sound = play(new PercussionVoice(kick), 0.4, struck(accentV));
        Map<JackSignal, Waveform> rest = Map.of(JackSignal.GATE, new Waveform.Constant(0.0), JackSignal.CONTROL,
                new Waveform.Constant(accentV), JackSignal.PITCH, new Waveform.Constant(0.0));
        double[] circuit = HardSheets.solve(Drums.kick(0.5, 0.5, 1.0, 1.0), rest, List.of(new HardSheets.Phase(0.4,
                Map.of(JackSignal.GATE, new Waveform.Constant(5.0)))), 1.0e-3, RATE_HZ);
        for (double[] window : new double[][] {{0.0, 0.03}, {0.03, 0.06}, {0.1, 0.13}, {0.2, 0.23}, {0.35, 0.38}}) {
            double errorDb = 20.0 * Math.log10(peak(sound, window[0], window[1]) / peak(circuit, window[0], window[1]));
            assertEquals(0.0, errorDb, 1.5, "à " + window[0] + " s");
        }
    }

    @Test
    void waitsAtRestThenStrikesOncePerRisingEdge() {
        PercussionVoice voice = new PercussionVoice(kick);
        double[] silent = play(voice, 0.05, Map.of(JackSignal.CONTROL, i -> 5.0));
        assertEquals(kick.restV(), silent[silent.length - 1], 1.0e-9);
        // Porte tenue 10 s : un seul coup, puis plus rien.
        double[] held = play(voice, 10.0, struck(5.0));
        assertTrue(peak(held, 0.0, 0.1) > 1.5);
        assertEquals(kick.restV(), held[held.length - 1], 1.0e-9);
        // Refermée, puis rouverte : le même coup, à l'échantillon près.
        play(voice, 0.01, Map.of());
        assertArrayEquals(Arrays.copyOf(held, RATE_HZ), Arrays.copyOf(play(voice, 1.0, struck(5.0)), RATE_HZ));
    }

    /** L'accent et la hauteur se lisent au front : les tourner ensuite ne change pas le coup en cours. */
    @Test
    void readsTheAccentWhenTheGateOpens() {
        double[] steady = play(new PercussionVoice(kick), 0.3, struck(5.0));
        double[] moved = play(new PercussionVoice(kick), 0.3,
                Map.of(JackSignal.GATE, i -> 5.0, JackSignal.CONTROL, i -> i == 0 ? 5.0 : 0.0));
        assertArrayEquals(steady, moved);
    }

    @Test
    @DisplayName("Un roulement ne claque pas, et la sortie reste entre les rails")
    void aRollDoesNotClick() {
        double steepest = steepest(play(new PercussionVoice(kick), 1.0, struck(5.0)));
        int period = RATE_HZ / 20; // 20 coups par seconde
        double[] roll = play(new PercussionVoice(kick), 1.0,
                Map.of(JackSignal.GATE, i -> i % period < period / 2 ? 5.0 : 0.0, JackSignal.CONTROL, i -> 5.0));
        // Pendant les 5 ms du fondu, l'ancien coup ajoute sa pente à celle du nouveau.
        assertTrue(steepest(roll) < 2.0 * steepest, () -> steepest(roll) + " V contre " + steepest + " V");
        assertTrue(peak(roll, 0.0, 1.0) <= ModuleVoice.RAIL_V);
    }

    @Test
    void brokenInputsCountAsZero() {
        for (double broken : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            PercussionVoice voice = new PercussionVoice(kick);
            assertEquals(kick.restV(), peak(play(voice, 0.05, Map.of(JackSignal.GATE, i -> broken)), 0.0, 0.05),
                    Math.abs(2.0 * kick.restV()) + 1.0e-9);
            double[] sound = play(voice, 0.1, Map.of(JackSignal.GATE, i -> 5.0, JackSignal.CONTROL, i -> broken));
            assertArrayEquals(play(new PercussionVoice(kick), 0.1, struck(0.0)), sound);
        }
    }

    @Test
    @DisplayName("Un potentiomètre tourné pendant un coup ne le fait pas repartir")
    void aRemeasuredVoiceCarriesOn() {
        double[] whole = play(new PercussionVoice(kick), 0.6, struck(5.0));
        PercussionVoice before = new PercussionVoice(kick);
        play(before, 0.3, struck(5.0));
        PercussionVoice after = new PercussionVoice(kick);
        after.continueFrom(before);
        double[] rest = play(after, 0.3, struck(5.0));
        assertArrayEquals(Arrays.copyOfRange(whole, (int) (0.3 * RATE_HZ), (int) (0.6 * RATE_HZ)), rest, 1.0e-9);
    }

    /** Deux notes d'écart d'une octave : au milieu, la note est la moyenne géométrique, sans battement. */
    @Test
    void blendsTwoNotesWithoutBeating() {
        Percussion octave = (Percussion) AudioSamples.modules().get(5); // 60 Hz à 0 V, 120 Hz à 5 V
        double[] sound = play(new PercussionVoice(octave), 0.12,
                Map.of(JackSignal.GATE, i -> 5.0, JackSignal.CONTROL, i -> 5.0, JackSignal.PITCH, i -> 2.5));
        int crossings = 0;
        double lastS = 0.0;
        for (int i = 1; i < sound.length; i++) {
            if (sound[i - 1] - octave.restV() < 0.0 && sound[i] - octave.restV() >= 0.0) {
                crossings++;
                lastS = (double) i / RATE_HZ;
            }
        }
        assertEquals(60.0 * Math.sqrt(2.0), crossings / lastS, 1.0);
        for (int cycle = 0; cycle < crossings; cycle++) { // crête attendue : 4 V · e^(−8t), un quart de cycle plus tard
            double startS = cycle / 84.85;
            assertEquals(4.0 * Math.exp(-8.0 * startS), peak(sound, startS, startS + 1.0 / 84.85), 0.5);
        }
    }
}
