package eu.teovidal.siliciumcraft.client.plot;

import java.util.ArrayList;
import java.util.List;

/**
 * Axe d'un tracé, linéaire ou logarithmique : passage d'une valeur à sa place sur l'axe, et place des
 * graduations. Sans import Minecraft.
 *
 * @param min valeur au début de l'axe (strictement positive en logarithmique)
 * @param max valeur à la fin, plus grande que {@code min}
 * @param log échelle logarithmique
 */
public record PlotAxis(double min, double max, boolean log) {

    /** Un pas arrondi vaut au plus 2,5 fois le pas voulu : en demander cinq donne toujours deux graduations. */
    private static final int ENOUGH_INTERVALS = 5;

    /** Marge des bornes, en fraction d'un intervalle de graduation : les arrondis. */
    private static final double ROUNDING = 1.0e-6;
    /** Dépassement admis par {@link #stepped}, en fraction d'un pas : une phase de −90,3° tient sur un axe de −90°. */
    private static final double OVERSHOOT = 0.02;
    /** Étendue minimale de {@link #around}, en fraction de la valeur : en dessous, on verrait des arrondis de calcul. */
    private static final double MIN_RELATIVE_SPAN = 1.0e-3;

    public PlotAxis {
        if (!(max > min) || !Double.isFinite(max - min) || log && !(min > 0.0)) {
            throw new IllegalArgumentException("Axe invalide : de " + min + " à " + max + (log ? " (log)" : ""));
        }
    }

    public static PlotAxis linear(double min, double max) {
        return new PlotAxis(min, max, false);
    }

    public static PlotAxis logarithmic(double min, double max) {
        return new PlotAxis(min, max, true);
    }

    /**
     * Axe découpé en un nombre d'intervalles imposé : deux grandeurs partagent alors un même graticule, par exemple le
     * gain et la phase.
     *
     * @param low       plus petite valeur à montrer
     * @param high      plus grande
     * @param intervals nombre d'intervalles
     * @param steps     pas possibles, croissants ; le dernier est doublé tant qu'il ne suffit pas
     */
    public static PlotAxis stepped(double low, double high, int intervals, double... steps) {
        for (int i = 0;; i++) {
            double step = i < steps.length ? steps[i]
                    : steps[steps.length - 1] * Math.pow(2, i - steps.length + 1.0);
            double start = Math.floor(low / step + OVERSHOOT) * step;
            if (start + (intervals + OVERSHOOT) * step >= high) {
                return linear(start, start + intervals * step);
            }
        }
    }

    /**
     * Axe linéaire qui va d'une graduation ronde à une autre, autour de ces valeurs.
     *
     * @param minSpan   étendue minimale, strictement positive
     * @param intervals nombre d'intervalles voulu au plus, à un ou deux près
     */
    public static PlotAxis around(double low, double high, double minSpan, int intervals) {
        double span = Math.max(minSpan, Math.max(Math.abs(low), Math.abs(high)) * MIN_RELATIVE_SPAN);
        double missing = Math.max(0.0, span - (high - low));
        double from = low - missing / 2;
        double to = high + missing / 2;
        double step = niceCeil((to - from) / intervals);
        return linear(Math.floor(from / step + ROUNDING) * step, Math.ceil(to / step - ROUNDING) * step);
    }

    /** @return les bornes de {@code intervals} intervalles égaux */
    public List<Double> divisions(int intervals) {
        List<Double> ticks = new ArrayList<>();
        for (int i = 0; i <= intervals; i++) {
            ticks.add(value((double) i / intervals));
        }
        return ticks;
    }

    /** @return la place d'une valeur : 0 au début de l'axe, 1 à la fin, hors de [0 ; 1] en dehors */
    public double fraction(double value) {
        return log ? Math.log(value / min) / Math.log(max / min) : (value - min) / (max - min);
    }

    /** @return la valeur à cette place */
    public double value(double fraction) {
        return log ? min * Math.pow(max / min, fraction) : min + fraction * (max - min);
    }

    /**
     * Graduations : en linéaire, des multiples d'un pas 1, 2 ou 5 ; en logarithmique, les puissances de
     * 10, complétées par 2 et 5 s'il y en a peu. Une plage logarithmique trop étroite pour en contenir deux, comme 300
     * à 450 Hz, prend celles du linéaire, à leur place sur l'axe.
     *
     * @param count nombre d'intervalles voulu au plus (linéaire), au moins 1
     */
    public List<Double> ticks(int count) {
        List<Double> ticks = new ArrayList<>();
        if (log) {
            int first = (int) Math.floor(Math.log10(min));
            int last = (int) Math.ceil(Math.log10(max));
            int[] series = last - first <= 3 ? new int[] {1, 2, 5} : new int[] {1};
            for (int decade = first; decade <= last; decade++) {
                for (int factor : series) {
                    double tick = factor * Math.pow(10, decade);
                    if (tick >= min * (1 - ROUNDING) && tick <= max * (1 + ROUNDING)) {
                        ticks.add(tick);
                    }
                }
            }
            return ticks.size() >= 2 ? ticks : linear(min, max).ticks(Math.max(count, ENOUGH_INTERVALS));
        }
        double step = niceCeil((max - min) / count);
        for (long i = (long) Math.ceil(min / step - ROUNDING); i * step <= max + step * ROUNDING; i++) {
            ticks.add(i * step);
        }
        return ticks;
    }

    /** @return le premier nombre de la suite 1-2-5 au moins égal à {@code value} (strictement positif) */
    public static double niceCeil(double value) {
        double decade = Math.pow(10, Math.floor(Math.log10(value)));
        for (double factor : new double[] {1, 2, 5}) {
            if (factor * decade >= value * (1 - ROUNDING)) {
                return factor * decade;
            }
        }
        return 10 * decade;
    }
}
