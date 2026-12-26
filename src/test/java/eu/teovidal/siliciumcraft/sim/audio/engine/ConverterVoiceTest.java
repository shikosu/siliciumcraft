package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.EnvelopeSamples;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class ConverterVoiceTest {

    private static Converter converter(int bits, double settlingS) {
        List<Double> weights = new ArrayList<>();
        for (int bit = 0; bit < bits; bit++) {
            weights.add(5.0 * (1 << bit) / (1 << bits));
        }
        return new Converter(JackSignal.CONTROL, 0.0, weights, 5.0 * ((1 << bits) - 1) / (1 << bits), 0.0, 0.0,
                settlingS, 0.0);
    }

    private static double one(ConverterVoice voice) {
        double[] output = new double[1];
        voice.process(new double[0][], output, 1);
        return output[0];
    }

    @Test
    void everyCodeAddsItsMeasuredBits() {
        for (int bits : new int[] {8, 16}) {
            Converter measured = EnvelopeSamples.converter(bits);
            Converter instant = new Converter(measured.output(), measured.zeroV(), measured.bitV(), measured.fullV(),
                    measured.integralErrorLsb(), measured.differentialErrorLsb(), 0.0, measured.powerW());
            ConverterVoice voice = new ConverterVoice(instant);
            for (int code = 0; code < 1 << bits; code++) {
                double expected = measured.zeroV();
                for (int bit = 0; bit < bits; bit++) {
                    expected += (code >> bit & 1) * measured.bitV().get(bit);
                }
                voice.setCode(code);
                assertEquals(expected, one(voice), 1e-12);
            }
            voice.setCode(3 | 1 << bits | Integer.MIN_VALUE);
            assertEquals(measured.zeroV() + measured.bitV().get(0) + measured.bitV().get(1), one(voice), 1e-12);
            System.out.printf("Convertisseur %d bits : établissement mesuré %.2e s%n", bits, measured.settlingS());
        }
    }

    @Test
    void settlesWithinHalfAStepAtTheSettlingTime() {
        for (int bits : new int[] {8, 16}) {
            double settlingS = 0.01;
            Converter converter = converter(bits, settlingS);
            ConverterVoice voice = new ConverterVoice(converter);
            voice.setCode(-1);
            int samples = 1;
            while (converter.fullV() - one(voice) > converter.stepV() / 2.0) {
                samples++;
            }
            System.out.printf("Convertisseur %d bits : demi-pas en %d échantillons (attendu %.1f)%n", bits, samples,
                    settlingS * ModuleVoice.RATE_HZ);
            assertEquals(settlingS * ModuleVoice.RATE_HZ, samples, 1.0);
        }
    }

    @Test
    void aSettlingShorterThanASampleIsImmediateAndOutputStaysBounded() {
        ConverterVoice voice = new ConverterVoice(converter(8, 1.0e-6));
        voice.setCode(255);
        assertEquals(5.0 * 255 / 256, one(voice), 1e-12);
        ConverterVoice wild = new ConverterVoice(new Converter(JackSignal.CONTROL, Double.NEGATIVE_INFINITY,
                List.of(100.0, Double.POSITIVE_INFINITY, Double.NaN), Double.POSITIVE_INFINITY, Double.NaN,
                Double.NaN, Double.NaN, Double.NaN));
        wild.setCode(3);
        double v = one(wild);
        assertTrue(Double.isFinite(v) && Math.abs(v) <= ModuleVoice.RAIL_V);
    }
}
