package eu.teovidal.siliciumcraft.progression;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Un module de chaque sorte, aux valeurs inventées, sans passer par le banc. */
public final class AudioSamples {

    private AudioSamples() {
    }

    public static List<AudioModule> modules() {
        List<Double> gains = IntStream.range(0, AudioModule.RESPONSE_POINTS)
                .mapToObj(i -> 1.0 / (1.0 + AudioModule.responseHz(i) / 1.0e3)).toList();
        List<AudioModule.Harmonic> harmonics = List.of(new AudioModule.Harmonic(1.0, 0.1),
                new AudioModule.Harmonic(0.01, -1.0 / 3.0), new AudioModule.Harmonic(1.0 / 3.0, Math.PI));
        return List.of(
                new AudioModule.Oscillator(List.of(new AudioModule.Oscillator.Note(-1.0, 220.1, 5.0, 0.1),
                        new AudioModule.Oscillator.Note(0.0, 440.0, 5.0, -0.02),
                        new AudioModule.Oscillator.Note(1.0, 870.0, 4.9, 0.0)),
                        IntStream.range(0, AudioModule.WAVE_SAMPLES).mapToObj(i -> Math.sin(i / 40.0)).toList(), 0.05),
                new AudioModule.Filter(AudioModule.Filter.Kind.LOW_PASS, Optional.of(JackSignal.CONTROL),
                        List.of(new AudioModule.Filter.Point(0.0, 5.0, 1.0, 1.0, 6.0, gains),
                                new AudioModule.Filter.Point(5.0, 1.0e3, 1.0, 1.4, 6.02, gains)), harmonics, 0.02),
                new AudioModule.ControlledAmplifier(AudioModule.ControlledAmplifier.Law.EXPONENTIAL,
                        List.of(new AudioModule.ControlledAmplifier.Point(0.0, 0.0, 0.0),
                                new AudioModule.ControlledAmplifier.Point(5.0, 2.0, 0.3)), gains, 0.0, harmonics, 0.1),
                new AudioModule.Envelope(0.0, 4.5, 3.0, 0.002, 0.1, 0.5,
                        List.of(new AudioModule.Envelope.Point(0.0, 0.0), new AudioModule.Envelope.Point(0.002, 4.5),
                                new AudioModule.Envelope.Point(30.0, 3.0)),
                        List.of(new AudioModule.Envelope.Point(0.0, 3.0), new AudioModule.Envelope.Point(2.0, 0.0)),
                        List.of(new AudioModule.Envelope.Point(0.0, 4.5), new AudioModule.Envelope.Point(2.5, 0.0)),
                        0.001),
                new AudioModule.Converter(JackSignal.PITCH, 0.0, Collections.nCopies(AudioModule.MAX_BITS, 0.001),
                        0.016, 3.0, 0.5, 1.0e-6, 0.01),
                new AudioModule.Percussion(List.of(JackSignal.PITCH, JackSignal.CONTROL), -0.02,
                        List.of(hit(0.0, 0.0, 0.5, 60.0), hit(0.0, 5.0, 0.5, 120.0), hit(5.0, 0.0, 4.0, 60.0),
                                hit(5.0, 5.0, 4.0, 120.0)), 0.13));
    }

    /**
     * Coup d'une note fixe, dix points par période : v = crête · sin(2π·f·t) · e^(−8·t).
     *
     * @param accentV commande, en volts
     * @param pitchV  hauteur, en volts
     * @param peakV   amplitude au départ, en volts
     */
    public static AudioModule.Percussion.Hit hit(double accentV, double pitchV, double peakV, double hz) {
        double dampingPerS = 8.0;
        return new AudioModule.Percussion.Hit(accentV, pitchV, IntStream.rangeClosed(0, 100)
                .mapToObj(i -> i / (10.0 * hz)).map(timeS -> new AudioModule.Percussion.Point(timeS,
                        peakV * Math.sin(2.0 * Math.PI * hz * timeS) * Math.exp(-dampingPerS * timeS))).toList(),
                new AudioModule.Percussion.Tail(hz, dampingPerS));
    }
}
