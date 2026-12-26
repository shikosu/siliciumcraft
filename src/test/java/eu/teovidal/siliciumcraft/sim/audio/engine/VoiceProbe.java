package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.function.IntToDoubleFunction;

/** Fait jouer un module dans les tests, et mesure ce qui en sort. */
final class VoiceProbe {

    static final double RATE_HZ = ModuleVoice.RATE_HZ;
    /** Impulsion d'une réponse à petit niveau, en volts : celle de l'échelon du banc. */
    private static final double SMALL_V = 1.0e-2;
    /** Durée d'une réponse impulsionnelle, en échantillons : assez pour une liaison à 1 Hz ou un Q de 50 à 20 Hz. */
    private static final int RESPONSE_SAMPLES = 96_000;

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private VoiceProbe() {
    }

    /** @return le temps de calcul de ce fil : une machine occupée par autre chose ne le change pas, en nanosecondes */
    static long cpuNs() {
        return THREADS.getCurrentThreadCpuTime();
    }

    static double decibels(double ratio) {
        return 20.0 * Math.log10(Math.max(1.0e-15, ratio));
    }

    /** @return la sortie, le module recevant le son et la commande donnés, un par échantillon */
    static double[] play(ModuleVoice voice, IntToDoubleFunction audio, IntToDoubleFunction command, int samples) {
        double[][] inputs = new double[voice.inputs().size()][ModuleVoice.MAX_BLOCK];
        double[] block = new double[ModuleVoice.MAX_BLOCK];
        double[] output = new double[samples];
        for (int from = 0; from < samples; from += ModuleVoice.MAX_BLOCK) {
            int count = Math.min(ModuleVoice.MAX_BLOCK, samples - from);
            for (int i = 0; i < count; i++) {
                inputs[0][i] = audio.applyAsDouble(from + i);
                if (inputs.length > 1) {
                    inputs[1][i] = command.applyAsDouble(from + i);
                }
            }
            voice.process(inputs, block, count);
            System.arraycopy(block, 0, output, from, count);
        }
        return output;
    }

    static IntToDoubleFunction sine(double hz, double volts) {
        return i -> volts * Math.sin(2.0 * Math.PI * hz * i / RATE_HZ);
    }

    /** @return la réponse à une petite impulsion, divisée par sa hauteur */
    static double[] impulseResponse(ModuleVoice voice, double commandV) {
        double[] response = play(voice, i -> i == 0 ? SMALL_V : 0.0, i -> commandV, RESPONSE_SAMPLES);
        for (int i = 0; i < response.length; i++) {
            response[i] /= SMALL_V;
        }
        return response;
    }

    /**
     * Transformée de Fourier de la réponse impulsionnelle, calculée sur ses variations : un filtre presque fermé, qui
     * met des minutes à se vider, ne gêne pas.
     *
     * @return le gain à cette fréquence
     */
    static double gain(double[] impulseResponse, double hz) {
        double turn = 2.0 * Math.PI * hz / RATE_HZ;
        double re = 0.0;
        double im = 0.0;
        double before = 0.0;
        for (int i = 0; i < impulseResponse.length; i++) {
            re += (impulseResponse[i] - before) * Math.cos(turn * i);
            im += (impulseResponse[i] - before) * Math.sin(turn * i);
            before = impulseResponse[i];
        }
        return Math.hypot(re, im) / (2.0 * Math.sin(turn / 2.0));
    }

    /**
     * Amplitude d'une raie d'un signal, sous une fenêtre de Blackman-Harris : une raie voisine n'y laisse que −92 dB,
     * à condition d'être à 4 / durée au moins.
     *
     * @param from premier échantillon lu, une fois le régime établi
     */
    static double line(double[] signal, int from, double hz) {
        double[] sums = spectrum(signal, from, hz);
        return 2.0 * Math.hypot(sums[0], sums[1]) / sums[2];
    }

    /** @return la phase de la même raie, en radians ; seule la différence entre deux signaux de même durée a un sens */
    static double phase(double[] signal, int from, double hz) {
        double[] sums = spectrum(signal, from, hz);
        return Math.atan2(-sums[1], sums[0]);
    }

    /** @return les sommes en cosinus et en sinus, puis le poids de la fenêtre */
    private static double[] spectrum(double[] signal, int from, double hz) {
        double turn = 2.0 * Math.PI * hz / RATE_HZ;
        int size = signal.length - from;
        double re = 0.0;
        double im = 0.0;
        double total = 0.0;
        for (int i = 0; i < size; i++) {
            double angle = 2.0 * Math.PI * (i + 0.5) / size;
            double window = 0.35875 - 0.48829 * Math.cos(angle) + 0.14128 * Math.cos(2.0 * angle)
                    - 0.01168 * Math.cos(3.0 * angle);
            re += window * signal[from + i] * Math.cos(turn * i);
            im += window * signal[from + i] * Math.sin(turn * i);
            total += window;
        }
        return new double[] {re, im, total};
    }

    static double peak(double[] signal, int from) {
        double peak = 0.0;
        for (int i = from; i < signal.length; i++) {
            peak = Math.max(peak, Math.abs(signal[i]));
        }
        return peak;
    }
}
