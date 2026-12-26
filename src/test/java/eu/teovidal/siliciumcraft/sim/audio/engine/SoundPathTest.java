package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Harmonic;

class SoundPathTest {

    private static final int BLOCKS = 300;

    /** Un filtre qui laisse tout passer. */
    private static final Waveshaper.Behind NOTHING = new Waveshaper.Behind() {
        @Override
        public double gain(int rank) {
            return 1.0;
        }

        @Override
        public double phase(int rank) {
            return 0.0;
        }
    };

    private static Waveshaper shaper(boolean distorting) {
        return Waveshaper.of(distorting ? List.of(new Harmonic(1.0, 0.0), new Harmonic(0.0, 0.0), new Harmonic(0.03, 0.0))
                : List.of(new Harmonic(1.0, 0.0)), 1.0, NOTHING);
    }

    /** @return ce qui entre dans le module, à 96 kHz */
    private static double[] entering(SoundPath path, IntToDoubleFunction volts) {
        double[] all = new double[2 * BLOCKS * ModuleVoice.MAX_BLOCK];
        double[] block = new double[ModuleVoice.MAX_BLOCK];
        for (int b = 0; b < BLOCKS; b++) {
            for (int i = 0; i < block.length; i++) {
                block[i] = volts.applyAsDouble(b * block.length + i);
            }
            System.arraycopy(path.enter(block, block.length), 0, all, 2 * b * block.length, 2 * block.length);
        }
        return all;
    }

    /** Un échantillon à 96 kHz d'écart suffirait à décaler l'enveloppe d'un son aigu. */
    @Test
    void theFollowerArrivesWithTheSound() {
        IntToDoubleFunction small = i -> 1.0e-3 * Math.sin(i * 0.9) + (i % 500 == 0 ? 2.0e-3 : 0.0);
        for (boolean distorting : new boolean[] {true, false}) {
            SoundPath path = new SoundPath(shaper(distorting));
            double[] followed = entering(path.follower(), small);
            double[] sound = entering(path, small); // assez faible pour que l'étage ne déforme pas
            for (int i = 0; i < sound.length; i++) {
                assertEquals(sound[i], followed[i], 1.0e-6, "échantillon " + i);
            }
        }
    }

    /**
     * Un module qui sort des rails est arrondi à 96 kHz, avant de redescendre. Écrêté à 48 kHz, un sinus de 15 kHz
     * replierait son rang 3 à 3 kHz.
     */
    @Test
    void theOutputIsRoundedBeforeItComesDown() {
        SoundPath path = new SoundPath(shaper(false));
        double[] output = new double[BLOCKS * ModuleVoice.MAX_BLOCK];
        double[] block = new double[ModuleVoice.MAX_BLOCK];
        for (int b = 0; b < BLOCKS; b++) {
            for (int i = 0; i < block.length; i++) {
                block[i] = VoiceProbe.sine(15_000.0, 10.0).applyAsDouble(b * block.length + i);
            }
            double[] signal = path.enter(block, block.length);
            for (int i = 0; i < 2 * block.length; i++) {
                signal[i] *= 1.4;
            }
            path.leave(block, block.length);
            System.arraycopy(block, 0, output, b * block.length, block.length);
        }
        assertTrue(VoiceProbe.peak(output, 0) <= ModuleVoice.RAIL_V);
        int settled = output.length / 2;
        double folded = VoiceProbe.decibels(
                VoiceProbe.line(output, settled, 3_000.0) / VoiceProbe.line(output, settled, 15_000.0));
        System.out.printf("sinus de 15 kHz à ±14 V : repliement de %.1f dB à 3 kHz%n", folded);
        assertTrue(folded < -35.0, folded + " dB"); // −25 dB sans l'arrondi
    }
}
