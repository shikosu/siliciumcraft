package eu.teovidal.siliciumcraft.sim.audio.rack;

import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.ADSR;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.LFO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.SECOND_VCO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCA;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCF;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.VCO;
import static eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples.after;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioBench;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RackPlayerTest {

    private static final double GATE_V = RackState.GATE_OPEN_V;

    /** @return la fréquence, d'après les passages montants par zéro, interpolés */
    private static double hz(double[] volts, int from) {
        double first = Double.NaN;
        double last = Double.NaN;
        int periods = -1;
        for (int i = from + 1; i < volts.length; i++) {
            if (volts[i - 1] < 0.0 && volts[i] >= 0.0) {
                last = i - volts[i] / (volts[i] - volts[i - 1]);
                if (periods++ < 0) {
                    first = last;
                }
            }
        }
        return periods * ModuleVoice.RATE_HZ / (last - first);
    }

    /** L'oscillateur seul à la sortie, volume au maximum. */
    private static RackState alone(int slot) {
        return after(RackSamples.modules(), new RackEdit.PlugOutput(slot), new RackEdit.SetVolume(1.0));
    }

    private static double[] playedAfter(RackState before, RackState after) {
        try (PlayedRack rack = new PlayedRack(before)) {
            return rack.play(0.3).show(after).play(0.3).volts();
        }
    }

    @Test
    @DisplayName("Ce qu'un geste ne touche pas continue à l'échantillon près")
    void whatDoesNotChangeIsExact() {
        RackState loop = after(RackSamples.synth(), new RackEdit.Plug(VCA, VCF, JackSignal.PITCH));
        for (RackState state : List.of(RackSamples.synth(), loop)) {
            double[] still = playedAfter(state, state);
            assertArrayEquals(still, playedAfter(state,
                    after(state, new RackEdit.Plug(LFO, SECOND_VCO, JackSignal.PITCH))), "cordon ailleurs");
            assertArrayEquals(still, playedAfter(state, state.withModule(7, Optional.of(RackSamples.rackModule("vcf")))),
                    "module posé ailleurs");
            assertArrayEquals(still, playedAfter(state, state.withModule(LFO, Optional.empty())),
                    "module retiré ailleurs");
            // Le serveur renvoie tout le rack : mêmes valeurs, autres objets.
            List<Optional<RackModule>> copies = state.modules().stream().map(slot -> slot.map(module ->
                    new RackModule(module.module(), module.design().withName(module.design().name())))).toList();
            assertArrayEquals(still, playedAfter(state, new RackState(copies, state.settings())), "rack renvoyé");
        }
    }

    @Test
    @DisplayName("Deux lecteurs nourris des mêmes états donnent le même son")
    void twoPlayersAgree() {
        List<double[]> played = new ArrayList<>();
        for (int player = 0; player < 2; player++) {
            RackState state = RackSamples.synth();
            try (PlayedRack rack = new PlayedRack(state)) {
                for (RackEdit edit : List.of(new RackEdit.Plug(LFO, VCF, JackSignal.PITCH),
                        new RackEdit.TurnPot(VCO, 0, 0.7), new RackEdit.SetLevel(ADSR, JackSignal.GATE, 0.0),
                        new RackEdit.SetLevel(VCO, JackSignal.PITCH, 2.0), new RackEdit.Plug(VCA, VCO, JackSignal.PITCH),
                        new RackEdit.SetLevel(ADSR, JackSignal.GATE, GATE_V), new RackEdit.PlugOutput(VCF))) {
                    state = after(state, edit);
                    rack.show(state).play(0.05);
                }
                played.add(rack.volts());
            }
        }
        assertArrayEquals(played.get(0), played.get(1));
        assertTrue(PlayedRack.peak(played.get(0), 0, played.get(0).length) > 1.0);
    }

    @Test
    @DisplayName("Un module remesuré prend la suite : ni attaque rejouée, ni période reprise du début")
    void aRemeasuredVoiceCarriesOn() {
        // Un millième de tour ne change presque rien au circuit : le son ne doit presque pas changer non plus.
        for (int slot : new int[] {VCF, VCA, ADSR}) {
            RackState state = RackSamples.synth();
            double[] still = playedAfter(state, state);
            double[] turned = playedAfter(state, after(state, new RackEdit.TurnPot(slot, 0, 0.501)));
            double gap = 0.0;
            for (int i = 0; i < still.length; i++) {
                gap = Math.max(gap, Math.abs(still[i] - turned[i]));
            }
            assertTrue(gap > 0.0 && gap < 0.02, "emplacement " + slot + " : écart de " + gap + " V");
        }
        // L'oscillateur monte de 0,69 cent par millième de tour : en 10 ms, il n'a presque pas pris d'avance.
        double[] still = playedAfter(alone(VCO), alone(VCO));
        double[] turned = playedAfter(alone(VCO), after(alone(VCO), new RackEdit.TurnPot(VCO, 0, 0.501)));
        int change = still.length / 2;
        for (int i = change; i < change + Splice.SAMPLES; i++) {
            assertEquals(still[i], turned[i], 0.1, "échantillon " + (i - change));
        }
    }

    @Test
    @DisplayName("Une position dessinée se passe du banc")
    void drawnPositionsNeedNoBench() {
        RackState state = after(RackSamples.synth(), new RackEdit.TurnPot(VCO, 0, 0.5), new RackEdit.TurnPot(VCF, 0, 0.50004));
        try (PlayedRack rack = new PlayedRack(state, design -> {
            throw new AssertionError("banc appelé pour " + design.name());
        })) {
            assertTrue(PlayedRack.peak(rack.play(0.2).volts(), 4_800, 9_600) > 1.0);
            assertTrue(rack.player.status().slots().getFirst().playing());
        }
    }

    @Test
    @DisplayName("Pendant une mesure, l'ancienne voix joue ; seule la dernière position est menée au bout")
    void onlyTheLastPositionCounts() throws InterruptedException {
        AtomicInteger started = new AtomicInteger();
        AtomicInteger finished = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        RackState state = alone(VCO);
        try (PlayedRack rack = new PlayedRack(state, design -> {
            started.incrementAndGet();
            try {
                release.await();
            } catch (InterruptedException stale) {
                throw new CancellationException();
            }
            finished.incrementAndGet();
            return RackSamples.measure(design);
        })) {
            for (int i = 1; i <= 100; i++) {
                state = after(state, new RackEdit.TurnPot(VCO, 0, 0.5 + 0.002 * i));
                rack.player.update(state, true);
                rack.play(0.002);
            }
            SlotStatus status = rack.player.status().slots().getFirst();
            assertTrue(status.playing() && status.measuring());
            assertEquals(261.63, hz(rack.play(0.2).volts(), 9_600), 0.5, "l'ancienne voix");
            release.countDown();
            int from = rack.settle().size();
            assertEquals(261.63 * Math.pow(2.0, 0.2), hz(rack.play(0.3).volts(), from + 2_400), 0.5, "la nouvelle");
            assertEquals(1, finished.get());
            assertTrue(started.get() <= 100);
            // Retour à une position déjà mesurée : le banc ne sert plus.
            rack.show(after(state, new RackEdit.TurnPot(VCO, 0, 0.3))).show(state);
            assertEquals(2, finished.get());
        }
    }

    @Test
    @DisplayName("Un refus du banc rend le module muet et se lit sur la façade, jusqu'à une bonne position")
    void aRejectedModuleIsMute() {
        RackState state = alone(VCO);
        RackState refused = after(state, new RackEdit.TurnPot(VCO, 0, 1.0));
        try (PlayedRack rack = new PlayedRack(state)) {
            int from = rack.play(0.1).show(refused).size();
            SlotStatus status = rack.player.status().slots().getFirst();
            assertFalse(status.playing() || status.measuring());
            assertEquals(AudioReport.Reason.TOO_QUIET, status.rejected().orElseThrow().reason());
            double[] volts = rack.play(0.5).volts();
            assertEquals(0.0, PlayedRack.peak(volts, from + 12_000, volts.length));
            assertEquals(0.0, rack.player.status().level(), 0.05);
            from = rack.show(state).size();
            assertEquals(new SlotStatus(true, false, Optional.empty()), rack.player.status().slots().getFirst());
            volts = rack.play(0.2).volts();
            assertEquals(5.0, PlayedRack.peak(volts, from + 4_800, volts.length), 0.05);
            assertEquals(0.5, rack.player.status().level(), 0.01);
            assertEquals(SlotStatus.EMPTY, rack.player.status().slots().getLast());
        }
    }

    @Test
    @DisplayName("Un cordon vers une entrée que la nouvelle voix n'a plus est ignoré")
    void anInputCanDisappear() {
        RackState state = after(alone(VCO), new RackEdit.Plug(LFO, VCO, JackSignal.PITCH));
        try (PlayedRack rack = new PlayedRack(state)) {
            rack.play(0.2).show(after(state, new RackEdit.TurnPot(VCO, 0, RackSamples.STUCK_POSITION)));
            int from = rack.size();
            double fixedHz = 261.63 * Math.pow(2.0, RackSamples.STUCK_POSITION - 0.5);
            assertEquals(fixedHz, hz(rack.play(0.3).volts(), from + 2_400), 0.5, "une seule note, sans vibrato");
            from = rack.show(state).size();
            double[] volts = rack.play(0.5).volts();
            assertTrue(rack.player.failure().isEmpty());
            assertTrue(PlayedRack.steepest(volts, from + 2_400, volts.length) > 3.0
                    * PlayedRack.steepest(volts, from - 4_800, from), "le LFO module de nouveau la hauteur");
        }
    }

    @Test
    @DisplayName("±5 V font la moitié de la pleine échelle, 12 V n'en sortent pas, et le continu est arrêté")
    void outputLevel() {
        double[] volts = playedAfter(alone(VCO), alone(VCO));
        assertEquals(5.0, PlayedRack.peak(volts, 4_800, volts.length), 0.05);
        OutputStage stage = new OutputStage();
        double[] line = new double[RackPlayer.BLOCK];
        short[] out = new short[RackPlayer.BLOCK];
        short highest = 0;
        for (int block = 0; block < 3_000; block++) {
            for (int i = 0; i < line.length; i++) {
                line[i] = 12.0 * Math.sin(2.0 * Math.PI * (block * line.length + i) / 100.0);
            }
            stage.process(line, 1.0, true, out, 0);
            for (short sample : out) {
                highest = (short) Math.max(highest, sample);
            }
        }
        assertTrue(highest > 0.96 * Short.MAX_VALUE && highest < Short.MAX_VALUE, "crête " + highest);
        Arrays.fill(line, 8.0);
        for (int block = 0; block < 1_500; block++) {
            stage.process(line, 1.0, true, out, 0);
        }
        assertArrayEquals(new short[RackPlayer.BLOCK], out);
        assertThrows(IllegalArgumentException.class, () -> new RackPlayer(null).render(new short[33], 33));
    }

    @Test
    @DisplayName("Rack éteint : 10 ms de fondu, puis un silence exact qui ne coûte rien")
    void stopped() {
        RackState state = alone(VCO);
        try (PlayedRack rack = new PlayedRack(state)) {
            int off = rack.play(0.2).size();
            rack.player.update(state, false);
            double[] volts = rack.play(0.2).volts();
            assertTrue(PlayedRack.peak(volts, off, off + Splice.SAMPLES / 2) > 1.0);
            assertEquals(0.0, PlayedRack.peak(volts, off + Splice.SAMPLES, volts.length));
            int on = rack.size();
            rack.player.update(state, true);
            volts = rack.play(0.2).volts();
            assertEquals(5.0, PlayedRack.peak(volts, on + 2_400, volts.length), 0.05);
        }
    }

    @Test
    @DisplayName("Le vrai banc remesure un oscillateur dont on tourne le potentiomètre")
    void theRealBench() {
        // R3 = 10 kΩ devient 5 kΩ et un potentiomètre de 10 kΩ, monté en résistance variable.
        AudioSheet sheet = new AudioSheet().add("op_amp_audio", "U1", Map.of(), "P", "N", "OSC", "VCC", "VEE")
                .resistor("R1", 1.0e5, "OSC", "P").resistor("R2", 1.0e5, "P", "0").resistor("R3", 5.0e3, "OSC", "X")
                .add("potentiometer", "RV1", Map.of("position", 0.5), "X", "N", "N").capacitor("C1", 1.0e-7, "N", "0")
                .add("jack", "JO", Map.of("jack_signal", (double) JackSignal.AUDIO.ordinal()), "OSC", "0");
        SchematicDesign design = sheet.design();
        AudioModule module = ((AudioReport.Accepted) AudioBench.test(design)).module();
        RackState state = after(RackState.empty().withModule(0, Optional.of(new RackModule(module, design))),
                new RackEdit.PlugOutput(0));
        try (PlayedRack rack = new PlayedRack(state, AudioBench::test)) {
            double[] volts = rack.play(0.3).show(after(state, new RackEdit.TurnPot(0, 0, 0.0))).play(0.3).volts();
            double before = hz(Arrays.copyOf(volts, volts.length / 2), 2_400);
            double after = hz(volts, volts.length / 2 + 2_400);
            assertEquals(451.6, before, 3.0);
            assertEquals(2.0, after / before, 0.02, "la moitié de la résistance, le double de la fréquence");
        }
    }

    /** Une porte, un coup : la touche tenue ne le répète pas, la suivante le rejoue. */
    @Test
    void aGateStrikesAPercussion() {
        RackState closed = after(RackState.empty().withModule(0, Optional.of(RackSamples.rackModule("kick"))),
                new RackEdit.PlugOutput(0), new RackEdit.SetVolume(1.0));
        RackState open = after(closed, new RackEdit.SetLevel(0, JackSignal.GATE, GATE_V));
        RackState louder = after(closed, new RackEdit.SetLevel(0, JackSignal.CONTROL, GATE_V));
        try (PlayedRack rack = new PlayedRack(closed)) {
            int first = rack.play(0.2).show(open).size();
            int second = rack.play(1.5).show(louder).play(0.1)
                    .show(after(louder, new RackEdit.SetLevel(0, JackSignal.GATE, GATE_V))).size();
            double[] volts = rack.play(0.3).volts();
            assertEquals(0.0, PlayedRack.peak(volts, 0, first), 1.0e-9, "porte fermée");
            double strong = PlayedRack.peak(volts, second, volts.length);
            double weak = PlayedRack.peak(volts, first, first + 9_600);
            assertTrue(weak > 0.5, () -> weak + " V");
            assertEquals(2.0, strong / weak, 0.1, "l'accent double le niveau");
            assertTrue(PlayedRack.peak(volts, first + 48_000, second) < 1.0e-3 * weak, "un seul coup par porte");
        }
    }

    // ---- Fiches forgées --------------------------------------------------------------------------------------

    private static List<AudioModule> absurdModules() {
        double nan = Double.NaN;
        double huge = 1.0e300;
        List<Double> bad = new ArrayList<>(Collections.nCopies(AudioModule.RESPONSE_POINTS, nan));
        bad.set(3, huge);
        bad.set(4, -huge);
        List<Double> wave = new ArrayList<>(Collections.nCopies(AudioModule.WAVE_SAMPLES, huge));
        wave.set(0, nan);
        List<AudioModule.Harmonic> harmonics = List.of(new AudioModule.Harmonic(0.0, 0.0),
                new AudioModule.Harmonic(huge, 1.0));
        List<AudioModule.Envelope.Point> curve = List.of(new AudioModule.Envelope.Point(0.0, nan),
                new AudioModule.Envelope.Point(1.0e-300, huge), new AudioModule.Envelope.Point(huge, -huge));
        return List.of(
                new AudioModule.Oscillator(List.of(new AudioModule.Oscillator.Note(-huge, huge, nan, huge),
                        new AudioModule.Oscillator.Note(huge, Double.MIN_VALUE, huge, nan)), wave, nan),
                new AudioModule.Oscillator(List.of(new AudioModule.Oscillator.Note(0.0, Double.POSITIVE_INFINITY, huge,
                        nan)), wave, 0.0),
                new AudioModule.Filter(AudioModule.Filter.Kind.BAND_PASS, Optional.of(JackSignal.PITCH),
                        List.of(new AudioModule.Filter.Point(-huge, nan, huge, nan, huge, bad),
                                new AudioModule.Filter.Point(huge, 0.0, -huge, 0.0, nan, bad)), harmonics, 0.0),
                new AudioModule.ControlledAmplifier(AudioModule.ControlledAmplifier.Law.EXPONENTIAL,
                        List.of(new AudioModule.ControlledAmplifier.Point(-huge, huge, nan),
                                new AudioModule.ControlledAmplifier.Point(huge, nan, huge)), bad, nan, harmonics, 0.0),
                new AudioModule.Envelope(nan, huge, -huge, nan, huge, -1.0, curve, curve, curve, 0.0),
                new AudioModule.Converter(JackSignal.PITCH, 0.0, List.of(nan, huge), huge, nan, nan, nan, 0.0),
                new AudioModule.Percussion(List.of(JackSignal.CONTROL, JackSignal.PITCH), huge, List.of(
                        new AudioModule.Percussion.Hit(-huge, huge, List.of(new AudioModule.Percussion.Point(0.0, 26.0),
                                new AudioModule.Percussion.Point(1.0e-6, -26.0)),
                                new AudioModule.Percussion.Tail(2.0e4, 1.0e-3))), nan));
    }

    @Test
    @DisplayName("Une fiche forgée ne lève rien, ne bloque rien, et son son reste borné")
    void forgedSheets() {
        Part strange = new Part("potentiometer", 1 << 30, 0, Orientation.R0, "",
                Map.of("position", Double.NaN, "?", 1.0));
        SchematicDesign design = new SchematicDesign("\n", "?", List.of(strange, RackSamples.pot(-5.0)), List.of(),
                List.of());
        RackState state = RackState.empty();
        List<AudioModule> modules = absurdModules();
        for (int slot = 0; slot < modules.size(); slot++) {
            state = state.withModule(slot, Optional.of(new RackModule(modules.get(slot), design)));
        }
        state = after(state, new RackEdit.SetVolume(1.0));
        for (int to = 0; to < modules.size(); to++) {
            for (JackSignal input : state.modules().get(to).orElseThrow().inputs()) {
                state = after(state, new RackEdit.Plug((to + 1) % modules.size(), to, input));
            }
        }
        try (PlayedRack rack = new PlayedRack(state, AudioBench::test)) {
            for (int slot = 0; slot < modules.size(); slot++) {
                rack.show(after(state, new RackEdit.PlugOutput(slot))).play(0.1);
            }
            assertTrue(rack.player.failure().isEmpty());
            // Potentiomètre tourné : le banc reçoit un schéma impossible. Le module se tait, et la façade le voit.
            RackState turned = after(state, new RackEdit.PlugOutput(0), new RackEdit.TurnPot(0, 0, 0.7));
            int from = rack.show(turned).size();
            assertEquals(SlotStatus.EMPTY, rack.player.status().slots().getFirst());
            double[] volts = rack.play(0.5).volts();
            assertEquals(0.0, PlayedRack.peak(volts, from + 12_000, volts.length));
            assertTrue(rack.player.failure().isEmpty());
        }
    }

    @Test
    @DisplayName("Un lecteur abandonné et son atelier ne laissent aucun fil")
    void closing() throws InterruptedException {
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        PlayedRack rack = new PlayedRack(RackSamples.synth(), design -> {
            running.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException stop) {
                interrupted.countDown();
            }
            throw new CancellationException();
        });
        rack.player.update(after(RackSamples.synth(), new RackEdit.TurnPot(VCO, 0, 0.1)), true);
        running.await();
        rack.close();
        interrupted.await();
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (Thread.getAllStackTraces().keySet().stream()
                .anyMatch(thread -> thread.getName().equals(ModuleWorkshop.THREAD_NAME))) {
            assertTrue(System.nanoTime() < deadline, "un fil de l'atelier vit encore");
            Thread.sleep(5);
        }
        rack.player.update(RackSamples.synth(), true); // après la fermeture : sans effet, sans erreur
    }

    /** Un passe-bande très résonant sur la fondamentale : remesuré, il garde l'oscillation accumulée. */
    @Test
    @DisplayName("Un filtre résonant remesuré ne perd pas de volume")
    void aResonanceSurvivesANewMeasure() {
        double[] commandsV = {-5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5};
        AudioModule filter = MeasuredFilters.formula(AudioModule.Filter.Kind.BAND_PASS, Optional.of(JackSignal.PITCH),
                commandsV, (commandV, hz) -> MeasuredFilters.bandPass(hz, 261.63 * Math.pow(2.0, commandV), 30.0),
                x -> x);
        SchematicDesign design = new SchematicDesign("résonant", "AUDIO", List.of(new Part("potentiometer", 0, 0,
                Orientation.R0, "RV1", Map.of("position", 0.5))), List.of(), List.of());
        RackState state = after(RackSamples.modules().withModule(VCF, Optional.of(new RackModule(filter, design))),
                new RackEdit.Plug(VCO, VCF, JackSignal.AUDIO), new RackEdit.PlugOutput(VCF),
                new RackEdit.SetVolume(1.0));
        try (PlayedRack rack = new PlayedRack(state, turned -> new AudioReport.Accepted(filter, 1))) {
            rack.play(1.5);
            int at = rack.size();
            double[] volts = rack.show(after(state, new RackEdit.TurnPot(VCF, 0, 0.501))).play(0.5).volts();
            double calm = PlayedRack.peak(volts, at - 4800, at);
            for (int i = at; i + 400 <= volts.length; i += 400) { // deux périodes
                assertEquals(calm, PlayedRack.peak(volts, i, i + 400), 0.05 * calm, "à l'échantillon " + (i - at));
            }
        }
    }

    @Test
    @DisplayName("Un rack sans rien à mesurer n'attend pas les mesures d'un autre")
    void aReadyModuleDoesNotWaitForTheBench() throws InterruptedException {
        CountDownLatch end = new CountDownLatch(1);
        try (ModuleWorkshop workshop = new ModuleWorkshop(design -> {
            try {
                end.await();
            } catch (InterruptedException cancelled) {
                throw new CancellationException();
            }
            return RackSamples.measure(design);
        }); RackPlayer slow = new RackPlayer(workshop); RackPlayer ready = new RackPlayer(workshop)) {
            RackState turned = RackSamples.modules();
            for (int slot : new int[] {VCO, VCF, VCA, ADSR}) {
                turned = after(turned, new RackEdit.TurnPot(slot, 0, 0.3));
            }
            slow.update(turned, true);
            ready.update(RackSamples.synth(), true);
            long deadline = System.nanoTime() + 10_000_000_000L;
            while (ready.status().slots().stream().anyMatch(SlotStatus::measuring)) {
                assertTrue(System.nanoTime() < deadline, "bloqué derrière les mesures de l'autre rack");
                Thread.sleep(1);
            }
            assertTrue(slow.status().slots().get(VCO).measuring());
        }
    }
}
