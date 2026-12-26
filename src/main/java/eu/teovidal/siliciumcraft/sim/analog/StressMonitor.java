package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;

/**
 * Suit l'échauffement de chaque composant pendant une simulation transitoire, et repère celui qui
 * grille (voir {@link Ratings}).
 *
 * <p>L'aperçu de l'éditeur tourne souvent au ralenti, comme un oscilloscope réglé sur des
 * microsecondes. Pendant ce temps, un vrai composant continuerait de chauffer. {@link #hold} ajoute
 * donc la chaleur du temps réel écoulé, mais seulement pour la charge qui <b>persiste</b> : la plus
 * petite des moyennes sur les deux dernières fenêtres de temps. Une pointe unique ne compte ainsi que
 * pour sa vraie durée.
 *
 * <p>Chaque fenêtre dure autant que toutes les précédentes réunies. Un signal lent, dont la période
 * dépasse la première fenêtre, finit donc toujours par tenir plusieurs fois dans les suivantes, et
 * la moyenne tend vers la bonne valeur.
 */
public final class StressMonitor {

    /** Marge sur la fin d'une fenêtre, pour les arrondis de la somme des pas (sans unité). */
    private static final double ROUNDING = 1.0e-9;

    private final List<Ratings> ratings;
    private final double[] heat;
    private final Stress[] peak;

    // ---- Charge moyenne par fenêtre --------------------------------------------------
    private final double[] windowSum;
    private final double[] lastMean;
    private final double[] persistent;
    /** Temps écoulé dans la fenêtre en cours, durée de cette fenêtre, et temps depuis le début. */
    private double windowS;
    private double windowLengthS;
    private double totalS;

    private int destroyed = -1;

    /**
     * @param ratings      limites des composants, dans l'ordre du circuit
     * @param firstWindowS durée de la première fenêtre de mesure, en secondes
     */
    public StressMonitor(List<Ratings> ratings, double firstWindowS) {
        this.windowLengthS = firstWindowS;
        this.ratings = new ArrayList<>(ratings);
        int count = ratings.size();
        this.heat = new double[count];
        this.peak = new Stress[count];
        Arrays.fill(peak, Stress.NONE);
        this.windowSum = new double[count];
        this.lastMean = new double[count];
        this.persistent = new double[count];
    }

    /**
     * Ajoute un pas de simulation.
     *
     * @param components composants dans leur état à la fin du pas
     * @param solution   solution à la fin du pas
     * @param durationS  durée du pas, en secondes
     */
    public void record(List<Component> components, Solution solution, double durationS) {
        windowS += durationS;
        for (int i = 0; i < heat.length; i++) {
            Ratings limits = ratings.get(i);
            if (limits == Ratings.NONE) {
                continue;
            }
            Stress stress = components.get(i).stress(solution);
            peak[i] = peak[i].max(stress);
            double load = limits.load(stress);
            windowSum[i] += load * durationS;
            warm(i, load, durationS);
            if (limits.breaksDown(stress)) {
                destroy(i);
            }
        }
        totalS += durationS;
        if (windowS >= windowLengthS * (1.0 - ROUNDING)) {
            endWindow();
        }
    }

    /** Termine une fenêtre de mesure de la charge moyenne. */
    private void endWindow() {
        for (int i = 0; i < heat.length; i++) {
            double mean = windowSum[i] / windowS;
            persistent[i] = Math.min(mean, lastMean[i]);
            lastMean[i] = mean;
            windowSum[i] = 0.0;
        }
        windowS = 0.0;
        windowLengthS = totalS;
    }

    /**
     * Change les limites des composants en gardant leur chaleur, quand un réglage change en cours de
     * simulation. Les charges moyennes déjà mesurées sont oubliées : elles étaient celles de l'ancien circuit.
     *
     * @param changed      nouvelles limites, dans le même ordre et en même nombre
     * @param firstWindowS durée de la première fenêtre de mesure, en secondes
     */
    public void rerate(List<Ratings> changed, double firstWindowS) {
        if (changed.size() != heat.length) {
            throw new IllegalArgumentException(changed.size() + " limites pour " + heat.length);
        }
        for (int i = 0; i < heat.length; i++) {
            ratings.set(i, changed.get(i));
            windowSum[i] = 0.0;
            lastMean[i] = 0.0;
            persistent[i] = 0.0;
        }
        windowS = 0.0;
        totalS = 0.0;
        windowLengthS = firstWindowS;
    }

    /**
     * Prolonge la charge persistante pendant une durée qui n'a pas été simulée, en secondes.
     *
     * <p>Réservé à l'aperçu ({@link #rerate} après un réglage changé). Sur une carte posée, une pointe
     * de démarrage serait étirée des milliers de fois, et une surcharge coupée continuerait de chauffer.
     */
    public void hold(double durationS) {
        for (int i = 0; i < heat.length; i++) {
            warm(i, persistent[i], durationS);
        }
    }

    /** Solution exacte de dx/dt = (charge − x)/τ pour une charge constante. */
    private void warm(int i, double load, double durationS) {
        heat[i] += (load - heat[i]) * -Math.expm1(-durationS / ratings.get(i).thermalTimeS());
        if (heat[i] >= Ratings.DESTRUCTION) {
            destroy(i);
        }
    }

    /** Si plusieurs composants meurent au même pas, on retient le plus chaud. */
    private void destroy(int i) {
        if (destroyed < 0 || heat[i] > heat[destroyed]) {
            destroyed = i;
        }
    }

    /** Retire un composant détruit : les autres continuent d'être suivis. */
    public void disconnect(int index) {
        ratings.set(index, Ratings.NONE);
        heat[index] = 0.0;
        windowSum[index] = 0.0;
        lastMean[index] = 0.0;
        persistent[index] = 0.0;
        destroyed = -1;
    }

    /** @return les échauffements des composants qui ont des limites, dans l'ordre du circuit */
    public List<Double> heats() {
        List<Double> values = new ArrayList<>();
        for (int i = 0; i < heat.length; i++) {
            if (ratings.get(i) != Ratings.NONE) {
                values.add(heat[i]);
            }
        }
        return values;
    }

    /**
     * Reprend les échauffements rendus par {@link #heats}.
     *
     * @throws IllegalArgumentException s'ils ne correspondent pas à ce circuit
     */
    public void restoreHeats(List<Double> values) {
        if (values.size() != heats().size()) {
            throw new IllegalArgumentException(values.size() + " échauffements pour " + heats().size());
        }
        int used = 0;
        for (int i = 0; i < heat.length; i++) {
            if (ratings.get(i) != Ratings.NONE) {
                double value = values.get(used++);
                if (!(value >= 0.0) || Double.isInfinite(value)) {
                    throw new IllegalArgumentException("Échauffement invalide : " + value);
                }
                heat[i] = value;
            }
        }
    }

    /** @return vrai si un composant est au-delà de sa limite permanente : il finira par griller */
    public boolean isOverheating() {
        for (double value : heat) {
            if (value > 1.0) {
                return true;
            }
        }
        return false;
    }

    /** @return l'échauffement x : 1 à la limite permanente, 2 à la destruction (sans unité) */
    public double heat(int index) {
        return heat[index];
    }

    /** @return le composant détruit ; la simulation n'a alors plus de sens */
    public OptionalInt destroyed() {
        return destroyed < 0 ? OptionalInt.empty() : OptionalInt.of(destroyed);
    }

    /** @return ce qui a le plus dépassé les limites de ce composant depuis le début */
    public Ratings.Excess worst(int index) {
        return ratings.get(index).worst(peak[index]);
    }
}
