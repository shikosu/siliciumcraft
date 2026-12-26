package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Résistance idéale entre deux nœuds (non orientée : {@code a} et {@code b}
 * sont interchangeables).
 *
 * <p>Tampon, avec g = 1/R (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §2) :
 * <pre>
 *        a    b
 *   a [ +g   -g ]
 *   b [ -g   +g ]
 * </pre>
 *
 * @param a    première borne
 * @param b    seconde borne
 * @param ohms résistance en ohms (finie et strictement positive)
 */
public record Resistor(Node a, Node b, double ohms) implements Component {

    public Resistor {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        // « !(x > 0) » rejette aussi NaN, que « x <= 0 » laisserait passer.
        if (!(ohms > 0.0) || Double.isInfinite(ohms)) {
            throw new IllegalArgumentException(
                    "Résistance invalide (finie et > 0 requis) : " + ohms + " Ω");
        }
    }

    @Override
    public void stamp(MnaSystem system) {
        system.stampConductance(a, b, 1.0 / ohms);
    }

    @Override
    public Stress stress(Solution solution) {
        double voltageV = Math.abs(solution.voltage(a) - solution.voltage(b));
        double currentA = voltageV / ohms;
        return new Stress(voltageV * currentA, currentA, voltageV, 0.0);
    }
}
