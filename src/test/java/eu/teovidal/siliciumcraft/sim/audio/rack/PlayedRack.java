package eu.teovidal.siliciumcraft.sim.audio.rack;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Un rack joué dans un test, sans attendre le temps réel ; il garde tout ce qui est sorti. */
final class PlayedRack implements AutoCloseable {

    private static final long PATIENCE_NS = TimeUnit.SECONDS.toNanos(30);

    final ModuleWorkshop workshop;
    final RackPlayer player;
    private final short[] samples = new short[120 * ModuleVoice.RATE_HZ];
    private int size;

    PlayedRack(RackState state) {
        this(state, RackSamples::measure);
    }

    PlayedRack(RackState state, Function<SchematicDesign, AudioReport> bench) {
        workshop = new ModuleWorkshop(bench);
        player = new RackPlayer(workshop);
        player.update(state, true);
        settle();
    }

    /** Attend que toutes les voix demandées soient prêtes. */
    PlayedRack settle() {
        long start = System.nanoTime();
        while (player.status().slots().stream().anyMatch(SlotStatus::measuring)) {
            assertTrue(System.nanoTime() - start < PATIENCE_NS, "voix jamais prête");
            LockSupport.parkNanos(100_000);
        }
        return this;
    }

    PlayedRack show(RackState state) {
        player.update(state, true);
        return settle();
    }

    PlayedRack play(double seconds) {
        int blocks = (int) Math.round(seconds * ModuleVoice.RATE_HZ / RackPlayer.BLOCK);
        short[] block = new short[RackPlayer.BLOCK];
        for (int i = 0; i < blocks; i++) {
            player.render(block, block.length);
            System.arraycopy(block, 0, samples, size, block.length);
            size += block.length;
        }
        return this;
    }

    int size() {
        return size;
    }

    /** @return la sortie, en volts à volume maximal */
    double[] volts() {
        double[] volts = new double[size];
        for (int i = 0; i < size; i++) {
            volts[i] = samples[i] * 10.0 / Short.MAX_VALUE;
        }
        return volts;
    }

    @Override
    public void close() {
        player.close();
        workshop.close();
    }

    // ---- Mesures ---------------------------------------------------------------------------------------------

    /** Passe-haut du quatrième ordre à 6 kHz : d'un son grave, il ne laisse que les craquements. */
    static double[] clicks(double[] signal) {
        double[] out = signal.clone();
        for (double q : new double[] {0.5412, 1.3066}) { // Butterworth, en deux cellules
            double g = Math.tan(Math.PI * 6.0e3 / ModuleVoice.RATE_HZ);
            double k = 1.0 / q;
            double a = 1.0 / (1.0 + g * (g + k));
            double s1 = 0.0;
            double s2 = 0.0;
            for (int i = 0; i < out.length; i++) {
                double high = (out[i] - (g + k) * s1 - s2) * a;
                double band = g * high + s1;
                double low = g * band + s2;
                s1 = g * high + band;
                s2 = g * band + low;
                out[i] = high;
            }
        }
        return out;
    }

    static double peak(double[] signal, int from, int to) {
        double peak = 0.0;
        for (int i = from; i < to; i++) {
            peak = Math.max(peak, Math.abs(signal[i]));
        }
        return peak;
    }

    /** @return le plus grand écart entre deux échantillons qui se suivent */
    static double steepest(double[] signal, int from, int to) {
        double step = 0.0;
        for (int i = Math.max(1, from); i < to; i++) {
            step = Math.max(step, Math.abs(signal[i] - signal[i - 1]));
        }
        return step;
    }
}
