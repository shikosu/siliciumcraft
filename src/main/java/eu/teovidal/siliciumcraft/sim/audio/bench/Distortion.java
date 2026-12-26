package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Complex;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.ListenedSignal;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Harmonic;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Mesure les harmoniques qu'un module ajoute à un sinus au niveau normal d'un synthé. */
final class Distortion {

    /** Crête du sinus d'essai, en volts : le niveau audio normal (décision D125). */
    static final double LEVEL_V = ListenedSignal.LINE_FULL_SCALE_V;
    /** Pas du solveur par période, au moins : la corde s'écarte alors de l'arc de 1,2·10⁻⁴ (−78 dB). */
    private static final double STEPS_PER_PERIOD = 200.0;
    private static final double TOLERANCE_SCALE = 1.0e-2;
    /** Le régime est établi quand deux périodes de suite ont le même fondamental, à cette fraction près. */
    private static final double STEADY_REL = 1.0e-4;
    /** Périodes de la montée du sinus : à Q = 1000, la résonance qu'elle réveille reste sous 10⁻⁴ de l'amplitude. */
    private static final int FADE_PERIODS = 8;
    /** Assez pour un passe-bande de Q = 50, essayé à sa résonance : son amplitude s'établit en Q/π périodes. */
    private static final int MAX_PERIODS = 150;
    /** Reste d'une période qui n'est qu'un arrondi (sans unité). */
    private static final double ROUNDING = 1.0e-9;

    private Distortion() {
    }

    /**
     * Fréquence d'essai d'un filtre : bien dans sa bande passante, pour mesurer la distorsion et non la coupure.
     *
     * @return une fréquence de la bande audible, en hertz
     */
    static double testHz(Kind kind, double cutoffHz) {
        double hz = switch (kind) {
            case LOW_PASS, BAND_STOP -> Math.min(SoundPathBench.GAIN_HZ, cutoffHz / 8.0);
            case HIGH_PASS -> Math.max(SoundPathBench.GAIN_HZ, 2.0 * cutoffHz);
            case BAND_PASS -> cutoffHz;
        };
        return Math.clamp(hz, AudioModule.LOWEST_HZ, AudioModule.HIGHEST_HZ);
    }

    /**
     * @param rest carte au repos
     * @return les {@link AudioModule#MAX_HARMONICS} premiers harmoniques
     */
    static List<Harmonic> harmonics(TestBoard board, Trial.State rest, double hz) {
        List<Component> components = new ArrayList<>(rest.components());
        board.setInput(components, JackSignal.AUDIO, new Waveform.FadedSine(LEVEL_V, hz, FADE_PERIODS / hz));
        Trial trial = new Trial(board, components, rest.outputV(), TOLERANCE_SCALE);
        double periodS = 1.0 / hz;
        double before = Double.NaN;
        double fromS = 0.0;
        for (int period = 1; period <= MAX_PERIODS; period++) {
            double endS = period * periodS;
            while (endS - trial.timeS() > ROUNDING * periodS) {
                trial.step(Math.min(periodS / STEPS_PER_PERIOD, endS - trial.timeS()));
            }
            fromS = trial.timeS() - periodS;
            double fundamental = trial.output().harmonic(1, fromS, periodS).magnitude();
            if (period > FADE_PERIODS + 1 && Math.abs(fundamental - before) <= STEADY_REL * LEVEL_V) {
                break;
            }
            before = fundamental;
        }
        trial.requireEndurance();

        double phase = trial.output().harmonic(1, fromS, periodS).angle();
        double inputPhase = 2.0 * Math.PI * hz * fromS - Math.PI / 2.0; // sin x = cos(x − π/2)
        List<Harmonic> harmonics = new ArrayList<>(AudioModule.MAX_HARMONICS);
        for (int k = 1; k <= AudioModule.MAX_HARMONICS; k++) {
            Complex harmonic = trial.output().harmonic(k, fromS, periodS);
            double angle = k == 1 ? phase - inputPhase : harmonic.angle() - k * phase;
            harmonics.add(new Harmonic(harmonic.magnitude() / LEVEL_V, Harmonic.wrapped(angle)));
        }
        return harmonics;
    }
}
