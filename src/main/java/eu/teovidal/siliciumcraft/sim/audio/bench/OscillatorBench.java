package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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
    /**
     * Un son régulier mais deux fois trop faible est refusé dès ce nombre de pas. S'il grandissait, il gagnerait moins
     * de 0,2 % par tiers du temps écoulé : toute l'attente permise ne suffirait pas à le doubler.
     */
    private static final int QUIET_STEPS = 1_000;
    /** Un son qui reste irrégulier est gardé tel quel après cette part de l'attente permise. */
    private static final double UNEVEN_SHARE = 0.2;
    /**
     * On ajoute à la moyenne ce qui lui manque encore, si c'est moins que cette fraction de l'amplitude : une erreur de
     * quelques pour cent sur la constante de temps n'y change alors rien.
     */
    private static final double MAX_MISSING_REL = 0.1;
    /** Part du début de l'essai laissée au démarrage : elle ne compte pas dans la mesure. */
    private static final double SETTLING_SHARE = 0.25;
    /** Une amplitude multipliée ou divisée par plus que cela, de la mi-attente à la fin, change encore (sans unité). */
    private static final double CHANGING = 1.05;

    private final TestBoard board;
    private final double toleranceScale;
    /** Constante de temps du condensateur de liaison le plus lent, en secondes ; 0 si on n'en a pas vu. */
    private double couplingS;
    /** Faux dès qu'un saut a échoué : ce circuit ne s'y prête pas, inutile de recommencer à chaque hauteur. */
    private boolean canSkip = true;

    OscillatorBench(TestBoard board) {
        this(board, TOLERANCE_SCALE);
    }

    /** @param toleranceScale précision du solveur : les tests la resserrent pour vérifier la convergence */
    OscillatorBench(TestBoard board, double toleranceScale) {
        this.board = board;
        this.toleranceScale = toleranceScale;
    }

    /**
     * Un son, et l'essai qui l'a donné.
     *
     * @param curve    sa dernière période, sans la dérive, en volts
     * @param missingV ce qui manque encore à cette courbe pour avoir sa moyenne finale, en volts
     */
    private record Sound(Trial trial, Rhythm rhythm, Curve curve, double missingV) {

        Oscillator.Note note(double pitchV) {
            // Une seule période d'un son irrégulier ne dit rien de sa moyenne : on prend la seconde moitié de l'essai.
            double meanV = rhythm.steady()
                    ? curve.mean(rhythm.startS(), Math.min(rhythm.startS() + rhythm.periodS(), trial.timeS())) + missingV
                    : trial.output().mean(trial.timeS() / 2.0, trial.timeS());
            return new Oscillator.Note(pitchV, 1.0 / rhythm.periodS(), rhythm.amplitudeV(), meanV);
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
        RejectedException refusal = null;
        Set<Double> heardV = new HashSet<>();
        for (double startV : STARTING_PITCHES_V) {
            if (heardV.contains(startV)) {
                continue;
            }
            try {
                Sound first = listen(at(startV, new Trial.State(board.powerUp(), 0.0)), MAX_START_STEPS);
                return follow(startV, first, heardV);
            } catch (RejectedException failure) {
                Reason reason = failure.report().reason();
                if (refusal != null && reason == Reason.TRIAL_TOO_LONG && heardV.isEmpty()) {
                    break; // aucune hauteur n'a sonné : le premier refus en dit plus
                }
                // Muet ici, ou sur une plage trop courte : il marche peut-être plus loin.
                if (!isSilence(failure) && reason != Reason.PITCH_RANGE) {
                    throw failure;
                }
                // La raison donnée est celle de 0 V, sauf si une autre hauteur a sonné.
                if (refusal == null || isSilence(refusal) && !isSilence(failure)) {
                    refusal = failure;
                }
            }
        }
        throw refusal;
    }

    /**
     * Suit la note volt par volt, vers le haut puis vers le bas, jusqu'au silence.
     *
     * @param heardV reçoit les hauteurs qui donnent un son
     */
    private Oscillator follow(double startV, Sound first, Set<Double> heardV) {
        heardV.add(startV);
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
                heardV.add(pitchV);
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
    private Sound listen(Trial start, int maxSteps) {
        Trial trial = start;
        RestMonitor rest = new RestMonitor(REST_TOLERANCE_V, 0.0);
        boolean kicked = false;
        boolean skipped = false;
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
                Optional<Rhythm> found = Rhythm.find(trial.output(), SETTLING_SHARE * trial.timeS());
                if (found.isEmpty()) {
                    continue;
                }
                Rhythm rhythm = found.get();
                if (rhythm.amplitudeV() < MIN_AMPLITUDE_V) {
                    if (rhythm.steady() && steps >= QUIET_STEPS && rhythm.amplitudeV() < MIN_AMPLITUDE_V / 2.0) {
                        throw tooQuiet(rhythm.amplitudeV());
                    }
                    continue;
                }
                if (rhythm.pace() == Rhythm.Pace.CHANGING
                        || rhythm.pace() == Rhythm.Pace.UNEVEN && steps < UNEVEN_SHARE * maxSteps) {
                    continue;
                }
                if (skipped || isNearlyCharged(rhythm)) {
                    return accept(trial, rhythm);
                }
                if (!rhythm.drift().isStraight()) {
                    continue; // une dérive brève : elle s'éteint d'elle-même
                }
                skipped = true;
                Optional<Trial.State> charged = canSkip ? charged(trial, rhythm) : Optional.empty();
                canSkip = charged.isPresent();
                if (charged.isPresent()) {
                    trial = new Trial(board, charged.get().components(), charged.get().outputV(), toleranceScale);
                    rest = new RestMonitor(REST_TOLERANCE_V, 0.0); // cet essai repart de t = 0
                }
            }
        }
        return lastChance(trial);
    }

    private static RejectedException tooQuiet(double amplitudeV) {
        return new RejectedException(Reason.TOO_QUIET, RejectedException.number(amplitudeV),
                RejectedException.number(MIN_AMPLITUDE_V));
    }

    /** @return vrai si la moyenne finale se déduit de la dérive */
    private boolean isNearlyCharged(Rhythm rhythm) {
        Drift drift = rhythm.drift();
        double tauS = drift.isStraight() ? couplingS : drift.tauS();
        return drift.slopeVPerS() == 0.0
                || tauS > 0.0 && Math.abs(drift.slopeVPerS()) * tauS <= MAX_MISSING_REL * rhythm.amplitudeV();
    }

    /** L'attente est finie sans son régulier : tranche entre un circuit qui s'éteint, trop faible ou trop lent. */
    private Sound lastChance(Trial trial) {
        double endS = trial.timeS();
        double middleV = Trial.localAmplitudeV(trial.output(), endS / 2.0);
        double endV = Trial.localAmplitudeV(trial.output(), endS);
        if (endV > middleV * CHANGING) {
            throw new RejectedException(Reason.TOO_SLOW, RejectedException.number(endS)); // il grandit encore
        }
        if (endV < middleV / CHANGING) {
            throw new RejectedException(Reason.NO_OSCILLATION, RejectedException.number(trial.output().last()));
        }
        if (endV < MIN_AMPLITUDE_V) {
            throw tooQuiet(endV);
        }
        // Jamais tout à fait régulier : c'est un défaut, pas un refus.
        return accept(trial, Rhythm.find(trial.output(), endS / 2.0).orElseThrow(() ->
                new RejectedException(Reason.TOO_SLOW, RejectedException.number(endS))));
    }

    /** @return la carte, condensateurs de liaison chargés ; vide si le saut échoue : le son est alors pris tel quel */
    private Optional<Trial.State> charged(Trial trial, Rhythm rhythm) {
        try {
            DriftSkip.Result skip = DriftSkip.run(new Trial(board, trial.components(), trial.output().last(),
                    toleranceScale), rhythm);
            if (skip.converged() && skip.slowestS() > 0.0) {
                couplingS = Math.max(couplingS, skip.slowestS());
                return Optional.of(skip.state());
            }
        } catch (RejectedException burnt) {
            if (burnt.report().reason() != Reason.COMPONENT_BURNT) {
                throw burnt;
            }
        }
        return Optional.empty();
    }

    private Sound accept(Trial trial, Rhythm rhythm) {
        trial.requireEndurance();
        Drift drift = rhythm.steady() ? rhythm.drift() : Drift.NONE;
        return new Sound(trial, rhythm, drift.removeFrom(trial.output(), rhythm.startS()),
                drift.isStraight() ? drift.slopeVPerS() * couplingS : 0.0);
    }

    /** @return la dernière période, en moyennes de durées égales */
    private static List<Double> wave(Sound sound) {
        Rhythm rhythm = sound.rhythm();
        double cellS = rhythm.periodS() / AudioModule.WAVE_SAMPLES;
        List<Double> wave = new ArrayList<>(AudioModule.WAVE_SAMPLES);
        for (int i = 0; i < AudioModule.WAVE_SAMPLES; i++) {
            double fromS = rhythm.startS() + i * cellS;
            wave.add(sound.curve().mean(fromS, fromS + cellS) + sound.missingV());
        }
        return wave;
    }
}
