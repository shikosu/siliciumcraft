package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Oscillateur rapide : rejoue les notes et la période mesurées par le banc, sans repliement audible (voir
 * {@code docs/15-AUDIO.md} §7). La hauteur est lue à chaque échantillon : elle se module à fréquence audio.
 *
 * <p>La sortie vaut moyenne(V) + forme(phase) · amplitude(V) / amplitude de la note de référence.
 */
public final class OscillatorVoice implements ModuleVoice {

    private final List<JackSignal> inputs;
    private final PitchCurve curve;
    private final WaveTables tables;
    /** Réglages de l'échantillon en cours : un seul objet, pour ne rien allouer dans {@link #process}. */
    private final PitchCurve.Reading reading = new PitchCurve.Reading();
    /** Phase de la période, de 0 (compris) à 1 (exclu). */
    private double phase;

    public OscillatorVoice(AudioModule.Oscillator module) {
        inputs = module.notes().size() > 1 ? List.of(JackSignal.PITCH) : List.of();
        curve = new PitchCurve(module);
        tables = new WaveTables(module.wave());
        curve.read(0.0, reading); // sans entrée de hauteur, ces réglages ne changent plus
    }

    @Override
    public List<JackSignal> inputs() {
        return inputs;
    }

    @Override
    public void continueFrom(ModuleVoice before) {
        if (before instanceof OscillatorVoice old) {
            phase = old.phase;
        }
    }

    @Override
    public void process(double[][] in, double[] output, int count) {
        double[] pitch = inputs.isEmpty() ? null : in[0];
        for (int i = 0; i < count; i++) {
            if (pitch != null) {
                double pitchV = pitch[i];
                curve.read(Double.isFinite(pitchV) ? pitchV : 0.0, reading);
            }
            double volts = reading.meanV + reading.gain * tables.sample(phase, reading.increment, reading.level);
            output[i] = Double.isFinite(volts) ? Math.max(-RAIL_V, Math.min(RAIL_V, volts)) : 0.0;
            phase += reading.increment; // au plus 0,5 : un seul tour à retirer
            if (!(phase < 1.0)) {
                phase = phase >= 1.0 ? phase - 1.0 : 0.0; // dernier recours : une phase NaN le resterait pour toujours
            }
        }
    }
}
