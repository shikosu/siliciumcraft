package eu.teovidal.siliciumcraft.client.canvas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Hit;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Point;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Tail;

class AudioPlotsTest {

    private static List<AudioPlots.Plot> plots(AudioModule module) {
        return AudioPlots.of(module, (value, unit) -> SiValue.format(value) + unit);
    }

    @Test
    void everyPointFitsInItsAxes() {
        for (AudioModule module : AudioSamples.modules()) {
            for (AudioPlots.Plot plot : plots(module)) {
                assertTrue(plot.y().ticks().size() >= 2 && plot.y().ticks().size() <= 6, plot::toString);
                plot.series().forEach(series -> series.xy().forEach(point -> {
                    assertTrue(point[0] >= plot.x().min() && point[0] <= plot.x().max(), plot.titleKey());
                    double margin = AudioPlots.TICK_MARGIN * (plot.y().ticks().get(1).value() - plot.y().min());
                    assertTrue(point[1] >= plot.y().min() - margin && point[1] <= plot.y().max() + margin,
                            plot.titleKey());
                }));
            }
        }
    }

    private static AudioPlots.Axis axis(double... values) {
        return AudioPlots.axis(Arrays.stream(values).boxed().toList(), 0.0, (value, unit) -> SiValue.format(value));
    }

    @Test
    void theAxisIgnoresAnInvisibleOverflow() {
        assertEquals(0.0, axis(-1.2e-4, 5.0).min());
        assertEquals(-2.0, axis(-0.5, 5.0).min());
    }

    /** Un signal constant, même très grand, garde un axe lisible. */
    @Test
    void theAxisOfAConstantHasAFewTicks() {
        for (double value : new double[] {0.0, 5.0, -1.0e9, 1.0e9}) {
            AudioPlots.Axis axis = axis(value, value);
            assertTrue(axis.ticks().size() >= 2 && axis.ticks().size() <= 6, axis::toString);
            assertTrue(axis.min() < value && value < axis.max(), axis::toString);
        }
    }

    @Test
    void oneCurvePerCommandAndAnEnvelopeInTwoPhases() {
        List<AudioModule> modules = AudioSamples.modules();
        assertEquals(2, plots(modules.get(0)).size()); // une période, et la justesse
        assertEquals(2, plots(modules.get(1)).getFirst().series().size());
        List<AudioPlots.Plot> envelope = plots(modules.get(3));
        assertEquals(2, envelope.size());
        // La traîne de 30 s est coupée : l'attaque et le déclin restent visibles.
        assertEquals(1.6 * 0.102, envelope.getFirst().x().max(), 1.0e-9);
        // Porte fermée au maintien (3 V) ou au sommet (4,5 V) : deux courbes, une légende.
        AudioPlots.Plot closed = envelope.getLast();
        assertEquals(2, closed.series().size());
        assertEquals(List.of("3V", "4.5V"), List.of(closed.lowLabel(), closed.highLabel()));
    }

    @Test
    void anEnvelopeWithoutDecayHasOneRelease() {
        AudioModule.Envelope both = (AudioModule.Envelope) AudioSamples.modules().get(3);
        AudioModule.Envelope same = new AudioModule.Envelope(both.restV(), both.peakV(), both.sustainV(),
                both.attackS(), both.decayS(), both.releaseS(), both.opened(), both.closed(), both.closed(),
                both.powerW());
        AudioPlots.Plot closed = plots(same).getLast();
        assertEquals(1, closed.series().size());
        assertTrue(closed.lowLabel().isEmpty());
    }

    /** Le début du coup, puis la note au fil du temps, une courbe par hauteur. */
    @Test
    void aPercussionShowsItsHitAndItsNote() {
        List<AudioPlots.Plot> plots = plots(AudioSamples.modules().get(5));
        assertEquals(2, plots.size());
        assertEquals(8.0 / 60.0, plots.getFirst().x().max(), 1.0e-3); // huit cycles à 60 Hz
        AudioPlots.Plot notes = plots.getLast();
        assertEquals(List.of("0V", "5V"), List.of(notes.lowLabel(), notes.highLabel()));
        assertEquals(60.0, notes.series().getFirst().xy().getFirst()[1], 0.5);
        assertEquals(120.0, notes.series().getLast().xy().getFirst()[1], 1.0);
    }

    /** Une fiche falsifiée peut sonner des heures à 20 kHz : le tracé reste court. */
    @Test
    void anEndlessPercussionStaysCheapToDraw() {
        List<Point> points = IntStream.rangeClosed(0, 40)
                .mapToObj(i -> new Point(i * 1.0e-5, Math.sin(2.0 * Math.PI * i / 5.0))).toList();
        Hit hit = new Hit(0.0, 0.0, points, new Tail(AudioModule.HIGHEST_HZ, Tail.MIN_DAMPING_PER_S));
        for (AudioPlots.Plot plot : plots(new Percussion(List.of(), 0.0, List.of(hit), 0.0))) {
            int drawn = plot.series().stream().mapToInt(series -> series.xy().size()).sum();
            assertTrue(drawn < 2000, plot.titleKey() + " : " + drawn + " points");
        }
    }
}
