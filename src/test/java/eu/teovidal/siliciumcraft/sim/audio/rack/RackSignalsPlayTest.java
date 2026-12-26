package eu.teovidal.siliciumcraft.sim.audio.rack;

import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCA;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.after;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le clavier et le bus, jusqu'au son ({@code docs/15-AUDIO.md} §9). */
class RackSignalsPlayTest {

    private static final int DAC = 7;
    private static final double MIDDLE_C_HZ = 261.63;
    private static final double MAX_CENTS = 1.0;
    /** Plus grand écart admis sur la durée d'un pas de séquence. */
    private static final double MAX_STEP_ERROR_S = 2.0e-3;
    /** En dessous, c'est du silence : 54 dB sous la pleine échelle. */
    private static final double SILENCE_V = 0.02;
    private static final int STEP_TICKS = 5;
    private static final double TICK_S = 0.05;
    private static final int GATE_RANK = 8;
    /** Hauteurs de la séquence, en demi-tons. */
    private static final int[] TUNE = {0, 4, 7, 12, 11, 7, 5, 2};

    /** Convertisseur 8 bits où un demi-ton vaut 4 pas : 1/48 V par pas. */
    private static RackModule converter() {
        List<Double> bits = new ArrayList<>();
        for (int bit = 0; bit < 8; bit++) {
            bits.add((1 << bit) / 48.0);
        }
        return new RackModule(new AudioModule.Converter(JackSignal.PITCH, 0.0, bits, 255.0 / 48.0, 0.0, 0.0, 1.0e-5, 0.1),
                new SchematicDesign("dac", "AUDIO", List.of(), List.of(), List.of()));
    }

    /** VCO → VCA → sortie, volume au maximum ; la porte donnée ouvre l'ampli. */
    private static RackState voice(RackSource gate) {
        return after(RackSamples.modules().withModule(DAC, Optional.of(converter())),
                new RackEdit.Plug(VCO, VCA, JackSignal.AUDIO),
                new RackEdit.Plug(gate.origin(), VCA, JackSignal.CONTROL), new RackEdit.PlugOutput(VCA),
                new RackEdit.SetVolume(1.0));
    }

    private static RackState sequenced() {
        return after(voice(RackSource.GATE_A), new RackEdit.Plug(DAC, VCO, JackSignal.PITCH));
    }

    private static double hz(double[] volts, int from, int to) {
        double first = Double.NaN;
        double last = Double.NaN;
        int periods = -1;
        for (int i = from + 1; i < to; i++) {
            if (volts[i - 1] < 0.0 && volts[i] >= 0.0) {
                last = i - volts[i] / (volts[i] - volts[i - 1]);
                if (periods++ < 0) {
                    first = last;
                }
            }
        }
        return periods * ModuleVoice.RATE_HZ / (last - first);
    }

    private static void assertNote(int semitone, double hz) {
        assertEquals(0.0, 1_200.0 * Math.log(hz / MIDDLE_C_HZ) / Math.log(2.0) - 100.0 * semitone, MAX_CENTS,
                "demi-ton " + semitone);
    }

    @Test
    @DisplayName("Critère 1 : la gamme du clavier est juste à 1 cent près")
    void theKeyboardIsInTune() {
        RackState state = after(voice(RackSource.KEYBOARD_GATE),
                new RackEdit.Plug(RackSource.KEYBOARD_PITCH.origin(), VCO, JackSignal.PITCH));
        try (PlayedRack rack = new PlayedRack(state)) {
            rack.play(0.1);
            assertEquals(0.0, PlayedRack.peak(rack.volts(), 0, rack.size()), 1.0e-3, "aucune touche");
            for (int semitone = -24; semitone <= 24; semitone++) {
                rack.player.play(new RackSignals.Key(semitone, true));
                int from = rack.size() + ModuleVoice.RATE_HZ / 100;
                rack.play(0.3);
                assertNote(semitone, hz(rack.volts(), from, rack.size()));
            }
            rack.player.play(new RackSignals.Key(24, false));
            int released = rack.play(0.02).size();
            rack.play(0.1);
            // Ce qui reste est la traîne du filtre qui coupe le continu à la sortie.
            assertEquals(0.0, PlayedRack.peak(rack.volts(), released, rack.size()), SILENCE_V, "touche lâchée");
        }
    }

    @Test
    @DisplayName("Une touche déjà tenue sonne dès le début ; celles d'un autre joueur gardent leur rythme")
    void theKeysOfAnotherPlayer() {
        RackState state = after(voice(RackSource.KEYBOARD_GATE),
                new RackEdit.Plug(RackSource.KEYBOARD_PITCH.origin(), VCO, JackSignal.PITCH));
        try (PlayedRack rack = new PlayedRack(state)) {
            rack.player.begin(RackSignals.NONE.with(new RackSignals.Key(12, true)));
            rack.play(0.1);
            int from = rack.size();
            rack.play(0.2);
            assertNote(12, hz(rack.volts(), from, rack.size()));
            // Trois paquets arrivés ensemble, joués à 200 ms l'un de l'autre.
            int start = rack.size();
            rack.player.key(70_000, new RackSignals.Key(12, false));
            rack.player.key(70_200, new RackSignals.Key(0, true));
            rack.player.key(70_400, new RackSignals.Key(0, false));
            rack.play(0.8);
            List<Integer> onsets = onsets(Arrays.copyOfRange(rack.volts(), start + ModuleVoice.RATE_HZ / 5, rack.size()));
            assertEquals(1, onsets.size());
            assertEquals(0.3, 0.2 + onsets.getFirst() / (double) ModuleVoice.RATE_HZ, MAX_STEP_ERROR_S);
        }
    }

    /** Un mot envoyé à une date, en millisecondes, et reçu plus tard. */
    private record Sent(long dateMs, double arrivalS, BusWord word) {
    }

    /** La carte du joueur : à chaque pas, une note pendant 3 ticks puis 2 ticks de silence. */
    private static List<Sent> sequence(int steps, double jitterS, long seed) {
        Random random = new Random(seed);
        List<Sent> sent = new ArrayList<>();
        double arrivalS = 0.0;
        for (int step = 0; step < steps; step++) {
            int note = 4 * TUNE[step % TUNE.length];
            for (int part = 0; part < 2; part++) {
                long tick = (long) step * STEP_TICKS + 3L * part;
                int high = note | (part == 0 ? 1 << GATE_RANK : 0);
                // Les paquets se suivent toujours dans l'ordre.
                arrivalS = Math.max(arrivalS, tick * TICK_S + random.nextDouble() * jitterS);
                sent.add(new Sent(50_000_000L + 50L * tick, arrivalS, new BusWord(~high, high, 0)));
            }
        }
        return sent;
    }

    private static double[] listen(List<Sent> sent, double seconds) {
        double chunkS = 4.0 * RackPlayer.BLOCK / ModuleVoice.RATE_HZ; // comme RackSoundThread
        try (PlayedRack rack = new PlayedRack(sequenced())) {
            int next = 0;
            for (double nowS = 0.0; nowS < seconds; nowS += chunkS) {
                while (next < sent.size() && sent.get(next).arrivalS() <= nowS) {
                    rack.player.bus(sent.get(next).dateMs(), sent.get(next).word());
                    next++;
                }
                rack.play(chunkS);
            }
            return rack.volts();
        }
    }

    /** @return les échantillons où le son commence, après au moins 20 ms de silence */
    private static List<Integer> onsets(double[] volts) {
        List<Integer> onsets = new ArrayList<>();
        int silent = ModuleVoice.RATE_HZ;
        for (int i = 0; i < volts.length; i++) {
            if (Math.abs(volts[i]) < SILENCE_V) {
                silent++;
            } else {
                if (silent > ModuleVoice.RATE_HZ / 50) {
                    onsets.add(i);
                }
                silent = 0;
            }
        }
        return onsets;
    }

    @Test
    @DisplayName("Critère 2 : huit notes en boucle par le bus, en mesure malgré 80 ms de gigue")
    void theSequencerKeepsTime() {
        int steps = 32;
        double[] volts = listen(sequence(steps, 0.080, 11), steps * STEP_TICKS * TICK_S + 0.3);
        List<Integer> onsets = onsets(volts);
        assertEquals(steps, onsets.size());
        for (int step = 0; step < steps; step++) {
            int at = onsets.get(step);
            assertNote(TUNE[step % TUNE.length], hz(volts, at + 480, at + 6_000));
            if (step > 0) {
                assertEquals(STEP_TICKS * TICK_S, (at - onsets.get(step - 1)) / (double) ModuleVoice.RATE_HZ,
                        MAX_STEP_ERROR_S, "pas " + step);
            }
        }
    }

    @Test
    @DisplayName("Critère 3 : deux clients aux retards différents entendent la même suite")
    void twoClientsHearTheSame() {
        double[] near = listen(sequence(8, 0.005, 1), 2.4);
        double[] far = listen(sequence(8, 0.080, 2), 2.4);
        List<Integer> nearOnsets = onsets(near);
        List<Integer> farOnsets = onsets(far);
        assertEquals(8, nearOnsets.size());
        assertEquals(8, farOnsets.size());
        for (int step = 0; step < 8; step++) {
            assertEquals(hz(near, nearOnsets.get(step) + 480, nearOnsets.get(step) + 6_000),
                    hz(far, farOnsets.get(step) + 480, farOnsets.get(step) + 6_000), 0.05);
        }
    }

    @Test
    @DisplayName("Un conducteur à X, à Z ou en conflit vaut 0")
    void uncertainConductorsAreZero() {
        int gate = 1 << GATE_RANK;
        for (BusWord word : List.of(BusWord.NONE, new BusWord(0, 0, gate), new BusWord(gate, gate, 0),
                new BusWord(0, gate, gate), new BusWord(gate, 0, 0))) {
            try (PlayedRack rack = new PlayedRack(sequenced())) {
                rack.player.begin(RackSignals.NONE.with(word));
                rack.play(0.1);
                assertEquals(0.0, PlayedRack.peak(rack.volts(), 0, rack.size()), 1.0e-3, word.toString());
            }
        }
    }

    @Test
    @DisplayName("Porte et convertisseur suivent les conducteurs choisis en façade")
    void theFacadeChoosesTheConductors() {
        RackState state = after(sequenced(), new RackEdit.TapGate(0, 31), new RackEdit.TapConverter(DAC, 16));
        try (PlayedRack rack = new PlayedRack(sequenced())) {
            rack.player.begin(RackSignals.NONE.with(new BusWord(0, 1 << 31 | 48 << 16, 0)));
            rack.play(0.1);
            assertEquals(0.0, PlayedRack.peak(rack.volts(), 0, rack.size()), 1.0e-3, "mauvais conducteurs");
            int from = rack.show(state).play(0.05).size();
            rack.play(0.3);
            assertNote(12, hz(rack.volts(), from, rack.size()));
        }
    }

    @Test
    @DisplayName("Déplacer un cordon ailleurs ne change pas un échantillon de la note tenue")
    void aHeldNoteSurvivesAnotherCable() {
        List<double[]> played = new ArrayList<>();
        for (boolean moved : List.of(false, true)) {
            RackState state = sequenced();
            try (PlayedRack rack = new PlayedRack(state)) {
                rack.player.begin(RackSignals.NONE.with(new BusWord(0, 1 << GATE_RANK | 28, 0)));
                rack.play(0.2);
                rack.show(moved ? after(state, new RackEdit.Plug(RackSource.GATE_B.origin(), RackSamples.ADSR,
                        JackSignal.GATE)) : state).play(0.2);
                played.add(rack.volts());
            }
        }
        assertArrayEquals(played.get(0), played.get(1));
        assertTrue(PlayedRack.peak(played.get(0), 0, played.get(0).length) > 1.0);
    }
}
