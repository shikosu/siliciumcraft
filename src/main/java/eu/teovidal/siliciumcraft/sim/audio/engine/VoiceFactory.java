package eu.teovidal.siliciumcraft.sim.audio.engine;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;

/** Construit la voix qui joue un module mesuré par le banc (voir {@code docs/15-AUDIO.md} §7). */
public final class VoiceFactory {

    private VoiceFactory() {
    }

    /** @return une voix neuve. La construction prend quelques millisecondes : elle peut se faire sur un autre fil */
    public static ModuleVoice create(AudioModule module) {
        return switch (module) {
            case AudioModule.Oscillator oscillator -> new OscillatorVoice(oscillator);
            case AudioModule.Filter filter -> new FilterVoice(filter);
            case AudioModule.ControlledAmplifier amplifier -> new AmplifierVoice(amplifier);
            case AudioModule.Envelope envelope -> new EnvelopeVoice(envelope);
            case AudioModule.Percussion percussion -> new PercussionVoice(percussion);
            case AudioModule.Converter converter -> new ConverterVoice(converter);
        };
    }
}
