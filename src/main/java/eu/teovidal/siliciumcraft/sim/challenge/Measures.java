package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Ce que le banc a mesuré sur un circuit : une valeur par grandeur du défi, déjà arrondie.
 *
 * @param values valeur de chaque grandeur, en unité SI
 */
public record Measures(Map<Metric, Double> values) {

    public static final Measures NONE = new Measures(Map.of());

    public Measures {
        Map<Metric, Double> rounded = new EnumMap<>(Metric.class);
        values.forEach((metric, value) -> rounded.put(metric, metric.round(value)));
        values = Collections.unmodifiableMap(rounded);
    }

    public static Measures of(Metric a, double valueA, Metric b, double valueB, Metric c, double valueC) {
        return new Measures(Map.of(a, valueA, b, valueB, c, valueC));
    }

    public OptionalDouble get(Metric metric) {
        Double value = values.get(metric);
        return value == null ? OptionalDouble.empty() : OptionalDouble.of(value);
    }

    /** @return ces grandeurs seulement */
    public Measures only(Collection<Metric> metrics) {
        Map<Metric, Double> kept = new EnumMap<>(Metric.class);
        values.forEach((metric, value) -> {
            if (metrics.contains(metric)) {
                kept.put(metric, value);
            }
        });
        return new Measures(kept);
    }

    /** @return {@code true} si une grandeur au moins est meilleure que dans {@code other} */
    public boolean beats(Measures other) {
        return values.entrySet().stream().anyMatch(entry -> other.get(entry.getKey()).isPresent()
                && entry.getKey().isBetter(entry.getValue(), other.get(entry.getKey()).getAsDouble()));
    }

    /** @return les meilleures valeurs des deux, grandeur par grandeur */
    public Measures best(Measures other) {
        Map<Metric, Double> best = new EnumMap<>(Metric.class);
        best.putAll(values);
        other.values.forEach((metric, value) ->
                best.merge(metric, value, (a, b) -> metric.isBetter(b, a) ? b : a));
        return new Measures(best);
    }
}
