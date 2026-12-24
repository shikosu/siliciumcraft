package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;

/** Lit une réponse en fréquence comme le ferait un technicien : genre du filtre, coupure à −3 dB, pente, résonance. */
final class FilterShape {

    /** −3 dB : 1/√2 (sans unité). */
    private static final double HALF_POWER = Math.sqrt(0.5);
    /** Une réponse qui change de moins que cela par octave est plate, en décibels. */
    private static final double FLAT_DB_PER_OCTAVE = 3.0;
    /** Creux d'un coupe-bande, sous les deux bouts de la bande, en décibels. */
    private static final double NOTCH_DB = SoundPathBench.MIN_ATTENUATION_DB;
    /** Recherche d'une coupure : points par octave, puis dichotomies entre deux points. */
    private static final int POINTS_PER_OCTAVE = 12;
    private static final int BISECTIONS = 20;
    /** La pente est lue entre deux et trois octaves après la coupure, là où elle ne dépend plus de la résonance. */
    private static final double SLOPE_FROM = 4.0;
    private static final double SLOPE_TO = 8.0;

    private static final double LOWEST_HZ = Filter.Point.LOWEST_CUTOFF_HZ;
    private static final double HIGHEST_HZ = Filter.Point.HIGHEST_CUTOFF_HZ;
    private static final int POINTS = (int) Math.round(
            AudioModule.octaves(LOWEST_HZ, HIGHEST_HZ) * POINTS_PER_OCTAVE);

    private FilterShape() {
    }

    /** @return la plus grande atténuation de la bande audible, par rapport à son gain maximal, en décibels */
    static double attenuationDb(List<Double> gains) {
        return StepResponse.decibels(max(gains) / min(gains));
    }

    static double max(List<Double> gains) {
        return gains.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
    }

    private static double min(List<Double> gains) {
        return gains.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
    }

    /**
     * Genre du filtre. Une coupure poussée au bord de la bande cache le vrai genre : quand la commande la déplace,
     * chaque réponse assez creusée vote.
     *
     * @return le genre le plus fréquent
     */
    static Kind kindOf(List<List<Double>> responses) {
        Map<Kind, Integer> votes = new EnumMap<>(Kind.class);
        for (List<Double> gains : responses) {
            if (attenuationDb(gains) >= SoundPathBench.MIN_ATTENUATION_DB) {
                votes.merge(kindOfOne(gains), 1, Integer::sum);
            }
        }
        Kind best = Kind.LOW_PASS;
        for (Map.Entry<Kind, Integer> vote : votes.entrySet()) { // dans l'ordre des genres : résultat déterministe
            if (vote.getValue() > votes.getOrDefault(best, 0)) {
                best = vote.getKey();
            }
        }
        return best;
    }

    private static Kind kindOfOne(List<Double> gains) {
        int last = gains.size() - 1;
        double pointsPerOctave = last / AudioModule.octaves(AudioModule.LOWEST_HZ, AudioModule.HIGHEST_HZ);
        int octave = (int) Math.round(pointsPerOctave);
        boolean lowFalls = StepResponse.decibels(gains.get(octave) / gains.getFirst()) > FLAT_DB_PER_OCTAVE;
        boolean highFalls = StepResponse.decibels(gains.get(last - octave) / gains.getLast()) > FLAT_DB_PER_OCTAVE;
        if (lowFalls && highFalls) {
            return Kind.BAND_PASS;
        }
        if (!lowFalls && !highFalls) {
            double lowerEnd = Math.min(gains.getFirst(), gains.getLast());
            if (StepResponse.decibels(lowerEnd / min(gains)) >= NOTCH_DB) {
                return Kind.BAND_STOP;
            }
            return gains.getFirst() > gains.getLast() ? Kind.LOW_PASS : Kind.HIGH_PASS; // un plateau
        }
        return highFalls ? Kind.LOW_PASS : Kind.HIGH_PASS;
    }

    /** @return les mesures d'une réponse, pour un genre donné */
    static Filter.Point measure(Kind kind, double commandV, DoubleUnaryOperator gain, List<Double> gains) {
        double lowGain = gain.applyAsDouble(LOWEST_HZ);
        double peak = gain.applyAsDouble(extremum(gain, true));
        double highGain = gain.applyAsDouble(HIGHEST_HZ);
        // Un condensateur de liaison coupe souvent sous 20 Hz : on compare avec le premier point de la bande.
        return switch (kind) {
            case LOW_PASS -> {
                double pass = Math.max(lowGain, gains.getFirst());
                // Le gain baisse déjà au bord de la plage : la coupure est plus bas, et la bande passante invisible.
                boolean hidden = slope(gain, LOWEST_HZ, 2.0 * LOWEST_HZ) > FLAT_DB_PER_OCTAVE;
                double cutoffHz = hidden ? LOWEST_HZ : edge(gain, pass * HALF_POWER, HIGHEST_HZ, LOWEST_HZ);
                double toHz = Math.min(cutoffHz * SLOPE_TO, HIGHEST_HZ);
                yield new Filter.Point(commandV, cutoffHz, pass, hidden ? 1.0 : Math.max(1.0, peak / pass),
                        slope(gain, toHz * SLOPE_FROM / SLOPE_TO, toHz), gains);
            }
            case HIGH_PASS -> {
                double pass = Math.max(highGain, gains.getLast());
                boolean hidden = slope(gain, HIGHEST_HZ, HIGHEST_HZ / 2.0) > FLAT_DB_PER_OCTAVE;
                double cutoffHz = hidden ? HIGHEST_HZ : edge(gain, pass * HALF_POWER, LOWEST_HZ, HIGHEST_HZ);
                double toHz = Math.max(cutoffHz / SLOPE_TO, LOWEST_HZ);
                yield new Filter.Point(commandV, cutoffHz, pass, hidden ? 1.0 : Math.max(1.0, peak / pass),
                        slope(gain, toHz * SLOPE_TO / SLOPE_FROM, toHz), gains);
            }
            case BAND_PASS -> {
                double centerHz = extremum(gain, true);
                double pass = gain.applyAsDouble(centerHz);
                double lowHz = edge(gain, pass * HALF_POWER, LOWEST_HZ, centerHz);
                double highHz = edge(gain, pass * HALF_POWER, HIGHEST_HZ, centerHz);
                double middleHz = Math.sqrt(lowHz * highHz);
                double toHz = Math.min(highHz * SLOPE_TO, HIGHEST_HZ);
                yield new Filter.Point(commandV, middleHz, pass, quality(middleHz, lowHz, highHz),
                        slope(gain, toHz * SLOPE_FROM / SLOPE_TO, toHz), gains);
            }
            case BAND_STOP -> {
                double pass = Math.max(gains.getFirst(), gains.getLast());
                double centerHz = extremum(gain, false);
                double lowHz = edge(gain, pass * HALF_POWER, centerHz, LOWEST_HZ);
                double highHz = edge(gain, pass * HALF_POWER, centerHz, HIGHEST_HZ);
                double middleHz = Math.sqrt(lowHz * highHz);
                yield new Filter.Point(commandV, middleHz, pass, quality(middleHz, lowHz, highHz), 0.0, gains);
            }
        };
    }

    private static double quality(double centerHz, double lowHz, double highHz) {
        return centerHz / Math.max(highHz - lowHz, centerHz * 1.0e-6); // jamais infini
    }

    /** @return la pente entre deux fréquences voisines d'une octave, en décibels par octave, positive si le gain baisse */
    private static double slope(DoubleUnaryOperator gain, double fromHz, double toHz) {
        return StepResponse.decibels(gain.applyAsDouble(fromHz) / gain.applyAsDouble(toHz));
    }

    private static double gridHz(int index) {
        return LOWEST_HZ * Math.pow(HIGHEST_HZ / LOWEST_HZ, index / (double) POINTS);
    }

    /** @return la fréquence du plus grand gain, ou du plus petit */
    private static double extremum(DoubleUnaryOperator gain, boolean highest) {
        DoubleUnaryOperator height = highest ? gain : hz -> -gain.applyAsDouble(hz);
        int best = 0;
        double bestHeight = Double.NEGATIVE_INFINITY;
        for (int i = 0; i <= POINTS; i++) {
            double value = height.applyAsDouble(gridHz(i));
            if (value > bestHeight) {
                bestHeight = value;
                best = i;
            }
        }
        // Une résonance aiguë culmine entre deux points : on resserre par tiers.
        double lowHz = gridHz(Math.max(0, best - 1));
        double highHz = gridHz(Math.min(POINTS, best + 1));
        for (int k = 0; k < BISECTIONS; k++) {
            double thirdHz = Math.cbrt(lowHz * lowHz * highHz);
            double twoThirdsHz = Math.cbrt(lowHz * highHz * highHz);
            if (height.applyAsDouble(thirdHz) < height.applyAsDouble(twoThirdsHz)) {
                lowHz = thirdHz;
            } else {
                highHz = twoThirdsHz;
            }
        }
        double refinedHz = Math.sqrt(lowHz * highHz);
        return height.applyAsDouble(refinedHz) > bestHeight ? refinedHz : gridHz(best);
    }

    /**
     * Part d'une fréquence où le gain est faible et avance jusqu'à celle où il atteint {@code level} : en venant du
     * côté coupé, une bosse de résonance ne trompe pas.
     *
     * @return cette fréquence ; {@code fromHz} si le gain y suffit déjà, {@code toHz} s'il n'est jamais atteint
     */
    private static double edge(DoubleUnaryOperator gain, double level, double fromHz, double toHz) {
        if (gain.applyAsDouble(fromHz) >= level) {
            return fromHz;
        }
        double octaves = AudioModule.octaves(fromHz, toHz); // négatif si on descend
        int count = Math.max(1, (int) Math.ceil(Math.abs(octaves) * POINTS_PER_OCTAVE));
        double belowHz = fromHz;
        for (int i = 1; i <= count; i++) {
            double hz = fromHz * Math.pow(2.0, octaves * i / count);
            if (gain.applyAsDouble(hz) >= level) {
                double aboveHz = hz;
                for (int k = 0; k < BISECTIONS; k++) {
                    double middleHz = Math.sqrt(belowHz * aboveHz);
                    if (gain.applyAsDouble(middleHz) >= level) {
                        aboveHz = middleHz;
                    } else {
                        belowHz = middleHz;
                    }
                }
                return aboveHz;
            }
            belowHz = hz;
        }
        return toHz;
    }
}
