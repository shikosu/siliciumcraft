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
     * Tolérance du solveur, en multiple de la normale, et coups voulus, selon le nombre d'entrées réglables. Le premier
     * coup se mesure à cette tolérance large et donne le prix des autres. S'ils tiennent dans une part du budget à une
     * tolérance plus fine, on le refait et on la garde : à 6 fois la normale, une note se décale de 2 à 9 cents, mais un
     * résonateur de quelques millivolts s'éteint bien trop vite.
     */
    private static final double[] MAX_TOLERANCE_SCALES = {1.0, 3.0, 6.0};
    private static final int[] WANTED_HITS = {1, 8, 12};
    private static final double PRECISE_SHARE = 0.5;
    /** Le nombre de pas varie comme la tolérance à la puissance −1/3 : l'erreur d'un pas croît comme son cube. */
    private static final double STEP_ORDER = 3.0;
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

    /**
     * Quand la sortie reste décalée porte ouverte, sa composante continue n'est pas un son : un passe-haut la retire du
     * coup, comme le ferait un condensateur de liaison. Sa constante de temps, en secondes, vaut une coupure de 10 Hz,
     * sous les notes.
     */
    private static final double CENTERING_S = 1.0 / (2.0 * Math.PI * 10.0);
    /** Décalage laissé dans le coup, en fraction de sa crête : il s'efface avec sa fin. */
    private static final double MAX_OFFSET_SHARE = 2.0e-2;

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
    private double toleranceScale;
    /** Vrai quand le plafond de travail a coupé un essai : les coups déjà mesurés suffisent à jouer. */
    private boolean exhausted;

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
        toleranceScale = MAX_TOLERANCE_SCALES[board.inputs().size() - 1];
        strike(new Setting(accentV, 0.0));
        double affordable = affordableTolerance();
        if (affordable < toleranceScale) {
            toleranceScale = affordable;
            // S'il dépasse ici le plafond, le module est refusé : la tolérance large cachait un mouvement trop rapide.
            strike(new Setting(accentV, 0.0));
        }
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
        while (!exhausted) {
            Optional<Candidate> best = Stream.of(ends.stream(), middles(true).stream(), middles(false).stream())
                    .flatMap(all -> all)
                    .filter(one -> tried.stream().noneMatch(old -> old.accent() == one.accent()
                            && old.volts() == one.volts()))
                    .max(Comparator.comparingDouble(Candidate::weight));
            if (best.isEmpty() || !affordable(best.get().accent() ? pitchesV.size() : accentsV.size())) {
                return;
            }
            tried.add(best.get());
            addLine(best.get().accent(), best.get().volts());
        }
    }

    /**
     * @return la plus fine tolérance à laquelle les coups voulus tiennent dans leur part du budget, d'après le prix du
     *         premier ; au plus la tolérance large
     */
    private double affordableTolerance() {
        int settings = board.inputs().size() - 1;
        double priceNs = (board.budget().spentNs() - firstRestNs) * Math.pow(toleranceScale, 1.0 / STEP_ORDER);
        double overrun = priceNs * WANTED_HITS[settings] / (PRECISE_SHARE * WorkBudget.MAX_WORK_NS);
        return Math.clamp(Math.pow(overrun, STEP_ORDER), 1.0, toleranceScale);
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
        for (double t = 0.0; t < COMPARED_S; t += CONTRAST_STEP_S) {
            segmentA = a.segmentAt(t, segmentA);
            segmentB = b.segmentAt(t, segmentB);
            double levelA = a.levelV(segmentA, t);
            double levelB = b.levelV(segmentB, t);
            double loudest = Math.max(levelA, levelB);
            if (loudest <= 0.0) {
                break;
            }
            double octaves = LEVEL_WEIGHT_OCTAVES * Math.abs(levelA - levelB) / loudest;
            if (notes) {
                octaves += Math.abs(Math.log(a.frequencyHz(a.cycleAt(t)) / b.frequencyHz(b.cycleAt(t))))
                        / Math.log(2.0);
            }
            sum += loudest * loudest * octaves;
            weights += loudest * loudest;
        }
        return weights > 0.0 ? sum / weights : 0.0;
    }

    // ---- Un coup --------------------------------------------------------------------------------------------------

    /**
     * Mesure un coup, sauf s'il l'est déjà.
     *
     * @return faux si le module siffle ou ne s'éteint pas à ce réglage, ou si le plafond de travail est atteint
     */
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
            exhausted |= rejected.report().reason() == Reason.TRIAL_TOO_LONG;
            if (exhausted || rejected.report().reason() == Reason.NEVER_FADES) {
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
        Trial trial = new Trial(board, components, state.outputV(), toleranceScale);
        Hit hit = follow(setting, trial);
        trial.requireEndurance();
        powerW = Math.max(powerW, trial.powerW(0.0, trial.timeS()));
        strikes.put(setting, new Strike(hit, HitTrace.of(hit)));
    }

    /** Suit le coup jusqu'à ce qu'il se taise, ou qu'il n'en reste qu'un sinus amorti. */
    private Hit follow(Setting setting, Trial trial) {
        Curve output = trial.output();
        Curve heard = new Curve(); // la sortie sans sa composante continue
        heard.add(0.0, 0.0);
        double peakV = 0.0;
        int nextLook = FIRST_LOOK_STEPS;
        for (int steps = 1; trial.timeS() < MAX_HIT_S; steps++) {
            double beforeV = output.last();
            trial.step(Math.min(MAX_STEP_S, MAX_HIT_S - trial.timeS()));
            heard.addHighPassed(trial.timeS(), output.last() - beforeV, CENTERING_S);
            peakV = Math.max(peakV, Math.abs(heard.last()));
            loudestV = Math.max(loudestV, peakV);
            if (steps < nextLook || trial.timeS() < MIN_HIT_S) {
                continue;
            }
            nextLook = (int) (nextLook * LOOK_GROWTH);
            if (amplitudeV(heard, windowStartS(trial.timeS()), trial.timeS()) < QUIET_SHARE * loudestV) {
                return hit(setting, output, heard, Optional.empty());
            }
            Optional<Ringing> ringing = ringing(output);
            if (ringing.isPresent() && ringing.get().disagreement() <= SAME_DAMPING_REL * ringing.get().decay()
                    && ringing.get().residueV() <= RESIDUE_SHARE * peakV) {
                return hit(setting, output, heard, ringing);
            }
        }
        double endS = trial.timeS();
        double middleS = endS / 2.0;
        double windowS = middleS - windowStartS(middleS); // la même aux deux instants : une dérive y varie d'autant
        double keptV = amplitudeV(heard, endS - windowS, endS);
        if (keptV > QUIET_SHARE * loudestV
                && keptV > MAX_KEPT_SHARE * amplitudeV(heard, middleS - windowS, middleS)) {
            throw new RejectedException(Reason.NEVER_FADES, RejectedException.number(keptV),
                    RejectedException.number(peakV));
        }
        return hit(setting, output, heard, ringing(output));
    }

    /**
     * @param heard   la sortie sans sa composante continue
     * @param ringing le sinus qui termine le coup ; vide s'il est déjà presque muet
     */
    private Hit hit(Setting setting, Curve output, Curve heard, Optional<Ringing> ringing) {
        double restV = state.outputV();
        double endS = output.endS();
        double endV = ringing.map(Ringing::centerV)
                .orElseGet(() -> (output.highest(windowStartS(endS), endS)
                        + output.lowest(windowStartS(endS), endS)) / 2.0);
        double peakV = Math.max(heard.highest(0.0, endS), -heard.lowest(0.0, endS));
        boolean shifted = Math.abs(endV - restV) > MAX_OFFSET_SHARE * peakV;
        return new Hit(setting.accentV(), setting.pitchV(),
                shifted ? HitOutline.of(heard, 0.0) : HitOutline.of(output, restV),
                ringing.map(PercussionBench::tail).orElse(SILENT));
    }

    /** @return le sinus qui termine la courbe, s'il faiblit et s'entend */
    private Optional<Ringing> ringing(Curve output) {
        board.budget().spendTransforms(TRANSFORMS_PER_LOOK, output.size());
        return Ringing.find(output).filter(one -> one.isFading() && one.dampingPerS() > 0.0
                && one.pulsation() < 2.0 * Math.PI * AudioModule.HIGHEST_HZ);
    }

    private static Tail tail(Ringing ringing) {
        return new Tail(ringing.pulsation() / (2.0 * Math.PI),
                Math.clamp(ringing.dampingPerS(), Tail.MIN_DAMPING_PER_S, Tail.MAX_DAMPING_PER_S));
    }

    /** @return l'amplitude entre ces deux instants, en volts, sans la composante continue */
    private static double amplitudeV(Curve curve, double fromS, double toS) {
        return (curve.highest(fromS, toS) - curve.lowest(fromS, toS)) / 2.0;
    }

    /** @return le début de la fenêtre où se lit l'amplitude de cet instant, en secondes */
    private static double windowStartS(double toS) {
        return Math.max(0.0, Math.min(toS - MIN_WINDOW_S, 0.8 * toS));
    }
}
