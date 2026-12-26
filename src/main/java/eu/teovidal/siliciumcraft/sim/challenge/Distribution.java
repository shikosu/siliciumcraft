package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;

/**
 * Répartition des joueurs sur une grandeur, pour un histogramme. Les tranches sont régulières en échelle
 * logarithmique : un additionneur de 40 transistors et un de 4 000 tiennent sur la même image.
 *
 * @param lowest  borne basse, positive
 * @param highest borne haute, supérieure à la borne basse
 * @param counts  nombre de joueurs de chaque tranche
 */
public record Distribution(double lowest, double highest, int[] counts) {

    /** Marge de part et d'autre d'une valeur unique, en rapport. */
    private static final double SINGLE_MARGIN = 1.25;

    /**
     * @param values  valeurs des joueurs, toutes positives
     * @param visible autres valeurs qui doivent tomber dans l'image : la référence, le record du joueur
     */
    public static Distribution of(List<Double> values, List<Double> visible, int bins) {
        double lowest = Double.POSITIVE_INFINITY;
        double highest = 0.0;
        for (List<Double> list : List.of(values, visible)) {
            for (double value : list) {
                lowest = Math.min(lowest, value);
                highest = Math.max(highest, value);
            }
        }
        if (highest == 0.0) {
            lowest = 1.0;
            highest = 1.0;
        }
        if (highest < lowest * SINGLE_MARGIN) {
            lowest /= SINGLE_MARGIN;
            highest *= SINGLE_MARGIN;
        }
        Distribution empty = new Distribution(lowest, highest, new int[bins]);
        values.forEach(value -> empty.counts[empty.binOf(value)]++);
        return empty;
    }

    /** @return la tranche de cette valeur, de 0 à la dernière */
    public int binOf(double value) {
        double share = Math.log(value / lowest) / Math.log(highest / lowest);
        return Math.clamp((int) (share * counts.length), 0, counts.length - 1);
    }

    public int tallest() {
        int tallest = 0;
        for (int count : counts) {
            tallest = Math.max(tallest, count);
        }
        return tallest;
    }
}
