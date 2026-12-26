package eu.teovidal.siliciumcraft.sim.board;

/** Ce que l'écran d'une carte posée déduit de ses mesures. Sans Minecraft, donc testé en JUnit. */
public final class BoardStatus {

    /** Alimentation minimale des circuits logiques, en volts : le seuil du voyant d'un ordinateur. */
    public static final double MIN_VCC_V = 4.5;

    /** Un cran de ralenti multiplie ou divise par ce facteur (sans unité). */
    private static final long SLOWDOWN_STEP = 10;

    /** Ce que fait la carte, du plus grave au plus normal. */
    public enum State {
        NO_CIRCUIT, REFUSED, OVERVOLTAGE, NO_POWER, COMPILING, WAITING, CONFLICT, RUNNING;

        /** @return vrai si les circuits de la carte fonctionnent */
        public boolean isRunning() {
            return this == CONFLICT || this == RUNNING;
        }
    }

    /** Unités d'affichage d'une durée, avec leur longueur en secondes. */
    public enum TimeUnit {
        SECOND(1.0), MINUTE(60.0), HOUR(3_600.0), DAY(86_400.0), YEAR(31_557_600.0);

        private final double seconds;

        TimeUnit(double seconds) {
            this.seconds = seconds;
        }
    }

    /** Une durée dans l'unité qui se lit le mieux. */
    public record Duration(double value, TimeUnit unit) {
    }

    private BoardStatus() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param hasCircuit la carte porte un plan
     * @param refused    ce plan ne peut pas fonctionner
     * @param supplyV    tension du réseau, en volts
     * @param activity   ce que fait la carte si rien de plus grave ne l'arrête
     */
    public static State state(boolean hasCircuit, boolean refused, double supplyV, State activity) {
        return state(hasCircuit, refused, supplyV, activity, BoardSupply.LOGIC_5V);
    }

    /** Comme {@link #state(boolean, boolean, double, State)}, pour une carte à l'alimentation donnée. */
    public static State state(boolean hasCircuit, boolean refused, double supplyV, State activity,
                              BoardSupply supply) {
        if (!hasCircuit) {
            return State.NO_CIRCUIT;
        }
        if (refused) {
            return State.REFUSED;
        }
        if (supplyV > supply.maxInputV()) {
            return State.OVERVOLTAGE;
        }
        return supply.outputV(supplyV) < supply.minVccV() ? State.NO_POWER : activity;
    }

    /**
     * @param current ralenti actuel
     * @param slower  vrai pour ralentir davantage
     * @return la puissance de 10 voisine, entre 1 et {@link Board#MAX_SLOWDOWN}
     */
    public static long stepSlowdown(long current, boolean slower) {
        long factor = 1;
        if (slower) {
            while (factor <= current && factor < Board.MAX_SLOWDOWN) {
                factor *= SLOWDOWN_STEP;
            }
        } else {
            while (factor * SLOWDOWN_STEP < current && factor * SLOWDOWN_STEP < Board.MAX_SLOWDOWN) {
                factor *= SLOWDOWN_STEP;
            }
        }
        return factor;
    }

    /** @return le temps réel que dure une seconde simulée avec ce ralenti */
    public static Duration realTime(long slowdown) {
        TimeUnit unit = TimeUnit.SECOND;
        for (TimeUnit candidate : TimeUnit.values()) {
            // On change d'unité à partir de deux unités : « 100 s », puis « 16,7 min ».
            if (slowdown >= 2 * candidate.seconds) {
                unit = candidate;
            }
        }
        return new Duration(slowdown / unit.seconds, unit);
    }
}
