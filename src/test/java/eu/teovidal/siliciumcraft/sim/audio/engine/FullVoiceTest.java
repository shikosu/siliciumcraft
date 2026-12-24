package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntSupplier;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.EnvelopeSamples;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Une voix de synthé entière avec les modules à OTA mesurés par le banc :
 *
 * <pre>
 *   convertisseur ─► VCO ─► VCF ─► VCA ─► sortie          porte ─► enveloppe (ampli), enveloppe (coupure)
 *              └───► second VCO (libre, ou modulant la coupure)
 * </pre>
 */
class FullVoiceTest {

    private static final int CONVERTER = 0;
    private static final int VCO = 1;
    private static final int SECOND_VCO = 2;
    private static final int VCF = 3;
    private static final int VCA = 4;
    private static final int AMP_ENVELOPE = 5;
    private static final int CUTOFF_ENVELOPE = 6;

    private static final int RATE = ModuleVoice.RATE_HZ;
    /** Codes joués par le convertisseur 8 bits, d'environ 20 mV par pas. */
    private static final int[] NOTES = {0, 51, 90, 128, 64, 26};
    private static final int NOTE_SAMPLES = RATE * 3 / 2;
    private static final int GATE_SAMPLES = RATE * 2 / 5;
    private static final double GATE_V = 5.0;

    private static final AudioModule.Oscillator OSCILLATOR = MeasuredFilters.oscillator(MeasuredFilters.otaVco());
    private static final AudioModule.Converter DAC = EnvelopeSamples.converter(8);
    private static final List<AudioModule> MODULES = List.of(DAC, OSCILLATOR, OSCILLATOR,
            MeasuredFilters.filter(MeasuredFilters.ota()), MeasuredFilters.amplifier(MeasuredFilters.otaVca()),
            EnvelopeSamples.adsr(), EnvelopeSamples.attackRelease());

    private record Synth(AudioPatch patch, ConverterVoice converter) {

        /** @param modulated vrai : le second oscillateur module la coupure à la place de son enveloppe */
        static Synth build(boolean modulated) {
            List<ModuleVoice> voices = MODULES.stream().map(VoiceFactory::create).toList();
            List<AudioPatch.Cable> cables = List.of(
                    new AudioPatch.Cable(CONVERTER, VCO, JackSignal.PITCH),
                    new AudioPatch.Cable(CONVERTER, SECOND_VCO, JackSignal.PITCH),
                    new AudioPatch.Cable(VCO, VCF, JackSignal.AUDIO),
                    new AudioPatch.Cable(modulated ? SECOND_VCO : CUTOFF_ENVELOPE, VCF, JackSignal.PITCH),
                    new AudioPatch.Cable(VCF, VCA, JackSignal.AUDIO),
                    new AudioPatch.Cable(AMP_ENVELOPE, VCA, JackSignal.CONTROL));
            return new Synth(new AudioPatch(voices, cables), (ConverterVoice) voices.get(CONVERTER));
        }

        /** Joue la suite de notes, par blocs de la taille donnée, coupés aux mouvements de la porte. */
        double[] play(IntSupplier blockSize) {
            double[] output = new double[NOTES.length * NOTE_SAMPLES];
            for (int at = 0; at < output.length;) {
                int inNote = at % NOTE_SAMPLES;
                if (inNote == 0) {
                    converter.setCode(NOTES[at / NOTE_SAMPLES]);
                }
                if (inNote == 0 || inNote == GATE_SAMPLES) {
                    double gateV = inNote == 0 ? GATE_V : 0.0;
                    patch.setInput(AMP_ENVELOPE, JackSignal.GATE, gateV);
                    patch.setInput(CUTOFF_ENVELOPE, JackSignal.GATE, gateV);
                }
                int untilEvent = (inNote < GATE_SAMPLES ? GATE_SAMPLES : NOTE_SAMPLES) - inNote;
                int count = Math.min(untilEvent, blockSize.getAsInt());
                patch.process(count);
                patch.copyOutput(VCA, output, at, count);
                at += count;
            }
            return output;
        }
    }

    private static double pitchV(int code) {
        double volts = DAC.zeroV();
        for (int bit = 0; bit < DAC.bitV().size(); bit++) {
            volts += (code >> bit & 1) * DAC.bitV().get(bit);
        }
        return volts;
    }

    private static double mean(double[] signal, int from, int to) {
        double sum = 0.0;
        for (int i = from; i < to; i++) {
            sum += signal[i];
        }
        return sum / (to - from);
    }

    /** @return la fréquence, d'après les passages montants par la moyenne, interpolés */
    private static double frequencyHz(double[] signal, int from, int to) {
        double middle = mean(signal, from, to);
        double first = Double.NaN;
        double last = Double.NaN;
        int periods = -1;
        for (int i = from + 1; i < to; i++) {
            double before = signal[i - 1] - middle;
            double now = signal[i] - middle;
            if (before < 0.0 && now >= 0.0) {
                last = i - now / (now - before);
                if (periods++ < 0) {
                    first = last;
                }
            }
        }
        return periods * RATE / (last - first);
    }

    private static double swing(double[] signal, int from, int to) {
        double middle = mean(signal, from, to);
        double peak = 0.0;
        for (int i = from; i < to; i++) {
            peak = Math.max(peak, Math.abs(signal[i] - middle));
        }
        return peak;
    }

    @Test
    void aShortTuneHasItsNotesAndItsSilences() {
        double[] output = Synth.build(false).play(() -> ModuleVoice.MAX_BLOCK);
        for (double volts : output) {
            assertTrue(Double.isFinite(volts) && Math.abs(volts) <= ModuleVoice.RAIL_V);
        }
        PitchCurve curve = new PitchCurve(OSCILLATOR);
        for (int note = 0; note < NOTES.length; note++) {
            int start = note * NOTE_SAMPLES;
            int from = start + RATE / 10;
            int to = start + GATE_SAMPLES;
            double expected = curve.exactHz(pitchV(NOTES[note]));
            double found = frequencyHz(output, from, to);
            double cents = 1200.0 * Math.log(found / expected) / Math.log(2.0);
            double loud = swing(output, from, to);
            int quietFrom = start + NOTE_SAMPLES - RATE / 10;
            double rest = swing(output, quietFrom, start + NOTE_SAMPLES);
            System.out.printf("note %d : %.3f V, %.2f Hz (attendu %.2f, %+.3f c), crête %.3f V ; silence : reste %.1f dB,"
                    + " continu %+.3f mV%n", note + 1, pitchV(NOTES[note]), found, expected, cents, loud,
                    VoiceProbe.decibels(rest / loud), 1.0e3 * mean(output, quietFrom, start + NOTE_SAMPLES));
            assertEquals(0.0, cents, 1.0);
            assertTrue(loud > 0.5, loud + " V");
            assertTrue(VoiceProbe.decibels(rest / loud) < -60.0);
        }
        writeWav(output);
    }

    @Test
    void theSoundIsTheSameAtEveryRunAndBlockSize() {
        for (boolean modulated : new boolean[] {false, true}) {
            double[] reference = Synth.build(modulated).play(() -> ModuleVoice.MAX_BLOCK);
            assertArrayEquals(reference, Synth.build(modulated).play(() -> ModuleVoice.MAX_BLOCK), 0.0);
            Random random = new Random(3);
            assertArrayEquals(reference,
                    Synth.build(modulated).play(() -> 1 + random.nextInt(ModuleVoice.MAX_BLOCK)), 1.0e-12);
            for (double volts : reference) {
                assertTrue(Double.isFinite(volts) && Math.abs(volts) <= ModuleVoice.RAIL_V);
            }
        }
    }

    @Test
    void aWholeVoiceCostsLittleAndIsQuickToBuild() {
        long startNs = VoiceProbe.cpuNs();
        Synth.build(false);
        double coldMs = 1.0e-6 * (VoiceProbe.cpuNs() - startNs);
        double warmMs = Double.POSITIVE_INFINITY;
        for (int round = 0; round < 5; round++) {
            startNs = VoiceProbe.cpuNs();
            Synth.build(false);
            warmMs = Math.min(warmMs, 1.0e-6 * (VoiceProbe.cpuNs() - startNs));
        }

        // La porte reste ouverte : tout calcule à plein, sans le coût du test autour.
        Synth synth = Synth.build(false);
        synth.converter().setCode(64);
        synth.patch().setInput(AMP_ENVELOPE, JackSignal.GATE, GATE_V);
        synth.patch().setInput(CUTOFF_ENVELOPE, JackSignal.GATE, GATE_V);
        int blocks = 10 * RATE / ModuleVoice.MAX_BLOCK;
        com.sun.management.ThreadMXBean bean =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        double best = Double.POSITIVE_INFINITY;
        long allocated = 0;
        for (int round = 0; round < 6; round++) {
            long before = bean.getCurrentThreadAllocatedBytes();
            long fromNs = VoiceProbe.cpuNs();
            for (int block = 0; block < blocks; block++) {
                synth.patch().process(ModuleVoice.MAX_BLOCK);
            }
            best = Math.min(best, (VoiceProbe.cpuNs() - fromNs) / 10.0e9);
            allocated = bean.getCurrentThreadAllocatedBytes() - before;
        }
        System.out.printf("Voix complète : %.2f %% d'un cœur, %d octets alloués ; construction %.0f ms (première), "
                + "%.0f ms ensuite%n", 100.0 * best, allocated, coldMs, warmMs);
        assertTrue(best < 0.1, best + " d'un cœur");
        assertTrue(allocated < 1000, allocated + " octets");
    }

    // ---- Calcul exact -----------------------------------------------------------------------------------------

    private static final double EXACT_PITCH_V = 1.0;
    private static final double EXACT_CUTOFF_V = 2.0;
    private static final double EXACT_CONTROL_V = 4.0;
    private static final double EXACT_DURATION_S = 0.065;
    /** Début de l'analyse, une fois les oscillations établies. */
    private static final int SETTLED = RATE / 50;
    private static final int HARMONICS = 10;

    /**
     * Les trois mêmes schémas en un seul circuit. Un cordon y devient la résistance de 1 kΩ du jack qui reçoit. La
     * coupure prend le jack « porte », faute d'un second générateur de hauteur.
     */
    private static AudioSheet wholeCircuit() {
        AudioSheet whole = new AudioSheet();
        String[] vcoOut = new String[1];
        String[] filterOut = new String[1];
        whole.append(MeasuredFilters.otaVco(), "A", (ref, values, net) -> {
            if (ref.equals("JP")) {
                whole.add("jack", "JP", values, net, "0");
            } else {
                vcoOut[0] = net;
            }
        });
        whole.append(MeasuredFilters.ota(), "B", (ref, values, net) -> {
            switch (ref) {
                case "JA" -> whole.resistor("W1", 1.0e3, vcoOut[0], net);
                case "JP" -> whole.add("jack", "JG", Map.of("jack_input", 1.0, "jack_signal",
                        (double) JackSignal.GATE.ordinal()), net, "0");
                default -> filterOut[0] = net;
            }
        });
        whole.append(MeasuredFilters.otaVca(), "C", (ref, values, net) -> {
            if (ref.equals("JA")) {
                whole.resistor("W2", 1.0e3, filterOut[0], net);
            } else {
                whole.add("jack", ref, values, net, "0");
            }
        });
        return whole;
    }

    @Test
    void theFastVoiceIsCloseToTheExactCircuit() {
        long startNs = VoiceProbe.cpuNs();
        double[] exact = MeasuredFilters.solve(wholeCircuit(), Map.of(JackSignal.PITCH, EXACT_PITCH_V,
                JackSignal.GATE, EXACT_CUTOFF_V, JackSignal.CONTROL, EXACT_CONTROL_V), EXACT_DURATION_S,
                1.0 / (4.0 * RATE), RATE);
        double seconds = 1.0e-9 * (VoiceProbe.cpuNs() - startNs);

        AudioPatch patch = new AudioPatch(
                List.of(VoiceFactory.create(MODULES.get(VCO)), VoiceFactory.create(MODULES.get(VCF)),
                        VoiceFactory.create(MODULES.get(VCA))),
                List.of(new AudioPatch.Cable(0, 1, JackSignal.AUDIO), new AudioPatch.Cable(1, 2, JackSignal.AUDIO)));
        patch.setInput(0, JackSignal.PITCH, EXACT_PITCH_V);
        patch.setInput(1, JackSignal.PITCH, EXACT_CUTOFF_V);
        patch.setInput(2, JackSignal.CONTROL, EXACT_CONTROL_V);
        double[] fast = new double[exact.length];
        patch.render(2, fast, 0, fast.length);

        double exactHz = frequencyHz(exact, SETTLED, exact.length);
        double fastHz = frequencyHz(fast, SETTLED, fast.length);
        double cents = 1200.0 * Math.log(fastHz / exactHz) / Math.log(2.0);
        System.out.printf("Calcul exact en %.1f s : %.2f Hz, voix rapide %.2f Hz (%+.2f c) ; continu %+.2f et %+.2f mV%n",
                seconds, exactHz, fastHz, cents, 1.0e3 * mean(exact, SETTLED, exact.length),
                1.0e3 * mean(fast, SETTLED, fast.length));
        double fundamental = VoiceProbe.line(exact, SETTLED, exactHz);
        for (int rank = 1; rank <= HARMONICS; rank++) {
            double expected = VoiceProbe.line(exact, SETTLED, rank * exactHz);
            double found = VoiceProbe.line(fast, SETTLED, rank * fastHz);
            System.out.printf("  rang %2d : exact %.5f V (%.1f dB), rapide %.5f V (%.1f dB), écart %+.2f dB%n", rank,
                    expected, VoiceProbe.decibels(expected / fundamental), found,
                    VoiceProbe.decibels(found / fundamental), VoiceProbe.decibels(found / expected));
        }
        // Les modules se chargent un peu dans le vrai circuit : seules la note et le fondamental sont exigés.
        assertEquals(0.0, cents, 10.0);
        assertEquals(0.0, VoiceProbe.decibels(VoiceProbe.line(fast, SETTLED, fastHz) / fundamental), 1.0);
    }

    // ---- Fichier son ------------------------------------------------------------------------------------------

    /** Écrit le son seulement si {@code -Dsiliciumcraft.wav=chemin} est donné. Pleine échelle : 10 V. */
    private static void writeWav(double[] volts) {
        String path = System.getProperty("siliciumcraft.wav");
        if (path == null) {
            return;
        }
        byte[] bytes = new byte[2 * volts.length];
        for (int i = 0; i < volts.length; i++) {
            int sample = (int) Math.round(Math.clamp(volts[i] / 10.0, -1.0, 1.0) * Short.MAX_VALUE);
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(bytes), format, volts.length)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, Path.of(path).toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
