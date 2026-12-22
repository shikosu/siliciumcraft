package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Source de tension idéale : impose V(plus) − V(minus) = {@code volts}.
 *
 * <p>Elle ajoute une inconnue au système : son courant {@code i_V}, compté
 * <b>entrant par la borne +</b>. Une source qui débite dans le circuit a donc
 * un courant {@code i_V} négatif (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §3).
 *
 * @param plus  borne positive
 * @param minus borne négative
 * @param volts tension en volts (finie ; peut être négative)
 */
public record VoltageSource(Node plus, Node minus, double volts) implements Component {

    public VoltageSource {
        Objects.requireNonNull(plus, "plus");
        Objects.requireNonNull(minus, "minus");
        if (!Double.isFinite(volts)) {
            throw new IllegalArgumentException("Tension invalide (finie requise) : " + volts + " V");
        }
    }

    @Override
    public void stamp(MnaSystem system) {
        system.stampVoltageSource(plus, minus, volts);
    }
}
