package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Accès, pour les tests du moteur rapide, aux oscillateurs dessinés de {@link Modules}. */
public final class OscillatorSamples {

    /** Pas d'un essai, au plus : le VCO n'est pas toujours jugé régulier, on l'écoute alors jusque-là. */
    private static final int MAX_STEPS = 250_000;

    private OscillatorSamples() {
    }

    public static AudioModule.Oscillator vco() {
        return Reports.accepted(AudioModule.Oscillator.class, Modules.vco());
    }

    public static AudioModule.Oscillator relaxation() {
        return Reports.accepted(AudioModule.Oscillator.class, Modules.relaxation());
    }

    public static AudioModule.Oscillator slowWien() {
        return Reports.accepted(AudioModule.Oscillator.class, Modules.wien(3.3, 1.0e-4));
    }

    /** @return la fréquence du {@code Modules.vco()} à une hauteur quelconque, calculée par le solveur, en hertz */
    public static double solverHz(double pitchV) {
        TestBoard board = TestBoard.mount(Modules.vco().design());
        // Comme le banc : on démarre à 0 V, puis on change la hauteur d'un circuit déjà lancé.
        Trial started = run(board, board.powerUp(), 0.0, 0.0);
        Trial.State state = started.state();
        Trial trial = run(board, state.components(), state.outputV(), pitchV);
        return 1.0 / Rhythm.find(trial.output(), trial.timeS() * 0.25).orElseThrow().periodS();
    }

    private static Trial run(TestBoard board, List<Component> from, double outputV, double pitchV) {
        List<Component> components = new ArrayList<>(from);
        board.setInput(components, JackSignal.PITCH, new Waveform.Constant(pitchV));
        Trial trial = new Trial(board, components, outputV, OscillatorBench.TOLERANCE_SCALE);
        RestMonitor rest = new RestMonitor(1.0e-3, 0.0);
        for (int steps = 1; steps <= MAX_STEPS && trial.timeS() < OscillatorBench.MAX_WAIT_S; steps++) {
            trial.step(rest.maxStepS(trial.timeS()));
            rest.isResting(trial.timeS(), trial.components(), trial.output().last()); // fait grandir les pas
            if (steps % 1000 == 0) {
                Optional<Rhythm> rhythm = Rhythm.find(trial.output(), trial.timeS() * 0.25);
                if (rhythm.isPresent() && rhythm.get().steady()) {
                    return trial;
                }
            }
        }
        return trial; // jamais tout à fait régulier : le banc l'accepte aussi
    }
}
