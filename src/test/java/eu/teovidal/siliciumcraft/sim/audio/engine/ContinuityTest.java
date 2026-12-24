package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.engine.AudioPatch.Cable;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSamples;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Refaire un montage, ou remplacer une voix, sans que le son le montre. */
class ContinuityTest {

    private static final int BLOCK = ModuleVoice.MAX_BLOCK;
    private static final double GATE_V = 5.0;

    private static AudioModule module(String name) {
        return RackSamples.rackModule(name).module();
    }

    @Test
    @DisplayName("Un montage refait à l'identique en plein milieu donne le même son, à l'échantillon près")
    void aRebuiltPatchCarriesOn() {
        // Le filtre se commande lui-même à travers l'ampli : une boucle, donc un cordon retardé.
        List<Cable> cables = List.of(new Cable(0, 1, JackSignal.AUDIO), new Cable(1, 2, JackSignal.AUDIO),
                new Cable(2, 1, JackSignal.PITCH));
        Supplier<List<ModuleVoice>> voices = () -> List.of(VoiceFactory.create(module("vco")),
                VoiceFactory.create(module("vcf")), VoiceFactory.create(module("vca")));
        double[][] played = new double[2][200 * BLOCK];
        for (int rebuilt = 0; rebuilt < 2; rebuilt++) {
            List<ModuleVoice> same = voices.get();
            AudioPatch patch = new AudioPatch(same, cables);
            assertEquals(1, patch.delayedCables().size());
            patch.setInput(2, JackSignal.CONTROL, 1.0);
            for (int block = 0; block < 200; block++) {
                if (block == 50) {
                    patch.glideInput(0, JackSignal.PITCH, 2.0);
                    patch.glideInput(2, JackSignal.CONTROL, 4.0);
                }
                if (rebuilt == 1 && block % 7 == 3) { // y compris pendant la glissade
                    AudioPatch next = new AudioPatch(same, cables);
                    next.resume(patch);
                    patch = next;
                }
                patch.process(BLOCK);
                patch.copyOutput(2, played[rebuilt], block * BLOCK, BLOCK);
            }
        }
        assertArrayEquals(played[0], played[1]);
        assertTrue(VoiceProbe.peak(played[0], 0) > 1.0);
    }

    private static double[] play(ModuleVoice voice, double inputV, int blocks) {
        double[][] in = {new double[BLOCK]};
        Arrays.fill(in[0], inputV);
        double[] all = new double[blocks * BLOCK];
        double[] out = new double[BLOCK];
        for (int block = 0; block < blocks; block++) {
            voice.process(in, out, BLOCK);
            System.arraycopy(out, 0, all, block * BLOCK, BLOCK);
        }
        return all;
    }

    @Test
    @DisplayName("Une enveloppe et un oscillateur remplacés à n'importe quel instant ne changent rien au son")
    void aReplacedVoiceCarriesOn() {
        for (String name : List.of("adsr", "vco")) {
            double inputV = name.equals("adsr") ? GATE_V : 0.0;
            // Montée, sommet, déclin, maintien ; puis porte fermée.
            for (int before : new int[] {1, 10, 29, 35, 100, 400}) {
                for (boolean released : new boolean[] {false, true}) {
                    ModuleVoice still = VoiceFactory.create(module(name));
                    play(still, inputV, before);
                    ModuleVoice old = VoiceFactory.create(module(name));
                    play(old, inputV, before);
                    double nowV = released ? 0.0 : inputV;
                    play(still, nowV, 20);
                    play(old, nowV, 20);
                    ModuleVoice next = VoiceFactory.create(module(name));
                    next.continueFrom(old);
                    double[] expected = play(still, nowV, 300);
                    double[] actual = play(next, nowV, 300);
                    for (int i = 0; i < expected.length; i++) {
                        assertEquals(expected[i], actual[i], 0.05,
                                name + " remplacé après " + before + " blocs, relâché : " + released + ", à " + i);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Une voix d'un autre genre n'a rien à transmettre")
    void anotherKindIsIgnored() {
        ModuleVoice envelope = VoiceFactory.create(module("adsr"));
        play(envelope, GATE_V, 100);
        ModuleVoice oscillator = VoiceFactory.create(module("vco"));
        oscillator.continueFrom(envelope);
        assertArrayEquals(play(VoiceFactory.create(module("vco")), 0.0, 10), play(oscillator, 0.0, 10));
    }
}
