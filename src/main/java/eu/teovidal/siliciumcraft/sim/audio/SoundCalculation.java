package eu.teovidal.siliciumcraft.sim.audio;

import java.util.List;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver.StepResult;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.ListeningResult.Ending;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;

/**
 * Calcule quelques secondes d'un circuit avec le solveur des cartes, puis en fait un son. Ce n'est pas du temps
 * réel : un oscillateur à deux AOP demande environ 2 s de calcul par seconde de son.
 *
 * <p>Le calcul part de t = 0, circuit sous tension : le démarrage d'un oscillateur s'entend.
 */
final class SoundCalculation {

    /** Durée calculée, en secondes simulées. */
    static final double DURATION_S = 3.0;
    /** Temps de calcul maximal, en secondes réelles : au-delà, on joue ce qui est prêt. */
    static final double TIME_LIMIT_S = 20.0;
    /**
     * Nombre maximal de pas. Au moins 5 µs par pas : le temps s'épuise avant. Ce plafond-ci ne dépend pas de
     * l'horloge.
     */
    static final int MAX_STEPS = 4_000_000;

    /** Pas le plus long, en secondes : un échantillon du son rendu. */
    private static final double MAX_STEP_S = 1.0 / Resampler.RATE_HZ;
    /*
     * Le solveur règle son pas sur les condensateurs et les bobines. Sans eux, rien ne lui signale ce que font les
     * générateurs : c'est ce calcul qui y veille.
     */
    /** Pas par période d'un sinus, au moins. */
    private static final double MIN_STEPS_PER_PERIOD = 8.0;
    /** Pas le plus court que ce réglage peut imposer, en secondes : une case du rééchantillonnage. */
    private static final double MIN_IMPOSED_STEP_S = MAX_STEP_S / 4.0;
    /**
     * Un pas s'arrête sur chaque coin d'un signal d'impulsions : un front placé au hasard dans un pas ajouterait des
     * notes parasites, à −30 dB. Au-delà de l'audible, on ne suit plus les coins : ils seraient trop nombreux.
     */
    private static final double MIN_FOLLOWED_PERIOD_S = 1.0 / 2.0e4;
    /**
     * Un coin plus proche que cela est considéré comme atteint, en secondes : ce n'est qu'un arrondi. Un front plus
     * court que cela est donc étalé sur le pas suivant, toujours de la même façon.
     */
    private static final double CORNER_MARGIN_S = 1.0e-11;
    /** Reste de durée qui n'est qu'un arrondi, en secondes. */
    private static final double END_MARGIN_S = 1.0e-9;
    private static final double NS_PER_S = 1.0e9;

    private final ExtractedCircuit circuit;
    private final ListenedSignal signal;
    private final double durationS;
    private final double timeLimitS;
    private final int maxSteps;
    private final LongSupplier clockNs;
    /** Signaux d'impulsions dont on suit les coins. */
    private final List<Waveform.Pulse> pulses;
    /** {@code volatile} : écrit par le fil de calcul, lu par celui de l'écran. */
    private volatile double progress;

    SoundCalculation(ExtractedCircuit circuit, ListenedSignal signal) {
        this(circuit, signal, DURATION_S, TIME_LIMIT_S, MAX_STEPS, System::nanoTime);
    }

    /** @param clockNs horloge, en nanosecondes : les tests donnent la leur */
    SoundCalculation(ExtractedCircuit circuit, ListenedSignal signal, double durationS, double timeLimitS,
                     int maxSteps, LongSupplier clockNs) {
        this.circuit = circuit;
        this.signal = signal;
        this.durationS = durationS;
        this.timeLimitS = timeLimitS;
        this.maxSteps = maxSteps;
        this.clockNs = clockNs;
        this.pulses = waveforms().filter(Waveform.Pulse.class::isInstance).map(Waveform.Pulse.class::cast)
                .filter(pulse -> pulse.periodS() >= MIN_FOLLOWED_PERIOD_S).toList();
    }

    private Stream<Waveform> waveforms() {
        return circuit.circuit().components().stream().filter(VoltageSource.class::isInstance)
                .map(component -> ((VoltageSource) component).waveform());
    }

    /** @return l'avancement, de 0 à 1 : 1 est atteint à la fin de la durée ou du temps de calcul permis */
    double progress() {
        return progress;
    }

    /**
     * Fait tout le calcul.
     *
     * @throws InterruptedException si le fil est interrompu : l'écoute est annulée
     */
    ListeningResult run() throws InterruptedException {
        AdaptiveSolver solver = new AdaptiveSolver(circuit.circuit().nodeCount(), circuit.circuit().components(),
                maxStepS());
        // Les fenêtres du moniteur ne servent qu'à prolonger une charge, ce qu'on ne fait pas : ici, le temps
        // simulé est le vrai temps du circuit.
        StressMonitor stress = new StressMonitor(circuit.ratings(), durationS);
        Resampler curve = new Resampler(durationS);
        StepResult step = new StepResult();
        long startNs = clockNs.getAsLong();
        Ending ending = new Ending.Complete();
        for (int steps = 0; durationS - solver.timeS() > END_MARGIN_S; steps++) {
            if (Thread.interrupted()) {
                throw new InterruptedException();
            }
            double elapsedS = (clockNs.getAsLong() - startNs) / NS_PER_S;
            progress = Math.min(1.0, Math.max(solver.timeS() / durationS, elapsedS / timeLimitS));
            if (elapsedS >= timeLimitS || steps >= maxSteps) {
                ending = new Ending.TooSlow();
                break;
            }
            try {
                double stepS = solver.step(
                        Math.min(durationS - solver.timeS(), untilCornerS(solver.timeS())), step);
                stress.record(solver.components(), step.middle(), stepS * StepResult.MIDDLE_WEIGHT);
                stress.record(solver.components(), step.solution(), stepS * StepResult.END_WEIGHT);
            } catch (SingularMatrixException failure) {
                ending = new Ending.Failed(circuit.explain(failure));
                break;
            } catch (NonConvergenceException failure) {
                ending = new Ending.Failed(circuit.explain(failure));
                break;
            }
            curve.add(solver.timeS(), signal.read(step.solution()));
            if (stress.destroyed().isPresent()) {
                ending = new Ending.Burnt(circuit.origins().get(stress.destroyed().getAsInt()));
                break;
            }
        }
        progress = 1.0;
        return ListeningResult.of(curve.samples(), curve.peak(), signal, ending);
    }

    /** @return le pas maximal du solveur, en secondes : plus court si un sinus est rapide */
    private double maxStepS() {
        double shortestPeriodS = waveforms().filter(Waveform.Sine.class::isInstance)
                .mapToDouble(waveform -> 1.0 / ((Waveform.Sine) waveform).frequencyHz())
                .min().orElse(Double.POSITIVE_INFINITY);
        return Math.clamp(shortestPeriodS / MIN_STEPS_PER_PERIOD, MIN_IMPOSED_STEP_S, MAX_STEP_S);
    }

    /** @return la durée avant le prochain coin d'un signal d'impulsions, en secondes ; infinie sans impulsions */
    private double untilCornerS(double timeS) {
        double nearestS = Double.POSITIVE_INFINITY;
        for (Waveform.Pulse pulse : pulses) {
            nearestS = Math.min(nearestS, untilCornerS(pulse, timeS));
        }
        return nearestS;
    }

    private static double untilCornerS(Waveform.Pulse pulse, double timeS) {
        double sinceDelayS = timeS - pulse.delayS();
        if (sinceDelayS < -CORNER_MARGIN_S) {
            return -sinceDelayS;
        }
        double phaseS = Math.max(0.0, sinceDelayS) % pulse.periodS();
        double topS = pulse.riseS();
        double fallS = topS + pulse.widthS();
        double[] cornersS = {topS, fallS, fallS + pulse.fallS(), pulse.periodS()};
        // Tout au bout d'une période, le prochain coin est dans la suivante.
        for (int cycle = 0; cycle < 2; cycle++) {
            for (double cornerS : cornersS) {
                double untilS = cycle * pulse.periodS() + cornerS - phaseS;
                if (untilS > CORNER_MARGIN_S) {
                    return untilS;
                }
            }
        }
        return pulse.periodS(); // jamais atteint : une période suivie dure bien plus que la marge
    }
}
