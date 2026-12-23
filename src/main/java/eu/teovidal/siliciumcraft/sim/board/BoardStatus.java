package eu.teovidal.siliciumcraft.sim.board;

/** Ce que l'écran d'une carte posée déduit de ses mesures. Sans Minecraft, donc testé en JUnit. */
public final class BoardStatus {

    /** Alimentation minimale des circuits, en volts : le seuil du voyant de la carte. */
    public static final double MIN_VCC_V = 4.5;

    /** Un cran de ralenti multiplie ou divise par ce facteur (sans unité). */
    private static final long SLOWDOWN_STEP = 10;

    /** Ce que fait la carte, du plus grave au plus normal. */
    public enum State {
        NO_CIRCUIT, REFUSED, OVERVOLTAGE, NO_POWER, COMPILING, CONFLICT, RUNNING;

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
     * @param compiled   la carte est prête à simuler
     * @param conflicts  sorties de la carte qui s'opposent à une autre sur un bus
     * @param supplyV    tension du réseau, en volts
     */
    public static State state(boolean hasCircuit, boolean refused, boolean compiled, int conflicts,
                              double supplyV) {
        if (!hasCircuit) {
            return State.NO_CIRCUIT;
        }
        if (refused) {
            return State.REFUSED;
        }
        if (supplyV > Regulator.MAX_INPUT_V) {
            return State.OVERVOLTAGE;
        }
        if (Regulator.outputV(supplyV) < MIN_VCC_V) {
            return State.NO_POWER;
        }
        return !compiled ? State.COMPILING : conflicts > 0 ? State.CONFLICT : State.RUNNING;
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
