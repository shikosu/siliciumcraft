package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Limites d'un composant (« absolute maximum ratings » d'une fiche technique). Une limite infinie
 * n'existe pas.
 *
 * <p>Deux façons de mourir. La <b>chaleur</b> est lente : l'échauffement x suit la charge avec une
 * constante de temps τ, comme la tension d'un circuit RC.
 * <pre>
 *   charge = max(P / P_max, (I / I_max)²)        dx/dt = (charge − x) / τ
 * </pre>
 * À x = 1, le composant est à sa limite permanente. Il grille à x = {@link #DESTRUCTION}. Un
 * dépassement de <b>tension</b>, lui, claque l'isolant ou la jonction immédiatement.
 *
 * @param powerW       puissance maximale permanente, en watts
 * @param currentA     courant maximal permanent, en ampères
 * @param voltageV     tension maximale, en volts
 * @param controlV     tension de commande maximale, en volts
 * @param thermalTimeS constante de temps thermique τ, en secondes
 */
public record Ratings(double powerW, double currentA, double voltageV, double controlV,
                      double thermalTimeS) {

    /** Échauffement qui détruit le composant, en multiple de sa limite permanente (sans unité). */
    public static final double DESTRUCTION = 2.0;

    public static final Ratings NONE = new Ratings(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
            Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1.0);

    public Ratings {
        if (!(powerW > 0.0 && currentA > 0.0 && voltageV > 0.0 && controlV > 0.0
                && thermalTimeS > 0.0)) {
            throw new IllegalArgumentException("Limites invalides (toutes > 0 requises)");
        }
    }

    /** Grandeur dépassée. */
    public enum Quantity {
        POWER("W"), CURRENT("A"), VOLTAGE("V"), CONTROL_VOLTAGE("V");

        private final String unit;

        Quantity(String unit) {
            this.unit = unit;
        }

        public String unit() {
            return unit;
        }

        /** @return {@code true} pour un claquage, {@code false} pour une surchauffe */
        public boolean isBreakdown() {
            return this == VOLTAGE || this == CONTROL_VOLTAGE;
        }
    }

    /** Dépassement qui a détruit un composant : la valeur atteinte et la limite, en unités SI. */
    public record Excess(Quantity quantity, double value, double limit) {
    }

    /** @return la charge thermique : 1 à la limite permanente (sans unité) */
    public double load(Stress stress) {
        double currentRatio = stress.currentA() / currentA;
        return Math.max(stress.powerW() / powerW, currentRatio * currentRatio);
    }

    /** @return {@code true} si une tension dépasse sa limite */
    public boolean breaksDown(Stress stress) {
        return stress.voltageV() > voltageV || stress.controlV() > controlV;
    }

    /** @return {@code true} si ces contraintes, maintenues, finissent par détruire le composant */
    public boolean isDestroyedBy(Stress stress) {
        return breaksDown(stress) || load(stress) >= DESTRUCTION;
    }

    /** @return la grandeur la plus gênante dans ces contraintes */
    public Excess worst(Stress stress) {
        if (stress.controlV() > controlV) {
            return new Excess(Quantity.CONTROL_VOLTAGE, stress.controlV(), controlV);
        }
        if (stress.voltageV() > voltageV) {
            return new Excess(Quantity.VOLTAGE, stress.voltageV(), voltageV);
        }
        double currentRatio = stress.currentA() / currentA;
        return stress.powerW() / powerW >= currentRatio * currentRatio
                ? new Excess(Quantity.POWER, stress.powerW(), powerW)
                : new Excess(Quantity.CURRENT, stress.currentA(), currentA);
    }
}
