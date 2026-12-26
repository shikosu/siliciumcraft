package eu.teovidal.siliciumcraft.sim.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import eu.teovidal.siliciumcraft.sim.audio.ListeningResult.Ending;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;

/** Du schéma au son, avec le vrai solveur. */
class SoundCalculationTest {

    /** Le générateur d'essai d'un jack d'entrée, relié à un jack de sortie : 1 kΩ contre 100 kΩ. */
    private static AudioSheet wire(double amplitudeV, double frequencyHz) {
        return new AudioSheet()
                .add("jack", "J1", Map.of("jack_input", 1.0, "amplitude", amplitudeV, "frequency", frequencyHz),
                        "X", "0")
                .add("jack", "J2", Map.of(), "X", "0");
    }

    @Test
    @DisplayName("Un sinus de jack à jack : fréquence à 0,1 %, amplitude à 1 %, durée exacte")
    void sine() throws InterruptedException {
        for (double frequencyHz : new double[] {440.0, 8.0e3}) {
            ListeningResult result = wire(4.0, frequencyHz).calculation(0.5).run();
            assertInstanceOf(Ending.Complete.class, result.ending());
            assertEquals(24_000, result.samples().length);
            assertFalse(result.isLoud());
            double[] samples = AudioSheet.toDouble(result.samples());
            assertEquals(frequencyHz, AudioSheet.frequencyHz(samples, 4_800), 1.0e-3 * frequencyHz);
            double expected = 4.0 / 5.0 * 100.0 / 101.0 * Short.MAX_VALUE;
            // À 8 kHz, les 8 pas par période rognent encore un peu les sommets : 5 %.
            assertEquals(expected, AudioSheet.amplitude(samples, frequencyHz, 4_800, 19_200),
                    (frequencyHz < 1.0e3 ? 0.01 : 0.06) * expected);
        }
    }

    @Test
    @DisplayName("Un 30 kHz sans aucun condensateur reste inaudible : ni le solveur ni le filtre ne le replient")
    void ultrasoundStaysInaudible() throws InterruptedException {
        ExtractedCircuit circuit = new AudioSheet()
                .add("sine_source", "V1", Map.of("amplitude", 5.0, "frequency", 3.0e4), "X", "0")
                .add("jack", "J1", Map.of(), "X", "0").circuit();
        ListeningResult result = new SoundCalculation(circuit,
                ListenedSignal.choose(circuit, Optional.empty()).orElseThrow(), 0.2, 1.0e6, 1_000_000,
                System::nanoTime).run();
        double[] samples = AudioSheet.toDouble(result.samples());
        assertTrue(AudioSheet.peak(samples, 480, samples.length - 480) < 32.767, "crête : " + result.peak()); // −60 dB
    }

    @Test
    @DisplayName("Oscillateur ±12 V : la fréquence de LTspice à 1 %, crête réduite et signalée")
    void oscillator() throws InterruptedException {
        ListeningResult result = new AudioSheet().oscillator().add("jack", "J1", Map.of(), "OSC", "0")
                .calculation(0.4).run();
        assertInstanceOf(Ending.Complete.class, result.ending());
        assertEquals(AudioSheet.OSCILLATOR_HZ,
                AudioSheet.frequencyHz(AudioSheet.toDouble(result.samples()), 4_800), 0.01 * AudioSheet.OSCILLATOR_HZ);
        assertTrue(result.isLoud());
        // Le TL072 s'arrête entre 1,33 et 1,5 V des rails : c'est la crête du circuit qu'on annonce.
        assertEquals(10.6, result.peak(), 0.15);
        double[] samples = AudioSheet.toDouble(result.samples());
        assertEquals(Short.MAX_VALUE, AudioSheet.peak(samples, 0, samples.length), 1.0);
    }

    @Test
    @DisplayName("Créneau de ±5 V, le niveau normal d'un synthé : ni écrêté, ni signalé trop fort")
    void squareAtLineLevel() throws InterruptedException {
        ListeningResult result = new AudioSheet()
                .add("pulse_source", "V1", Map.of("low", -5.0, "high", 5.0, "width", 1.0e-3, "period", 2.0e-3),
                        "X", "0")
                .add("jack", "J1", Map.of(), "X", "0").calculation(0.3).run();
        assertFalse(result.isLoud());
        assertEquals(5.0, result.peak(), 0.05);
        assertEquals(500.0, AudioSheet.frequencyHz(AudioSheet.toDouble(result.samples()), 4_800), 0.5);
    }

    @Test
    @DisplayName("Fronts sans condensateur : pas de note parasite au-dessus de −55 dB entre deux harmoniques")
    void edgesAreClean() throws InterruptedException {
        double frequencyHz = 1_234.0; // sa période ne tombe pas juste sur les pas de 1/48 000 s
        double[] samples = AudioSheet.toDouble(new AudioSheet().add("pulse_source", "V1", Map.of("low", -5.0,
                        "high", 5.0, "width", 0.5 / frequencyHz, "period", 1.0 / frequencyHz), "X", "0")
                .add("jack", "J1", Map.of(), "X", "0").calculation(1.2).run().samples());
        // Un créneau n'a que des harmoniques impaires : sur 1 s juste, tout le reste est parasite.
        double fundamental = AudioSheet.amplitude(samples, frequencyHz, 4_800, 52_800);
        for (double strayHz = 137.0; strayHz < 1.2e4; strayHz += 211.0) {
            double stray = AudioSheet.amplitude(samples, strayHz, 4_800, 52_800);
            assertTrue(20.0 * Math.log10(stray / fundamental) < -55.0, strayHz + " Hz");
        }
    }

    @Test
    @DisplayName("Temps de calcul épuisé : on garde le son déjà calculé")
    void timeLimit() throws InterruptedException {
        ExtractedCircuit circuit = wire(4.0, 440.0).circuit();
        ListenedSignal signal = ListenedSignal.choose(circuit, Optional.empty()).orElseThrow();
        AtomicLong nowNs = new AtomicLong();
        // Horloge qui avance d'une milliseconde par lecture : 2 s de calcul font 2 000 pas.
        SoundCalculation slow = new SoundCalculation(circuit, signal, 3.0, 2.0, 1_000_000,
                () -> nowNs.addAndGet(1_000_000));
        ListeningResult result = slow.run();
        assertInstanceOf(Ending.TooSlow.class, result.ending());
        assertEquals(2_000 / 48_000.0, result.durationS(), 0.01);
        assertFalse(result.isSilent());
        assertEquals(1.0, slow.progress());

        ListeningResult capped = new SoundCalculation(circuit, signal, 3.0, 1.0e6, 480, System::nanoTime).run();
        assertInstanceOf(Ending.TooSlow.class, capped.ending());
        assertTrue(capped.samples().length > 0 && capped.samples().length <= 480);
    }

    @Test
    @DisplayName("Un composant grille : le son s'arrête là, et on sait lequel")
    void burntPart() throws InterruptedException {
        ListeningResult result = wire(4.0, 440.0).resistor("R7", 30.0, "VCC", "0").calculation(3.0).run();
        Ending.Burnt burnt = assertInstanceOf(Ending.Burnt.class, result.ending());
        assertEquals("R7", burnt.part().ref());
        assertTrue(result.durationS() > 0.01 && result.durationS() < 2.9, result.durationS() + " s");
        assertFalse(result.isSilent());
    }

    @Test
    @DisplayName("Échec du solveur : le défaut est placé sur le schéma")
    void solverFailure() throws InterruptedException {
        ListeningResult result = wire(4.0, 440.0)
                .add("dc_source", "V1", Map.of("volts", 1.0), "Z", "0")
                .add("dc_source", "V2", Map.of("volts", 2.0), "Z", "0").calculation(3.0).run();
        assertEquals(ErcIssue.Code.SOURCE_LOOP, assertInstanceOf(Ending.Failed.class, result.ending()).issue().code());
        assertEquals(0, result.samples().length);
        assertTrue(result.isSilent());
    }

    @Test
    @Timeout(20)
    @DisplayName("Session : avancement, annulation immédiate, puis une nouvelle écoute")
    void session() throws InterruptedException {
        try (ListeningSession session = new ListeningSession()) {
            assertFalse(session.isRunning());
            session.start(new AudioSheet().oscillator().add("jack", "J1", Map.of(), "OSC", "0").calculation(60.0));
            while (session.progress() == 0.0) {
                Thread.sleep(1);
            }
            assertTrue(session.isRunning());
            assertEquals(Optional.empty(), session.poll());
            session.cancel();
            assertFalse(session.isRunning());
            assertEquals(Optional.empty(), session.poll());

            // Le fil doit être libre : le calcul de 60 s, qui en prendrait autant, a bien été interrompu.
            session.start(wire(4.0, 440.0).calculation(0.1));
            Optional<ListeningResult> result = session.poll();
            while (result.isEmpty()) {
                Thread.sleep(1);
                result = session.poll();
            }
            assertEquals(4_800, result.get().samples().length);
            assertFalse(session.isRunning());
        }
    }
}
