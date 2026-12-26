package eu.teovidal.siliciumcraft.sim.analog;

import java.util.OptionalDouble;

/**
 * Levée quand un circuit n'a pas de point de repos où faire une analyse en petits signaux. Une courbe calculée quand
 * même serait fausse : elle décrirait un état où le circuit ne reste jamais.
 */
public class RestPointException extends RuntimeException {

    /** Cause, pour une aide précise dans l'éditeur. */
    public enum Kind {
        /** Le circuit oscille : il ne s'arrête jamais, ou s'éloigne de son point d'équilibre en oscillant. */
        OSCILLATES,
        /** Le seul équilibre trouvé est instable, comme une bille en haut d'une bosse. */
        UNSTABLE
    }

    private final Kind kind;
    private final double hertz;

    RestPointException(Kind kind, double hertz) {
        super(switch (kind) {
            case OSCILLATES -> "Pas de point de repos : le circuit oscille"
                    + (Double.isNaN(hertz) ? "." : " vers " + hertz + " Hz.");
            case UNSTABLE -> "Pas de point de repos : le seul équilibre trouvé est instable.";
        });
        this.kind = kind;
        this.hertz = hertz;
    }

    public Kind kind() {
        return kind;
    }

    /**
     * @return la fréquence à laquelle l'oscillation démarre, en hertz, quand l'équilibre permet de la calculer. Une
     *         fois établie, elle est plus lente si le circuit sature
     */
    public OptionalDouble hertz() {
        return Double.isNaN(hertz) ? OptionalDouble.empty() : OptionalDouble.of(hertz);
    }
}
