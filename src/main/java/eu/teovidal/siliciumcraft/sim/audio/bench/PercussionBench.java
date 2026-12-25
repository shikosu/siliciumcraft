package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Hit;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Percussion.Tail;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Essai d'une percussion : la carte au repos, puis la porte s'ouvre et le reste ; on enregistre le coup jusqu'à ce
 * qu'il s'éteigne.
 *
 * <pre>
 *   accent (V)
 *     5 ── ● ──────────── ● ── ● ── ● ──────── ●     ● coup mesuré : d'abord les bouts, puis le milieu de
 *     2,5  ● ──────────── ● ── ● ── ● ──────── ●       l'intervalle où le son change le plus, tant qu'il
 *     0 ── ● ──────────── ● ── ● ── ● ──────── ●       reste du temps de calcul
 *         −5              0  1,25  2,5         5  hauteur (V)
 * </pre>
 */
final class PercussionBench {

    /** Crête minimale du coup le plus fort, en volts : comme un oscillateur. */
    static final double MIN_PEAK_V = OscillatorBench.MIN_AMPLITUDE_V;
    /** Durée d'écoute la plus longue, en secondes simulées. La fin est ensuite calculée ({@link Tail}). */
    static final double MAX_HIT_S = 1.0;
    /**
     * Un coup qui garde plus que cette part de son amplitude pendant la seconde moitié de l'écoute ne s'éteint pas :
     * il lui faudrait plus de 20 s pour tomber de 60 dB.
     */
    static final double MAX_KEPT_SHARE = Math.pow(10.0, -3.0 / 20.0 * MAX_HIT_S / 2.0);

    /** Porte ouverte, en volts (décision D129). */
    private static final double GATE_V = 5.0;
    private static final double LOUDEST_ACCENT_V = 5.0;
    private static final double LOWEST_PITCH_V = -5.0;
    private static final double HIGHEST_PITCH_V = 5.0;

    /**
     * Tolérance du solveur selon le nombre d'entrées réglables, en multiple de la normale : une grille de douze coups
     * doit tenir dans le même budget qu'un coup seul. À 6, une note se décale de 2 à 9 cents, ce qui ne s'entend pas.
     */
    private static final double[] TOLERANCE_SCALES = {1.0, 3.0, 6.0};
    private static final double REST_TOLERANCE_V = 1.0e-3;
    private static final double MAX_REST_S = 1.0e6;
    /** Pas le plus long pendant un coup, en secondes : un son retardé ne doit pas passer entre deux pas. */
    private static final double MAX_STEP_S = 1.0e-3;

    /** Le coup est fini sous cette part du coup le plus fort : −40 dB. */
    private static final double QUIET_SHARE = 1.0e-2;
    /** Durée minimale d'une écoute, en secondes : un son peut partir en retard. */
    private static final double MIN_HIT_S = 0.1;
    /** L'amplitude du moment se lit sur cette durée au moins, en secondes : une période de 20 Hz. */
    private static final double MIN_WINDOW_S = 0.05;
    /** On cherche si le coup se termine après ce nombre de pas, puis à chaque fois qu'il augmente de cette fraction. */
    private static final int FIRST_LOOK_STEPS = 500;
    private static final double LOOK_GROWTH = 1.1;
    /** Un sinus amorti termine le coup s'il en laisse moins que cette part inexpliquée, crête à crête : −40 dB. */
    private static final double RESIDUE_SHARE = 2.0e-2;
    /** Écart admis entre deux mesures de l'amortissement, en fraction : inaudible sur ce qu'il reste. */
    private static final double SAME_DAMPING_REL = 0.1;
    /** Courbes lues par {@link Ringing#find}, pour en compter le travail. */
    private static final int TRANSFORMS_PER_LOOK = 10;
    /** Fin d'un coup déjà presque muet : ce qu'il en reste s'efface en 10 ms, sans claquer. */
    private static final Tail SILENT = new Tail(0.0, 300.0);

    /** Deux coups qui diffèrent de moins que cela (0,4 dB, ou 3° de phase) sont le même : l'entrée n'a pas d'effet. */
    private static final double SAME_HIT = 0.05;
    /**
     * Le contraste entre deux coups se compte en octaves ; passer du silence au plein niveau y vaut cette part d'octave.
     * Entre deux coups mesurés, le moteur retrouve le niveau à 1 dB près, car il est à peu près proportionnel à la
     * commande, mais pas une note qui saute d'un coup.
     */
    private static final double LEVEL_WEIGHT_OCTAVES = 0.1;
    /** Sous ce contraste, en octaves (un tiers de demi-ton), une mesure de plus n'apporterait rien d'audible. */
    private static final double CLOSE_HITS_OCTAVES = 0.03;
    /** Comparaison de deux coups : durée et pas, en secondes. */
    private static final double COMPARED_S = 0.5;
    private static final double COMPARED_STEP_S = 1.0e-4;
    private static final double CONTRAST_STEP_S = 1.0e-3;
    /** Écart le plus petit entre deux tensions mesurées, en volts. */
    private static final double MIN_GAP_V = 0.5;

    private record Setting(double accentV, double pitchV) {
    }

    private record Strike(Hit hit, HitTrace trace) {
    }

    /**
     * Ligne à mesurer : une tension d'une entrée, pour toutes celles de l'autre.
     *
     * @param accent vrai pour l'accent, faux pour la hauteur
     * @param weight ce que le son change dans l'intervalle, multiplié par la part de la plage qu'il couvre, en octaves
     */
    private record Candidate(boolean accent, double volts, double weight) {
    }

    private final TestBoard board;
    private final TreeSet<Double> accentsV = new TreeSet<>();
    private final TreeSet<Double> pitchesV = new TreeSet<>();
    private final Map<Setting, Strike> strikes = new HashMap<>();
    /** Carte au repos, au dernier réglage : le suivant en part. */
    private Trial.State state;
    private double loudestV;
    /** Travail de la mise sous tension, en nanosecondes : il ne compte pas dans le prix d'un coup. */
    private long firstRestNs;
    private double powerW;

    PercussionBench(TestBoard board) {
        this.board = board;
        this.state = new Trial.State(board.powerUp(), 0.0);
    }

    Percussion measure() {
        boolean accented = board.hasInput(JackSignal.CONTROL);
        double accentV = accented ? LOUDEST_ACCENT_V : 0.0;
        if (!rest(new Setting(accentV, 0.0))) {
            throw new RejectedException(Reason.OSCILLATES);
        }
        double restV = state.outputV();
        firstRestNs = board.budget().spentNs();
        strike(new Setting(accentV, 0.0));
        accentsV.add(accentV);
        pitchesV.add(0.0);
        if (accented) {
            addLine(true, 0.0);
        }
        if (loudestV < MIN_PEAK_V) {
            throw new RejectedException(Reason.HIT_TOO_QUIET, RejectedException.number(loudestV),
                    RejectedException.number(MIN_PEAK_V));
        }
        List<Candidate> ends = new ArrayList<>();
        if (board.hasInput(JackSignal.PITCH)) {
            probe(accentV, HIGHEST_PITCH_V).ifPresent(ends::add);
            probe(accentV, LOWEST_PITCH_V).ifPresent(ends::add);
        }
        refine(ends);

        List<Hit> hits = new ArrayList<>();
        for (double accent : accentsV) {
            for (double pitch : pitchesV) {
                hits.add(strikes.get(new Setting(accent, pitch)).hit());
            }
        }
        List<JackSignal> commands = board.inputs().stream().filter(signal -> signal != JackSignal.GATE).toList();
        return new Percussion(commands, restV, hits, powerW);
    }

    // ---- Choix des coups ----------------------------------------------------------------------------------------

    /**
     * Essaie un bout de la plage de hauteur avec l'accent le plus fort, pour savoir ce qu'il change.
     *
     * @return la ligne à mesurer ; vide si l'entrée n'y change rien, ou si le module ne s'y éteint pas
     */
    private Optional<Candidate> probe(double accentV, double pitchV) {
        Setting end = new Setting(accentV, pitchV);
        Setting middle = new Setting(accentV, 0.0);
        return tryStrike(end) && difference(end, middle) >= SAME_HIT
                ? Optional.of(new Candidate(false, pitchV, weight(false, middle, end))) : Optional.empty();
    }

    /**
     * Mesure un coup à cette tension pour chaque valeur de l'autre entrée. La ligne n'est gardée que si elle est
     * complète, tient dans la fiche et apporte un son nouveau. Un réglage où le module siffle ou ne s'éteint pas est
     * laissé de côté : le moteur y rejoue le plus proche.
     */
    private void addLine(boolean accent, double volts) {
        TreeSet<Double> line = accent ? accentsV : pitchesV;
        double neighbourV = nearest(line, volts);
        boolean first = true;
        for (double other : (accent ? pitchesV : accentsV).descendingSet()) {
            if (!tryStrike(setting(accent, volts, other)) || first
                    && difference(setting(accent, volts, other), setting(accent, neighbourV, other)) < SAME_HIT) {
                return;
            }
            first = false;
        }
        line.add(volts);
        if (accentsV.size() * pitchesV.size() > AudioModule.MAX_HITS || points() > AudioModule.MAX_PERCUSSION_POINTS) {
            line.remove(volts);
        }
    }

    private static Setting setting(boolean accent, double volts, double otherV) {
        return accent ? new Setting(volts, otherV) : new Setting(otherV, volts);
    }

    private static double nearest(TreeSet<Double> values, double volts) {
        Double below = values.floor(volts);
        Double above = values.ceiling(volts);
        return below == null ? above : above == null || volts - below <= above - volts ? below : above;
    }

    /** Ajoute une ligne là où le son change le plus, tant qu'il reste de la place et du temps. */
    private void refine(List<Candidate> ends) {
        Set<Candidate> tried = new HashSet<>();
        while (true) {
            Optional<Candidate> best = Stream.of(ends.stream(), middles(true).stream(), middles(false).stream())
                    .flatMap(all -> all)
                    .filter(one -> tried.stream().noneMatch(old -> old.accent() == one.accent()
                            && old.volts() == one.volts()))
                    .max(Comparator.comparingDouble(Candidate::weight));
            if (best.isEmpty() || !affordable(best.get().accent() ? pitchesV.size() : accentsV.size())) {
                return;
            }
            tried.add(best.get());
            try {
                addLine(best.get().accent(), best.get().volts());
            } catch (RejectedException rejected) {
                if (rejected.report().reason() == Reason.TRIAL_TOO_LONG) {
                    return; // les coups déjà mesurés suffisent à jouer
                }
                throw rejected;
            }
        }
    }

    /** @return le milieu de chaque intervalle où le son change assez pour mériter une mesure de plus */
    private List<Candidate> middles(boolean accent) {
        List<Candidate> middles = new ArrayList<>();
        Double before = null;
        for (double after : accent ? accentsV : pitchesV) {
            if (before != null && after - before >= 2.0 * MIN_GAP_V) {
                double weight = 0.0;
                for (double other : accent ? pitchesV : accentsV) {
                    weight = Math.max(weight, weight(accent, setting(accent, before, other),
                            setting(accent, after, other)));
                }
                if (weight > 0.0) {
                    middles.add(new Candidate(accent, (before + after) / 2.0, weight));
                }
            }
            before = after;
        }
        return middles;
    }

    /** @return l'intérêt de mesurer entre ces deux réglages, en octaves ; 0 s'ils se ressemblent */
    private double weight(boolean accent, Setting one, Setting other) {
        double contrast = contrast(one, other);
        double share = accent ? (one.accentV() - other.accentV()) / LOUDEST_ACCENT_V
                : (one.pitchV() - other.pitchV()) / (HIGHEST_PITCH_V - LOWEST_PITCH_V);
        return contrast > CLOSE_HITS_OCTAVES ? contrast * Math.abs(share) : 0.0;
    }

    /** @return le nombre de points de la grille */
    private int points() {
        return strikes.entrySet().stream().filter(entry -> accentsV.contains(entry.getKey().accentV())
                        && pitchesV.contains(entry.getKey().pitchV()))
                .mapToInt(entry -> entry.getValue().hit().points().size()).sum();
    }

    /** @return vrai s'il reste du travail et de la place pour ce nombre de coups, au prix moyen de ceux déjà mesurés */
    private boolean affordable(int hits) {
        int kept = accentsV.size() * pitchesV.size();
        long spentNs = board.budget().spentNs();
        return kept + hits <= AudioModule.MAX_HITS
                && points() / kept * (kept + hits) <= AudioModule.MAX_PERCUSSION_POINTS
                && spentNs + (spentNs - firstRestNs) / strikes.size() * hits <= WorkBudget.MAX_WORK_NS;
    }

    /** @return l'écart quadratique entre deux coups, divisé par la valeur efficace du plus fort (sans unité) */
    private double difference(Setting one, Setting other) {
        HitTrace a = strikes.get(one).trace();
        HitTrace b = strikes.get(other).trace();
        double squaresA = 0.0;
        double squaresB = 0.0;
        double squares = 0.0;
        int segmentA = 0;
        int segmentB = 0;
        for (double t = 0.0; t < COMPARED_S; t += COMPARED_STEP_S) {
            segmentA = a.segmentAt(t, segmentA);
            segmentB = b.segmentAt(t, segmentB);
            double va = a.valueAt(segmentA, t);
            double vb = b.valueAt(segmentB, t);
            squaresA += va * va;
            squaresB += vb * vb;
            squares += (va - vb) * (va - vb);
        }
        double loudest = Math.max(squaresA, squaresB);
        return loudest > 0.0 ? Math.sqrt(squares / loudest) : 0.0;
    }

    /**
     * @return ce que l'oreille entend changer d'un coup à l'autre : écart de note en octaves et écart de niveau,
     *         moyennés sur le début du coup en comptant davantage les moments forts, en octaves
     */
    private double contrast(Setting one, Setting other) {
        HitTrace a = strikes.get(one).trace();
        HitTrace b = strikes.get(other).trace();
        boolean notes = a.cycles() > 0 && b.cycles() > 0;
        double sum = 0.0;
        double weights = 0.0;
        int segmentA = 0;
        int segmentB = 0;
        int cycleA = 0;
        int cycleB = 0;
        for (double t = 0.0; t < COMPARED_S; t += CONTRAST_STEP_S) {
            segmentA = a.segmentAt(t, segmentA);
            segmentB = b.segmentAt(t, segmentB);
            double levelA = a.remainingV(segmentA);
            double levelB = b.remainingV(segmentB);
            double loudest = Math.max(levelA, levelB);
            if (loudest <= 0.0) {
                break;
            }
            double octaves = LEVEL_WEIGHT_OCTAVES * Math.abs(levelA - levelB) / loudest;
            if (notes) {
                cycleA = a.cycleAt(t, cycleA);
                cycleB = b.cycleAt(t, cycleB);
                octaves += Math.abs(Math.log(a.frequencyHz(cycleA) / b.frequencyHz(cycleB))) / Math.log(2.0);
            }
            sum += loudest * loudest * octaves;
            weights += loudest * loudest;
        }
        return weights > 0.0 ? sum / weights : 0.0;
    }

    // ---- Un coup --------------------------------------------------------------------------------------------------

    /** Mesure un coup, sauf s'il l'est déjà. @return faux si le module siffle ou ne s'éteint pas à ce réglage */
    private boolean tryStrike(Setting setting) {
        if (strikes.containsKey(setting)) {
            return true;
        }
        try {
            if (!rest(setting)) {
                return false;
            }
            strike(setting);
            return true;
        } catch (RejectedException rejected) {
            if (rejected.report().reason() == Reason.NEVER_FADES) {
                return false;
            }
            throw rejected;
        }
    }

    /** Règle les entrées, porte fermée, et attend le repos. @return faux si le module siffle */
    private boolean rest(Setting setting) {
        List<Component> components = new ArrayList<>(state.components());
        if (board.hasInput(JackSignal.CONTROL)) {
            board.setInput(components, JackSignal.CONTROL, new Waveform.Constant(setting.accentV()));
        }
        if (board.hasInput(JackSignal.PITCH)) {
            board.setInput(components, JackSignal.PITCH, new Waveform.Constant(setting.pitchV()));
        }
        Trial.Settled rest = Trial.rest(board, components, state.outputV(), REST_TOLERANCE_V, MAX_REST_S);
        state = rest.trial().state();
        powerW = Math.max(powerW, rest.trial().finalPowerW());
        return rest.resting();
    }

    /** Ouvre la porte et enregistre le coup. */
    private void strike(Setting setting) {
        List<Component> components = new ArrayList<>(state.components());
        board.setInput(components, JackSignal.GATE, new Waveform.Constant(GATE_V));
        Trial trial = new Trial(board, components, state.outputV(),
                TOLERANCE_SCALES[board.inputs().size() - 1]);
        Tail tail = follow(trial);
        trial.requireEndurance();
        powerW = Math.max(powerW, trial.powerW(0.0, trial.timeS()));
        Hit hit = new Hit(setting.accentV(), setting.pitchV(),
                HitOutline.of(trial.output(), state.outputV()), tail);
        strikes.put(setting, new Strike(hit, HitTrace.of(hit)));
    }

    /** Suit le coup jusqu'à ce qu'il se taise, ou qu'il n'en reste qu'un sinus amorti. */
    private Tail follow(Trial trial) {
        Curve output = trial.output();
        double restV = state.outputV();
        double peakV = 0.0;
        int nextLook = FIRST_LOOK_STEPS;
        for (int steps = 1; trial.timeS() < MAX_HIT_S; steps++) {
            trial.step(Math.min(MAX_STEP_S, MAX_HIT_S - trial.timeS()));
            peakV = Math.max(peakV, Math.abs(output.last() - restV));
            loudestV = Math.max(loudestV, peakV);
            if (steps < nextLook || trial.timeS() < MIN_HIT_S) {
                continue;
            }
            nextLook = (int) (nextLook * LOOK_GROWTH);
            if (amplitudeV(output, trial.timeS()) < QUIET_SHARE * loudestV) {
                return SILENT;
            }
            Optional<Ringing> ringing = ringing(output);
            if (ringing.isPresent() && ringing.get().disagreement() <= SAME_DAMPING_REL * ringing.get().decay()
                    && ringing.get().residueV() <= RESIDUE_SHARE * peakV) {
                return tail(ringing.get());
            }
        }
        double keptV = amplitudeV(output, trial.timeS());
        if (keptV > QUIET_SHARE * loudestV && keptV > MAX_KEPT_SHARE * amplitudeV(output, trial.timeS() / 2.0)) {
            throw new RejectedException(Reason.NEVER_FADES, RejectedException.number(keptV),
                    RejectedException.number(peakV));
        }
        return ringing(output).map(PercussionBench::tail).orElse(SILENT);
    }

    /** @return le sinus qui termine la courbe, s'il faiblit et s'entend */
    private Optional<Ringing> ringing(Curve output) {
        board.budget().spendTransforms(TRANSFORMS_PER_LOOK, output.size());
        return Ringing.find(output).filter(one -> one.isFading() && one.dampingPerS() > 0.0
                && one.pulsation() < 2.0 * Math.PI * AudioModule.HIGHEST_HZ);
    }

    private static Tail tail(Ringing ringing) {
        return new Tail(ringing.pulsation() / (2.0 * Math.PI),
                Math.max(Tail.MIN_DAMPING_PER_S, ringing.dampingPerS()));
    }

    /** @return l'amplitude juste avant cet instant, en volts, sans la composante continue */
    private static double amplitudeV(Curve output, double toS) {
        double fromS = Math.max(0.0, Math.min(toS - MIN_WINDOW_S, 0.8 * toS));
        return (output.highest(fromS, toS) - output.lowest(fromS, toS)) / 2.0;
    }
}
