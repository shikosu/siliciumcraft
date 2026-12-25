package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.progression.AudioSamples;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Un petit synthé aux mesures calculées par formule. Chaque module a un potentiomètre, dessiné à mi-course ; le banc
 * des tests, {@link #measure}, lit le nom du schéma et cette position. Les sons sont purs : un craquement s'y voit.
 */
public final class RackSamples {

    public static final int VCO = 0;
    public static final int VCF = 1;
    public static final int VCA = 2;
    public static final int ADSR = 3;
    public static final int LFO = 4;
    public static final int SECOND_VCO = 5;

    private static final double MIDDLE_C_HZ = 261.63;
    private static final double DRAWN = 0.5;
    /** Au-delà, le banc des tests refuse le module. */
    static final double REFUSED_POSITION = 0.95;
    /** À cette position, l'oscillateur des tests ne donne plus qu'une note. */
    static final double STUCK_POSITION = 0.9;

    /** Étage d'entrée d'un OTA : il déforme, donc passe par 192 kHz. */
    private static final DoubleUnaryOperator SATURATION = volts -> 8.0 * Math.tanh(volts / 8.0);

    private RackSamples() {
    }

    private static List<Double> wave(double volts) {
        return IntStream.range(0, AudioModule.WAVE_SAMPLES)
                .mapToObj(i -> volts * Math.sin(2.0 * Math.PI * (i + 0.5) / AudioModule.WAVE_SAMPLES)).toList();
    }

    private static Oscillator oscillator(double hz, double position) {
        List<Oscillator.Note> notes = new ArrayList<>();
        for (int pitchV = -5; pitchV <= 5; pitchV++) {
            notes.add(new Oscillator.Note(pitchV, hz * Math.pow(2.0, pitchV + position - DRAWN), 5.0, 0.0));
        }
        return new Oscillator(position >= STUCK_POSITION ? List.of(notes.get(5)) : notes, wave(5.0), 0.1);
    }

    private static Envelope envelope(double position) {
        double sustainV = 5.0 * position;
        List<Envelope.Point> closed = List.of(new Envelope.Point(0.0, sustainV), new Envelope.Point(0.1, 0.0));
        return new Envelope(0.0, 5.0, sustainV, 0.02, 0.1, 0.1, List.of(new Envelope.Point(0.0, 0.0),
                new Envelope.Point(0.02, 5.0), new Envelope.Point(0.12, sustainV)), closed,
                List.of(new Envelope.Point(0.0, 5.0), new Envelope.Point(0.15, 0.0)), 0.1);
    }

    /** Grosse caisse à 60 Hz ; le potentiomètre règle le niveau, l'accent le double. */
    private static AudioModule.Percussion kick(double position) {
        return new AudioModule.Percussion(List.of(JackSignal.CONTROL), 0.0, List.of(
                AudioSamples.hit(0.0, 0.0, 4.0 * position, 60.0), AudioSamples.hit(5.0, 0.0, 8.0 * position, 60.0)),
                0.1);
    }

    private static AudioModule lowPass(double position, DoubleUnaryOperator stage) {
        double[] commandsV = {-5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5};
        return MeasuredFilters.formula(AudioModule.Filter.Kind.LOW_PASS, Optional.of(JackSignal.PITCH), commandsV,
                (commandV, hz) -> MeasuredFilters.lowPass(hz, 1.0e3 * Math.pow(2.0, commandV + position - DRAWN), 1.0),
                stage);
    }

    static AudioModule module(String name, double position) {
        List<Double> flat = Collections.nCopies(AudioModule.RESPONSE_POINTS, 1.0);
        return switch (name) {
            case "vco" -> oscillator(MIDDLE_C_HZ, position);
            case "lfo" -> oscillator(0.02 * MIDDLE_C_HZ, position);
            case "vcf" -> lowPass(position, volts -> volts);
            case "saturating vcf" -> lowPass(position, SATURATION);
            case "vca" -> new ControlledAmplifier(ControlledAmplifier.Law.LINEAR,
                    List.of(new ControlledAmplifier.Point(0.0, 0.0, 0.0),
                            new ControlledAmplifier.Point(5.0, 2.0 * position, 0.0)), flat, 0.0,
                    List.of(new AudioModule.Harmonic(2.0 * position, 0.0)), 0.1);
            case "saturating vca" -> new ControlledAmplifier(ControlledAmplifier.Law.EXPONENTIAL,
                    List.of(new ControlledAmplifier.Point(0.0, 1.0e-4, 0.0),
                            new ControlledAmplifier.Point(5.0, 2.0 * position, 0.01)), flat, 1.0e-4,
                    MeasuredFilters.harmonics(SATURATION, hz -> MeasuredFilters.lowPass(0.0, 1.0, 1.0), 1.0e3), 0.1);
            case "adsr" -> envelope(position);
            case "kick" -> kick(position);
            default -> throw new IllegalArgumentException(name);
        };
    }

    static Part pot(double position) {
        return new Part("potentiometer", 0, 0, Orientation.R0, "RV1", Map.of("position", position));
    }

    public static RackModule rackModule(String name) {
        return new RackModule(module(name, DRAWN),
                new SchematicDesign(name, "AUDIO", List.of(pot(DRAWN)), List.of(), List.of()));
    }

    /** Le banc des tests. */
    static AudioReport measure(SchematicDesign design) {
        double position = design.parts().getFirst().value(ComponentCatalog.POSITION);
        return position > REFUSED_POSITION
                ? new AudioReport.Rejected(AudioReport.Reason.TOO_QUIET, List.of("0.01", "0.1"))
                : new AudioReport.Accepted(module(design.name(), position), 1);
    }

    /** Applique des gestes, comme le serveur. */
    public static RackState after(RackState state, RackEdit... edits) {
        for (RackEdit edit : edits) {
            state = state.edit(edit).orElseThrow(() -> new AssertionError("refusé : " + edit));
        }
        return state;
    }

    /** Six modules posés, sans aucun cordon. */
    public static RackState modules() {
        RackState state = RackState.empty();
        List<String> names = List.of("vco", "vcf", "vca", "adsr", "lfo", "vco");
        for (int slot = 0; slot < names.size(); slot++) {
            state = state.withModule(slot, Optional.of(rackModule(names.get(slot))));
        }
        return state;
    }

    /** VCO, VCF, VCA, sortie ; l'enveloppe ouvre l'ampli, la porte est ouverte, le volume au maximum. */
    public static RackState synth() {
        return after(modules(), new RackEdit.Plug(VCO, VCF, JackSignal.AUDIO),
                new RackEdit.Plug(VCF, VCA, JackSignal.AUDIO), new RackEdit.Plug(ADSR, VCA, JackSignal.CONTROL),
                new RackEdit.SetLevel(VCF, JackSignal.PITCH, 1.0),
                new RackEdit.SetLevel(ADSR, JackSignal.GATE, RackState.GATE_OPEN_V), new RackEdit.PlugOutput(VCA),
                new RackEdit.SetVolume(1.0));
    }
}
