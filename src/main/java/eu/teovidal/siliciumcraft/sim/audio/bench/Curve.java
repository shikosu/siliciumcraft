package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Arrays;

import eu.teovidal.siliciumcraft.sim.analog.Complex;

/**
 * Courbe linéaire par morceaux d'une grandeur au cours du temps, un point par pas du solveur. Les intégrales sont
 * exactes sur ces segments : la seule erreur est celle du solveur.
 */
final class Curve {

    private static final int FIRST_CAPACITY = 1024;
    /** En dessous, sin(x)/x vaut 1 à la précision d'un double. */
    private static final double SMALL_ANGLE = 1.0e-8;

    private double[] timesS = new double[FIRST_CAPACITY];
    private double[] values = new double[FIRST_CAPACITY];
    private int size;

    /** Ajoute un point, plus tard que les précédents. */
    void add(double timeS, double value) {
        if (size > 0 && !(timeS > timesS[size - 1])) {
            values[size - 1] = value; // pas trop court pour faire avancer l'horloge
            return;
        }
        if (size == timesS.length) {
            timesS = Arrays.copyOf(timesS, 2 * size);
            values = Arrays.copyOf(values, 2 * size);
        }
        timesS[size] = timeS;
        values[size++] = value;
    }

    /**
     * Ajoute le point suivant d'une courbe filtrée par un passe-haut du premier ordre, quand la tension d'entrée varie
     * en ligne droite :
     *
     * <pre>
     *   dy/dt = dv/dt − y/τ          y₁ = y₀·e^(−h/τ) + Δv·(τ/h)·(1 − e^(−h/τ))
     * </pre>
     *
     * @param rise    variation de l'entrée depuis le dernier point
     * @param tauS    constante de temps τ, en secondes
     */
    void addHighPassed(double timeS, double rise, double tauS) {
        double steps = (timeS - endS()) / tauS;
        add(timeS, last() * Math.exp(-steps) - rise * Math.expm1(-steps) / steps);
    }

    int size() {
        return size;
    }

    double timeS(int index) {
        return timesS[index];
    }

    double value(int index) {
        return values[index];
    }

    double endS() {
        return timesS[size - 1];
    }

    double last() {
        return values[size - 1];
    }

    /** @return le rang du premier point à cet instant ou après, ou {@link #size} */
    int indexAt(double timeS) {
        int found = Arrays.binarySearch(timesS, 0, size, timeS);
        return found >= 0 ? found : -found - 1;
    }

    /** @return la valeur interpolée ; hors de la courbe, celle du bout le plus proche */
    double valueAt(double timeS) {
        int after = indexAt(timeS);
        if (after == 0) {
            return values[0];
        }
        if (after == size) {
            return values[size - 1];
        }
        double share = (timeS - timesS[after - 1]) / (timesS[after] - timesS[after - 1]);
        return values[after - 1] + share * (values[after] - values[after - 1]);
    }

    /** @return la plus grande valeur entre deux instants */
    double highest(double fromS, double toS) {
        double highest = Math.max(valueAt(fromS), valueAt(toS));
        for (int i = indexAt(fromS); i < size && timesS[i] <= toS; i++) {
            highest = Math.max(highest, values[i]);
        }
        return highest;
    }

    /** @return la plus petite valeur entre deux instants */
    double lowest(double fromS, double toS) {
        double lowest = Math.min(valueAt(fromS), valueAt(toS));
        for (int i = indexAt(fromS); i < size && timesS[i] <= toS; i++) {
            lowest = Math.min(lowest, values[i]);
        }
        return lowest;
    }

    /** @return la valeur moyenne entre deux instants : l'intégrale exacte, divisée par la durée */
    double mean(double fromS, double toS) {
        double areaVs = 0.0;
        double t = fromS;
        double v = valueAt(fromS);
        for (int i = indexAt(fromS); i < size && timesS[i] < toS; i++) {
            areaVs += (timesS[i] - t) * (v + values[i]) / 2.0;
            t = timesS[i];
            v = values[i];
        }
        areaVs += (toS - t) * (v + valueAt(toS)) / 2.0;
        return areaVs / (toS - fromS);
    }

    /**
     * Transformée de Fourier de la dérivée, entre deux instants. Sur un segment, la dérivée est constante et
     * l'intégrale est exacte :
     *
     * <pre>
     *   ∫ (dv/dt)·e^(−jωt) dt = Σ Δv · sinc(ω·Δt/2) · e^(−jω·t_milieu)        t compté depuis fromS
     * </pre>
     */
    Complex slopeTransform(double hz, double fromS, double toS) {
        double pulsation = 2.0 * Math.PI * hz; // rad/s
        double re = 0.0;
        double im = 0.0;
        double t = fromS;
        double v = valueAt(fromS);
        for (int i = indexAt(fromS); i <= size; i++) {
            boolean end = i == size || timesS[i] >= toS;
            double nextS = end ? toS : timesS[i];
            double nextV = end ? valueAt(toS) : values[i];
            double half = pulsation * (nextS - t) / 2.0;
            double weight = (nextV - v) * (Math.abs(half) < SMALL_ANGLE ? 1.0 : Math.sin(half) / half);
            double angle = pulsation * ((t + nextS) / 2.0 - fromS);
            re += weight * Math.cos(angle);
            im -= weight * Math.sin(angle);
            if (end) {
                break;
            }
            t = nextS;
            v = nextV;
        }
        return new Complex(re, im);
    }

    /**
     * Démodule la dérivée dans une fenêtre de Hann, qui efface une dérive lente et les autres fréquences.
     *
     * @param pulsation fréquence de démodulation, en rad/s
     * @return ∫ hann(t)·(dv/dt)·e^(−jωt) dt, en volts, t compté depuis fromS
     */
    Complex demodulatedSlope(double pulsation, double fromS, double windowS) {
        double re = 0.0;
        double im = 0.0;
        double t = fromS;
        double v = valueAt(fromS);
        double toS = fromS + windowS;
        for (int i = indexAt(fromS); i <= size; i++) {
            boolean end = i == size || timesS[i] >= toS;
            double nextS = end ? toS : timesS[i];
            double nextV = end ? valueAt(toS) : values[i];
            double middleS = (t + nextS) / 2.0 - fromS;
            double half = pulsation * (nextS - t) / 2.0;
            double sinc = Math.abs(half) < SMALL_ANGLE ? 1.0 : Math.sin(half) / half;
            double hann = (1.0 - Math.cos(2.0 * Math.PI * middleS / windowS)) / 2.0;
            double weight = (nextV - v) * sinc * hann;
            re += weight * Math.cos(pulsation * middleS);
            im -= weight * Math.sin(pulsation * middleS);
            if (end) {
                break;
            }
            t = nextS;
            v = nextV;
        }
        return new Complex(re, im);
    }

    /**
     * Harmonique d'un signal périodique, par intégration par parties de sa série de Fourier.
     *
     * @param rank 1 pour le fondamental
     * @return A·e^(jφ), pour un terme A·cos(k·ω·(t − fromS) + φ)
     */
    Complex harmonic(int rank, double fromS, double periodS) {
        Complex slope = slopeTransform(rank / periodS, fromS, fromS + periodS);
        double re = slope.re() - (valueAt(fromS + periodS) - valueAt(fromS));
        double scale = Math.PI * rank;
        return new Complex(slope.im() / scale, -re / scale); // division par j·π·k
    }
}
