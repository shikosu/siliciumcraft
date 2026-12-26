package eu.teovidal.siliciumcraft.sim.scope;

import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings.Edge;

/**
 * Mesures d'une voie sur une durée. Si le signal y fait au moins une période entière, moyenne, valeur
 * efficace et rapport cyclique portent sur un nombre entier de périodes ; sinon sur toute la durée.
 *
 * <p>Les points ne sont pas réguliers : les intégrales se font par trapèzes sur les vraies dates.
 *
 * @param min         plus petite valeur
 * @param max         plus grande valeur
 * @param mean        (1/T)·∫ v dt
 * @param rms         √((1/T)·∫ v² dt)
 * @param frequencyHz {@code NaN} sans période entière
 * @param duty        part du temps passée au-dessus du milieu, de 0 à 1 ; {@code NaN} sans période
 */
public record Measurements(double min, double max, double mean, double rms, double frequencyHz,
                           double duty) {

    public static final Measurements NONE = new Measurements(Double.NaN, Double.NaN, Double.NaN,
            Double.NaN, Double.NaN, Double.NaN);

    /** Hystérésis des fronts, en fraction de la tension crête à crête (sans unité). */
    private static final double HYSTERESIS_SHARE = 0.05;
    /** En dessous de cette tension crête à crête (V ou A), le signal est continu. */
    private static final double MIN_SWING = 1.0e-6;

    public double peakToPeak() {
        return max - min;
    }

    /** @return la période en secondes ; {@code NaN} si elle n'est pas connue */
    public double periodS() {
        return 1.0 / frequencyHz;
    }

    /**
     * @param timesS dates croissantes
     * @param values valeurs, une par date
     * @param fromS  début de la durée mesurée
     * @param toS    fin de la durée mesurée
     */
    public static Measurements of(double[] timesS, double[] values, double fromS, double toS) {
        if (timesS.length < 2) {
            return NONE;
        }
        double from = Math.max(fromS, timesS[0]);
        double to = Math.min(toS, timesS[timesS.length - 1]);
        if (!(to > from)) {
            return NONE;
        }
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < timesS.length; i++) {
            if (timesS[i] >= from && timesS[i] <= to) {
                if (Double.isNaN(values[i])) {
                    return NONE;
                }
                min = Math.min(min, values[i]);
                max = Math.max(max, values[i]);
            }
        }
        if (!(max >= min)) { // aucun point dans la durée
            return NONE;
        }
        double middle = (min + max) / 2.0;
        double first = Double.NaN;
        double last = Double.NaN;
        int periods = -1;
        if (max - min > MIN_SWING) {
            EdgeDetector detector = new EdgeDetector(middle, HYSTERESIS_SHARE * (max - min), Edge.RISING);
            for (int i = 0; i < timesS.length && timesS[i] <= to; i++) {
                double edgeS = detector.feed(timesS[i], values[i]);
                if (edgeS >= from) {
                    first = Double.isNaN(first) ? edgeS : first;
                    last = edgeS;
                    periods++;
                }
            }
        }
        boolean periodic = periods > 0;
        double start = periodic ? first : from;
        double end = periodic ? last : to;

        double area = 0.0;
        double squares = 0.0;
        double aboveS = 0.0;
        for (int i = 1; i < timesS.length; i++) {
            double a = Math.max(start, timesS[i - 1]);
            double b = Math.min(end, timesS[i]);
            if (!(b > a)) {
                continue;
            }
            double slope = (values[i] - values[i - 1]) / (timesS[i] - timesS[i - 1]);
            double va = values[i - 1] + slope * (a - timesS[i - 1]);
            double vb = values[i - 1] + slope * (b - timesS[i - 1]);
            double h = b - a;
            area += h * (va + vb) / 2.0;
            squares += h * (va * va + vb * vb) / 2.0;
            if (va > middle && vb > middle) {
                aboveS += h;
            } else if (va > middle || vb > middle) {
                aboveS += h * (Math.max(va, vb) - middle) / Math.abs(vb - va);
            }
        }
        double duration = end - start;
        return new Measurements(min, max, area / duration, Math.sqrt(squares / duration),
                periodic ? periods / duration : Double.NaN, periodic ? aboveS / duration : Double.NaN);
    }
}
