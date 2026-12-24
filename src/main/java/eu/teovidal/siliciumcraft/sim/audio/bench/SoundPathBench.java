package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier.Law;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Essai d'un module que le son traverse : filtre ou ampli commandé. Pour chaque tension de commande, on attend le
 * repos, puis on relève la réponse à un petit échelon ; elle donne le gain à toutes les fréquences.
 *
 * <p>Les deux modules ont les mêmes jacks. Un filtre a deux réglages de même gain dans leur bande passante, mais de
 * coupures éloignées ; un ampli commandé n'en a pas, et son gain change à toutes les fréquences.
 */
final class SoundPathBench {

    /** Ce qu'un filtre doit couper, au moins, en décibels. */
    static final double MIN_ATTENUATION_DB = 12.0;
    /** Déplacement minimal de la coupure d'un filtre commandé, en octaves. */
    static final double MIN_CUTOFF_SHIFT_OCTAVES = 1.0;
    /** Ce que la commande d'un ampli doit gagner, au moins, à toutes les fréquences, en décibels. */
    static final double MIN_GAIN_RANGE_DB = 20.0;
    /** Deux réglages d'un filtre ont le même gain dans leur bande passante à cet écart près, en décibels. */
    private static final double SAME_PASS_GAIN_DB = 6.0;
    /** Un module qui ne laisse jamais passer plus que cela est muet, en décibels. */
    static final double SILENCE_DB = -60.0;
    /** En dessous, une commande n'a pas d'effet, en décibels et en octaves. */
    private static final double NO_EFFECT_DB = 1.0;
    private static final double NO_EFFECT_OCTAVES = 0.1;

    /** Tensions de commande essayées : de 0 à 5 V par demi-volt ; de −5 à +5 V par volt pour une hauteur. */
    private static final int COMMANDS = 11;
    private static final double CONTROL_STEP_V = 0.5;
    private static final double PITCH_STEP_V = 1.0;
    private static final double LOWEST_PITCH_V = -5.0;

    /**
     * Hauteur de l'échelon, en volts : 1/500 du niveau normal de ±5 V. Assez petite pour qu'un étage prévu pour ce
     * niveau reste linéaire, et des milliers de fois plus grande que la tolérance du solveur ci-dessous.
     */
    static final double STEP_V = 1.0e-2;
    /**
     * Mille fois plus précis que le solveur des cartes : un condensateur chargé à 12 V est alors suivi à 24 µV près,
     * soit 0,2 % de l'échelon.
     */
    static final double STEP_TOLERANCE_SCALE = 1.0e-3;
    /** Au repos, rien ne bouge de plus d'un dix-millième d'échelon, en volts. */
    private static final double REST_TOLERANCE_V = 1.0e-6;
    /** Attente maximale du repos, en secondes simulées : le temps de vider 10 µF dans l'isolement de la carte. */
    private static final double MAX_REST_S = 1.0e6;

    /** Fréquence à laquelle le gain d'un ampli est lu, en hertz. */
    static final double GAIN_HZ = 1.0e3;

    /**
     * Ce qui a été mesuré à une tension de commande.
     *
     * @param rest  carte au repos, avec cette commande
     * @param gains gain aux fréquences {@link AudioModule#responseHz}
     */
    private record Setting(double commandV, Trial.State rest, StepResponse response, List<Double> gains) {

        /** @return le plus grand gain de la bande, en décibels */
        double passDb() {
            return StepResponse.decibels(FilterShape.max(gains));
        }
    }

    private final TestBoard board;
    private final Optional<JackSignal> command;
    private double powerW;

    SoundPathBench(TestBoard board) {
        this.board = board;
        this.command = board.inputs().stream().filter(signal -> signal != JackSignal.AUDIO).findFirst();
    }

    AudioModule measure() {
        List<Setting> settings = sweep();
        double loudestDb = settings.stream().mapToDouble(Setting::passDb).max().orElseThrow();
        if (loudestDb < SILENCE_DB) {
            throw new RejectedException(Reason.SILENT, RejectedException.number(loudestDb));
        }
        Filter.Kind kind = FilterShape.kindOf(settings.stream().map(Setting::gains).toList());
        List<Filter.Point> points = new ArrayList<>();
        double attenuationDb = 0.0;
        for (Setting setting : settings) {
            points.add(FilterShape.measure(kind, setting.commandV(), setting.response()::gain, setting.gains()));
            attenuationDb = Math.max(attenuationDb, FilterShape.attenuationDb(setting.gains()));
        }
        boolean filters = attenuationDb >= MIN_ATTENUATION_DB;
        if (command.isEmpty()) {
            if (!filters) {
                throw notAFilter(attenuationDb);
            }
            return filter(kind, settings, points);
        }

        double shiftOctaves = cutoffShift(settings, points);
        if (filters && shiftOctaves >= MIN_CUTOFF_SHIFT_OCTAVES) {
            return filter(kind, settings, points);
        }
        double gainRangeDb = gainRangeDb(settings);
        if (command.get() == JackSignal.CONTROL && gainRangeDb >= MIN_GAIN_RANGE_DB) {
            return amplifier(settings);
        }
        double shownShift = filters ? shiftOctaves : 0.0; // sans filtre, la coupure n'a pas de sens
        if (gainRangeDb < NO_EFFECT_DB && shownShift < NO_EFFECT_OCTAVES) {
            throw new RejectedException(Reason.COMMAND_WITHOUT_EFFECT, RejectedException.number(gainRangeDb),
                    RejectedException.number(shownShift));
        }
        if (command.get() == JackSignal.PITCH && !filters) {
            throw notAFilter(attenuationDb);
        }
        throw new RejectedException(Reason.COMMAND_TOO_WEAK, RejectedException.number(gainRangeDb),
                RejectedException.number(MIN_GAIN_RANGE_DB), RejectedException.number(shownShift),
                RejectedException.number(MIN_CUTOFF_SHIFT_OCTAVES));
    }

    private static RejectedException notAFilter(double attenuationDb) {
        return new RejectedException(Reason.NOT_A_FILTER, RejectedException.number(attenuationDb),
                RejectedException.number(MIN_ATTENUATION_DB));
    }

    // ---- Relevé -----------------------------------------------------------------------------------------

    /** Mesure le module à chaque tension de commande, de la plus basse à la plus haute. */
    private List<Setting> sweep() {
        List<Setting> settings = new ArrayList<>();
        Trial.State state = new Trial.State(board.powerUp(), 0.0);
        for (int i = 0; i < (command.isEmpty() ? 1 : COMMANDS); i++) {
            double commandV = command.isEmpty() ? 0.0
                    : command.get() == JackSignal.PITCH ? LOWEST_PITCH_V + i * PITCH_STEP_V : i * CONTROL_STEP_V;
            List<Component> components = new ArrayList<>(state.components());
            command.ifPresent(signal -> board.setInput(components, signal, new Waveform.Constant(commandV)));
            Trial rest = new Trial(board, components, state.outputV(), 1.0);
            boolean calm = rest.settle(REST_TOLERANCE_V, MAX_REST_S);
            state = rest.state();
            rest.requireEndurance();
            if (calm) {
                double restW = rest.finalPowerW();
                stepResponse(commandV, state).ifPresent(setting -> {
                    settings.add(setting);
                    powerW = Math.max(powerW, restW);
                });
            }
        }
        if (settings.isEmpty()) { // un filtre peut siffler à certains réglages, pas à tous
            throw new RejectedException(Reason.OSCILLATES);
        }
        return settings;
    }

    /** @return vide si l'échelon réveille une oscillation */
    private Optional<Setting> stepResponse(double commandV, Trial.State rest) {
        List<Component> components = new ArrayList<>(rest.components());
        board.setInput(components, JackSignal.AUDIO, new Waveform.Constant(STEP_V));
        Trial trial = new Trial(board, components, rest.outputV(), STEP_TOLERANCE_SCALE);
        if (!trial.settle(REST_TOLERANCE_V, MAX_REST_S)) {
            return Optional.empty();
        }
        StepResponse response = new StepResponse(trial.output(), STEP_V);
        return Optional.of(new Setting(commandV, rest, response, response.gains()));
    }

    // ---- Filtre ou ampli ? ----------------------------------------------------------------------------------

    /** @return le plus grand déplacement de la coupure entre deux réglages de même gain, en octaves */
    private static double cutoffShift(List<Setting> settings, List<Filter.Point> points) {
        double widest = 0.0;
        for (int a = 0; a < settings.size(); a++) {
            for (int b = 0; b < a; b++) {
                if (Math.abs(settings.get(a).passDb() - settings.get(b).passDb()) <= SAME_PASS_GAIN_DB) {
                    widest = Math.max(widest,
                            Math.abs(AudioModule.octaves(points.get(b).cutoffHz(), points.get(a).cutoffHz())));
                }
            }
        }
        return widest;
    }

    /** @return ce que la commande change au gain, à la fréquence où elle agit le moins, en décibels */
    private static double gainRangeDb(List<Setting> settings) {
        double narrowestDb = Double.POSITIVE_INFINITY;
        for (int i = 0; i < AudioModule.RESPONSE_POINTS; i++) {
            int point = i;
            double highest = settings.stream().mapToDouble(one -> one.gains().get(point)).max().orElseThrow();
            double lowest = settings.stream().mapToDouble(one -> one.gains().get(point)).min().orElseThrow();
            narrowestDb = Math.min(narrowestDb, StepResponse.decibels(highest / lowest));
        }
        return narrowestDb;
    }

    // ---- Résultats --------------------------------------------------------------------------------------------

    private Filter filter(Filter.Kind kind, List<Setting> settings, List<Filter.Point> points) {
        int widest = 0;
        for (int i = 1; i < points.size(); i++) {
            double ratio = points.get(i).cutoffHz() / points.get(widest).cutoffHz();
            if (kind == Filter.Kind.HIGH_PASS ? ratio < 1.0 : ratio > 1.0) {
                widest = i; // réglage qui laisse passer la bande la plus large
            }
        }
        List<Double> harmonics = Distortion.harmonics(board, settings.get(widest).rest(),
                Distortion.testHz(kind, points.get(widest).cutoffHz()));
        return new Filter(kind, command, points, harmonics, powerW);
    }

    private ControlledAmplifier amplifier(List<Setting> settings) {
        List<ControlledAmplifier.Point> points = new ArrayList<>();
        Setting open = settings.getFirst();
        Setting closed = settings.getFirst();
        for (Setting setting : settings) {
            points.add(new ControlledAmplifier.Point(setting.commandV(), setting.response().gain(GAIN_HZ),
                    setting.rest().outputV()));
            open = setting.passDb() > open.passDb() ? setting : open;
            closed = setting.passDb() < closed.passDb() ? setting : closed;
        }
        return new ControlledAmplifier(lawOf(points), points, open.gains(), FilterShape.max(closed.gains()),
                Distortion.harmonics(board, open.rest(), GAIN_HZ), powerW);
    }

    /** Compare deux droites : le gain selon la commande, et ses décibels selon la commande. La mieux alignée gagne. */
    static Law lawOf(List<ControlledAmplifier.Point> points) {
        return alignment(points, false) >= alignment(points, true) ? Law.LINEAR : Law.EXPONENTIAL;
    }

    /** @return le coefficient de détermination r² de la droite des moindres carrés, de 0 à 1 */
    private static double alignment(List<ControlledAmplifier.Point> points, boolean decibels) {
        double n = points.size();
        double sumX = 0.0;
        double sumY = 0.0;
        double sumXx = 0.0;
        double sumXy = 0.0;
        double sumYy = 0.0;
        for (ControlledAmplifier.Point point : points) {
            double x = point.controlV();
            double y = decibels ? StepResponse.decibels(point.gain()) : point.gain();
            sumX += x;
            sumY += y;
            sumXx += x * x;
            sumXy += x * y;
            sumYy += y * y;
        }
        double covariance = n * sumXy - sumX * sumY;
        double spread = (n * sumXx - sumX * sumX) * (n * sumYy - sumY * sumY);
        return spread > 0.0 ? covariance * covariance / spread : 0.0;
    }
}
