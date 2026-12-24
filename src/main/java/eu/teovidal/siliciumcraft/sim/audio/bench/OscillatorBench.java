package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Essai d'un oscillateur. Mis sous tension, il doit osciller de lui-même ; s'il se fige, une petite secousse dit s'il
 * était seulement en équilibre. Avec une entrée de hauteur, on suit ensuite la note volt par volt.
 */
final class OscillatorBench {

    /** Crête minimale en sortie, en volts. */
    static final double MIN_AMPLITUDE_V = 0.1;
    /** Plage minimale d'une entrée de hauteur, en octaves. */
    static final double MIN_RANGE_OCTAVES = 1.0;
    /** Hauteurs essayées : de −5 à +5 V, de volt en volt. */
    static final int HIGHEST_PITCH_V = 5;
    /** Un oscillateur commandé peut ne pas démarrer à 0 V : on essaie alors ces hauteurs, en volts. */
    private static final double[] STARTING_PITCHES_V = {0.0, 2.0, -2.0, 4.0, -4.0};

    /**
     * Dix fois plus précis que le solveur des cartes. L'erreur numérique sur la fréquence reste sous 0,1 cent
     * (étude de convergence dans {@code OscillatorBenchTest}).
     */
    static final double TOLERANCE_SCALE = 0.1;
    /** Variation admise d'un circuit qui n'oscille pas, en volts. */
    private static final double REST_TOLERANCE_V = 1.0e-3;
    /**
     * Secousse donnée à un circuit figé, en volts. Bien au-dessus de la tolérance du solveur : en dessous, il
     * prendrait de grands pas, qui amortissent une oscillation naissante.
     */
    private static final double KICK_V = 0.05;
    /** Observation minimale après la secousse, en secondes : à 0,03 Hz, 50 mV y bougent encore de 5 mV. */
    private static final double KICKED_OBSERVATION_S = 1.0;

    /** Attente maximale d'un son régulier, en secondes simulées : huit périodes d'un oscillateur à 0,033 Hz. */
    static final double MAX_WAIT_S = 240.0;
    /** La même en pas de calcul, à la mise sous tension, puis pour chaque note suivante, déjà lancée. */
    private static final int MAX_START_STEPS = 100_000;
    private static final int MAX_NOTE_STEPS = 25_000;
    /** La courbe est examinée après ce nombre de pas, puis à chaque fois qu'elle s'allonge de cette fraction. */
    private static final int FIRST_LOOK_STEPS = 500;
    private static final double LOOK_GROWTH = 1.1;
    /** Part du début de l'essai laissée au démarrage : elle ne compte pas dans la mesure. */
    private static final double SETTLING_SHARE = 0.25;
    /** Une amplitude multipliée ou divisée par plus que cela, de la mi-attente à la fin, change encore (sans unité). */
    private static final double CHANGING = 1.05;
    /** Fenêtre de cette amplitude, en fraction du temps écoulé. */
    private static final double LOCAL_SHARE = 0.2;

    private final TestBoard board;
    private final double toleranceScale;

    OscillatorBench(TestBoard board) {
        this(board, TOLERANCE_SCALE);
    }

    /** @param toleranceScale précision du solveur : les tests la resserrent pour vérifier la convergence */
    OscillatorBench(TestBoard board, double toleranceScale) {
        this.board = board;
        this.toleranceScale = toleranceScale;
    }

    /** Un son régulier, et l'essai qui l'a donné. */
    private record Sound(Trial trial, Rhythm rhythm) {

        Oscillator.Note note(double pitchV) {
            double toS = rhythm.startS() + rhythm.periodS();
            return new Oscillator.Note(pitchV, 1.0 / rhythm.periodS(), rhythm.amplitudeV(),
                    trial.output().mean(rhythm.startS(), Math.min(toS, trial.timeS())));
        }

        double powerW() {
            return trial.powerW(rhythm.startS(), trial.timeS());
        }
    }

    Oscillator measure() {
        if (!board.hasInput(JackSignal.PITCH)) {
            Sound sound = listen(new Trial(board, board.powerUp(), 0.0, toleranceScale), MAX_START_STEPS);
            return new Oscillator(List.of(sound.note(0.0)), wave(sound), sound.powerW());
        }
        double startV = 0.0;
        Sound first = null;
        RejectedException silence = null;
        for (double pitchV : STARTING_PITCHES_V) {
            try {
                first = listen(at(pitchV, new Trial.State(board.powerUp(), 0.0)), MAX_START_STEPS);
                startV = pitchV;
                break;
            } catch (RejectedException noSound) {
                if (!isSilence(noSound) || noSound.report().reason() == Reason.TOO_QUIET) {
                    throw noSound;
                }
                silence = silence == null ? noSound : silence; // la raison donnée est celle de 0 V
            }
        }
        if (first == null) {
            throw silence;
        }

        List<Oscillator.Note> notes = new ArrayList<>(List.of(first.note(startV)));
        List<Sound> sounds = new ArrayList<>(List.of(first));
        for (int direction : new int[] {1, -1}) {
            Sound last = first;
            for (double pitchV = startV + direction; Math.abs(pitchV) <= HIGHEST_PITCH_V; pitchV += direction) {
                Optional<Sound> next = tryPitch(pitchV, last);
                if (next.isEmpty()) {
                    break; // muet à cette hauteur : la plage s'arrête là
                }
                last = next.get();
                int at = direction > 0 ? notes.size() : 0;
                notes.add(at, last.note(pitchV));
                sounds.add(at, last);
            }
        }
        return trimToRising(notes, sounds);
    }

    private Optional<Sound> tryPitch(double pitchV, Sound previous) {
        try {
            return Optional.of(listen(at(pitchV, previous.trial().state()), MAX_NOTE_STEPS));
        } catch (RejectedException noSound) {
            if (isSilence(noSound)) {
                return Optional.empty();
            }
            throw noSound;
        }
    }

    /** Un oscillateur muet à une hauteur peut fonctionner à une autre ; un composant grillé, non. */
    private static boolean isSilence(RejectedException refusal) {
        return switch (refusal.report().reason()) {
            case NO_OSCILLATION, TOO_QUIET, TOO_SLOW -> true;
            default -> false;
        };
    }

    private Trial at(double pitchV, Trial.State from) {
        List<Component> components = new ArrayList<>(from.components());
        board.setInput(components, JackSignal.PITCH, new Waveform.Constant(pitchV));
        return new Trial(board, components, from.outputV(), toleranceScale);
    }

    /** Garde la plus longue suite de notes qui montent avec la tension. */
    private Oscillator trimToRising(List<Oscillator.Note> notes, List<Sound> sounds) {
        int bestFrom = 0;
        int bestTo = 0;
        double bestOctaves = 0.0;
        double worstFall = 0.0;
        int from = 0;
        int fallFrom = 0;
        for (int i = 1; i < notes.size(); i++) {
            if (notes.get(i).frequencyHz() > notes.get(i - 1).frequencyHz()) {
                fallFrom = i;
            } else {
                from = i;
            }
            double risen = AudioModule.octaves(notes.get(from).frequencyHz(), notes.get(i).frequencyHz());
            if (risen > bestOctaves) {
                bestOctaves = risen;
                bestFrom = from;
                bestTo = i;
            }
            worstFall = Math.max(worstFall,
                    AudioModule.octaves(notes.get(i).frequencyHz(), notes.get(fallFrom).frequencyHz()));
        }
        if (bestOctaves < MIN_RANGE_OCTAVES) {
            throw worstFall >= MIN_RANGE_OCTAVES
                    ? new RejectedException(Reason.PITCH_FALLS, RejectedException.number(worstFall))
                    : new RejectedException(Reason.PITCH_RANGE, RejectedException.number(bestOctaves),
                            RejectedException.number(MIN_RANGE_OCTAVES));
        }
        List<Oscillator.Note> kept = notes.subList(bestFrom, bestTo + 1);
        double powerW = 0.0;
        int nearest = bestFrom;
        for (int i = bestFrom; i <= bestTo; i++) {
            powerW = Math.max(powerW, sounds.get(i).powerW());
            if (Math.abs(notes.get(i).pitchV()) < Math.abs(notes.get(nearest).pitchV())) {
                nearest = i;
            }
        }
        return new Oscillator(kept, wave(sounds.get(nearest)), powerW);
    }

    // ---- Écoute --------------------------------------------------------------------------------------

    /**
     * Attend un son régulier.
     *
     * @throws RejectedException s'il n'y en a pas : figé ou qui s'éteint ({@code NO_OSCILLATION}), trop faible
     *                           ({@code TOO_QUIET}), pas encore établi ({@code TOO_SLOW})
     */
    private Sound listen(Trial trial, int maxSteps) {
        RestMonitor rest = new RestMonitor(REST_TOLERANCE_V, 0.0);
        boolean kicked = false;
        int nextLook = FIRST_LOOK_STEPS;
        for (int steps = 1; steps <= maxSteps && trial.timeS() < MAX_WAIT_S; steps++) {
            trial.step(rest.maxStepS(trial.timeS()));
            if (rest.isResting(trial.timeS(), trial.components(), trial.output().last())) {
                if (kicked) {
                    throw new RejectedException(Reason.NO_OSCILLATION, RejectedException.number(trial.output().last()));
                }
                trial.kick(KICK_V);
                kicked = true;
                rest = new RestMonitor(REST_TOLERANCE_V, trial.timeS(), KICKED_OBSERVATION_S);
            }
            if (steps == nextLook) {
                nextLook = (int) (nextLook * LOOK_GROWTH);
                Optional<Rhythm> rhythm = Rhythm.find(trial.output(), trial.timeS() * SETTLING_SHARE);
                if (rhythm.isPresent() && rhythm.get().steady() && rhythm.get().amplitudeV() >= MIN_AMPLITUDE_V) {
                    return accept(trial, rhythm.get());
                }
            }
        }
        return lastChance(trial);
    }

    /** L'attente est finie sans son régulier : tranche entre un circuit qui s'éteint, trop faible ou trop lent. */
    private static Sound lastChance(Trial trial) {
        double endS = trial.timeS();
        double middleV = localAmplitudeV(trial.output(), endS / 2.0);
        double endV = localAmplitudeV(trial.output(), endS);
        if (endV > middleV * CHANGING) {
            throw new RejectedException(Reason.TOO_SLOW, RejectedException.number(endS)); // il grandit encore
        }
        if (endV < middleV / CHANGING) {
            throw new RejectedException(Reason.NO_OSCILLATION, RejectedException.number(trial.output().last()));
        }
        if (endV < MIN_AMPLITUDE_V) {
            throw new RejectedException(Reason.TOO_QUIET, RejectedException.number(endV),
                    RejectedException.number(MIN_AMPLITUDE_V));
        }
        // Jamais tout à fait régulier : c'est un défaut, pas un refus.
        return accept(trial, Rhythm.find(trial.output(), endS / 2.0).orElseThrow(() ->
                new RejectedException(Reason.TOO_SLOW, RejectedException.number(endS))));
    }

    /** @return l'amplitude juste avant cet instant : sur une courte fenêtre, une dérive lente ne compte pas */
    private static double localAmplitudeV(Curve curve, double toS) {
        double fromS = toS * (1.0 - LOCAL_SHARE);
        return (curve.highest(fromS, toS) - curve.lowest(fromS, toS)) / 2.0;
    }

    private static Sound accept(Trial trial, Rhythm rhythm) {
        trial.requireEndurance();
        return new Sound(trial, rhythm);
    }

    /** @return la dernière période, en moyennes de durées égales */
    private static List<Double> wave(Sound sound) {
        Rhythm rhythm = sound.rhythm();
        double cellS = rhythm.periodS() / AudioModule.WAVE_SAMPLES;
        List<Double> wave = new ArrayList<>(AudioModule.WAVE_SAMPLES);
        for (int i = 0; i < AudioModule.WAVE_SAMPLES; i++) {
            double fromS = rhythm.startS() + i * cellS;
            wave.add(sound.trial().output().mean(fromS, fromS + cellS));
        }
        return wave;
    }
}
