package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.EnvelopeSamples;
import eu.teovidal.siliciumcraft.sim.audio.engine.AudioPatch.Cable;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class AudioPatchTest {

    private static final JackSignal A = JackSignal.AUDIO;
    private static final JackSignal C = JackSignal.CONTROL;

    /** Somme de ses entrées, plus une constante ; compte ses échantillons pour voir l'ordre. */
    private static final class Adder implements ModuleVoice {

        private final double added;
        private final List<JackSignal> inputs;

        Adder(double added, JackSignal... inputs) {
            this.added = added;
            this.inputs = List.of(inputs);
        }

        @Override
        public List<JackSignal> inputs() {
            return inputs;
        }

        @Override
        public void process(double[][] lines, double[] output, int count) {
            for (int i = 0; i < count; i++) {
                double sum = added;
                for (double[] line : lines) {
                    sum += Double.isFinite(line[i]) ? line[i] : 0.0;
                }
                output[i] = Math.clamp(sum, -RAIL_V, RAIL_V);
            }
        }
    }

    private static double[] render(AudioPatch patch, int module, int count) {
        double[] target = new double[count];
        patch.render(module, target, 0, count);
        return target;
    }

    @Test
    void runsSourcesFirstWhateverTheirIndexAndSharesAnOutput() {
        // 2 alimente 1 et les deux entrées de 0 : ordre 2, 1, 0 ; aucun retard.
        AudioPatch patch = new AudioPatch(List.of(new Adder(0, A, C), new Adder(1, A), new Adder(2)),
                List.of(new Cable(1, 0, A), new Cable(2, 1, A), new Cable(2, 0, C)));
        assertEquals(List.of(), patch.delayedCables());
        patch.process(1);
        double[] out = new double[1];
        patch.copyOutput(0, out, 0, 1);
        assertEquals(5.0, out[0]);
    }

    @Test
    void aLoopIsDelayedByExactlyOneBlockWhateverTheBlockSizes() {
        // Compteur : chaque tour de boucle ajoute 1.
        for (boolean self : new boolean[] {true, false}) {
            List<ModuleVoice> voices = self ? List.of(new Adder(1, A)) : List.of(new Adder(1, A), new Adder(0, A));
            List<Cable> cables = self ? List.of(new Cable(0, 0, A))
                    : List.of(new Cable(0, 1, A), new Cable(1, 0, A));
            AudioPatch patch = new AudioPatch(voices, cables);
            assertEquals(1, patch.delayedCables().size());
            Random random = new Random(1);
            double[] out = new double[320];
            for (int done = 0; done < out.length;) {
                int count = Math.min(out.length - done, 1 + random.nextInt(ModuleVoice.MAX_BLOCK));
                patch.process(count);
                patch.copyOutput(0, out, done, count);
                done += count;
            }
            for (int i = 0; i < out.length; i++) {
                assertEquals(Math.min(1 + i / ModuleVoice.MAX_BLOCK, 12), out[i], "échantillon " + i);
            }
        }
    }

    private static List<ModuleVoice> ring() {
        return List.of(new Adder(0.5, A, C), new Adder(0.25, A), new Adder(0.125, A));
    }

    @Test
    void theDelayedCableDoesNotDependOnTheCableOrder() {
        List<Cable> cables = new ArrayList<>(List.of(new Cable(1, 0, A), new Cable(2, 1, A), new Cable(0, 2, A),
                new Cable(1, 0, C)));
        AudioPatch first = new AudioPatch(ring(), cables);
        Collections.reverse(cables);
        AudioPatch second = new AudioPatch(ring(), cables);
        assertEquals(first.delayedCables(), second.delayedCables());
        assertEquals(List.of(new Cable(0, 2, A)), first.delayedCables());
        assertArrayEquals(render(first, 0, 1000), render(second, 0, 1000));
    }

    private static AudioPatch envelopes() {
        return new AudioPatch(List.of(new EnvelopeVoice(EnvelopeSamples.adsr()), new Adder(0, C),
                new EnvelopeVoice(EnvelopeSamples.attackRelease())), List.of(new Cable(0, 1, C)));
    }

    @Test
    void withoutALoopTheBlockSizeChangesNothing() {
        AudioPatch whole = envelopes();
        AudioPatch pieces = envelopes();
        whole.setInput(0, JackSignal.GATE, 5.0);
        pieces.setInput(0, JackSignal.GATE, 5.0);
        double[] expected = render(whole, 1, 4800);
        double[] actual = new double[4800];
        Random random = new Random(2);
        for (int done = 0; done < actual.length;) {
            int count = Math.min(actual.length - done, 1 + random.nextInt(ModuleVoice.MAX_BLOCK));
            pieces.render(1, actual, done, count);
            done += count;
        }
        assertArrayEquals(expected, actual);
        assertTrue(expected[4799] > 1.0);
    }

    @Test
    void unpluggedInputsHoldTheirValueAndNonFiniteOnesAreZero() {
        AudioPatch patch = new AudioPatch(List.of(new Adder(0, A)), List.of());
        assertEquals(0.0, render(patch, 0, 40)[39]);
        patch.setInput(0, A, 3.0);
        assertEquals(3.0, render(patch, 0, 40)[39]);
        for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            patch.setInput(0, A, bad);
            assertEquals(0.0, render(patch, 0, 40)[0]);
        }
        patch.setInput(0, A, -1.0e300);
        assertEquals(-ModuleVoice.RAIL_V, render(patch, 0, 40)[0], "un bouton mettrait des secondes à en revenir");
    }

    @Test
    void aKnobGlidesToItsTarget() {
        AudioPatch patch = new AudioPatch(List.of(new Adder(0, A, C)), List.of());
        patch.setInput(0, A, 1.0);
        patch.glideInput(0, A, 3.0);
        double[] out = render(patch, 0, 9_600);
        // Premier ordre de 5 ms, soit 240 échantillons.
        for (int i : new int[] {0, 239, 479, 1_000}) {
            assertEquals(3.0 - 2.0 * Math.exp(-(i + 1) / 240.0), out[i], 1.0e-9, "échantillon " + i);
        }
        assertEquals(3.0, out[9_599], 0.0); // exactement
        // Vers 0 V, le reste ne traîne pas en nombres dénormaux.
        patch.glideInput(0, A, 0.0);
        out = render(patch, 0, 9_600);
        assertEquals(0.0, out[9_599], 0.0);
        for (double volts : out) {
            assertTrue(volts == 0.0 || volts > 1.0e-9, volts + " V");
        }
    }

    @Test
    void aGlideIgnoresTheBlockSizeAndEndsWithAJump() {
        AudioPatch whole = new AudioPatch(List.of(new Adder(0, A)), List.of());
        AudioPatch pieces = new AudioPatch(List.of(new Adder(0, A)), List.of());
        whole.glideInput(0, A, -5.0);
        pieces.glideInput(0, A, -5.0);
        double[] expected = render(whole, 0, 4_800);
        double[] actual = new double[expected.length];
        Random random = new Random(4);
        for (int done = 0; done < actual.length;) {
            int count = Math.min(actual.length - done, 1 + random.nextInt(ModuleVoice.MAX_BLOCK));
            pieces.render(0, actual, done, count);
            done += count;
        }
        assertArrayEquals(expected, actual);

        // Un nouveau réglage repart de la tension atteinte ; setInput l'interrompt.
        whole.glideInput(0, A, 5.0);
        assertEquals(-5.0, render(whole, 0, 1)[0], 0.05);
        whole.setInput(0, A, 1.0);
        assertArrayEquals(new double[] {1.0, 1.0}, render(whole, 0, 2));
        assertEquals(1.0, render(whole, 0, 1_000)[999], 0.0);
        whole.glideInput(0, A, 1.0e9);
        assertEquals(ModuleVoice.RAIL_V, render(whole, 0, 9_600)[9_599], 0.0);
        whole.glideInput(0, A, Double.NaN);
        assertEquals(0.0, render(whole, 0, 9_600)[9_599], 0.0);
    }

    private static void refused(String part, Runnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(e.getMessage().contains(part), e.getMessage());
    }

    @Test
    void refusesWrongCablesWithAClearMessage() {
        ModuleVoice one = new Adder(0, A);
        refused("déjà un cordon", () -> new AudioPatch(List.of(one), List.of(new Cable(0, 0, A), new Cable(0, 0, A))));
        refused("pas de module 1", () -> new AudioPatch(List.of(one), List.of(new Cable(1, 0, A))));
        refused("pas de module -1", () -> new AudioPatch(List.of(one), List.of(new Cable(0, -1, A))));
        refused("pas de jack", () -> new AudioPatch(List.of(one), List.of(new Cable(0, 0, C))));
        refused("même voix", () -> new AudioPatch(List.of(one, one), List.of()));
        AudioPatch patch = new AudioPatch(List.of(one), List.of(new Cable(0, 0, A)));
        refused("a un cordon", () -> patch.setInput(0, A, 1.0));
        refused("pas de jack", () -> patch.setInput(0, C, 1.0));
        refused("a un cordon", () -> patch.glideInput(0, A, 1.0));
        refused("de 1 à 32", () -> patch.process(33));
        refused("de 1 à 32", () -> patch.process(0));
    }

    @Test
    void costsLittleAndAllocatesNothing() {
        ModuleVoice converter = new ConverterVoice(EnvelopeSamples.converter(8));
        AudioPatch patch = new AudioPatch(List.of(new EnvelopeVoice(EnvelopeSamples.adsr()),
                new EnvelopeVoice(EnvelopeSamples.attackRelease()), converter),
                List.of());
        int blocks = 150_000; // 100 s de son
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int warm = 0; warm < 2; warm++) {
            long bytes = threads.getCurrentThreadAllocatedBytes();
            long start = VoiceProbe.cpuNs();
            for (int block = 0; block < blocks; block++) {
                // Une note toutes les 0,2 s : la porte bouge souvent.
                if (block % 150 == 0) {
                    double gate = block / 150 % 2 == 0 ? 5.0 : 0.0;
                    patch.setInput(0, JackSignal.GATE, gate);
                    patch.glideInput(1, JackSignal.GATE, gate);
                    ((ConverterVoice) converter).setCode(block);
                }
                patch.process(ModuleVoice.MAX_BLOCK);
            }
            long elapsed = VoiceProbe.cpuNs() - start;
            long allocated = threads.getCurrentThreadAllocatedBytes() - bytes;
            if (warm == 1) {
                System.out.printf("2 enveloppes et 1 convertisseur : %.3f ms par seconde de son, %d octets alloués%n",
                        elapsed / 1e6 / (blocks * ModuleVoice.MAX_BLOCK / (double) ModuleVoice.RATE_HZ), allocated);
                assertTrue(allocated < 1024, () -> "octets : " + allocated);
            }
        }
    }
}
