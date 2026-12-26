package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Source de courant idéale : le courant {@code amps} circule <b>à l'intérieur
 * de la source</b>, du nœud {@code from} vers le nœud {@code to}. Elle prélève
 * donc du courant sur {@code from} et en injecte dans {@code to}.
 *
 * <p>Tampon (voir {@code docs/04-SIMULATION-ANALOGIQUE.md} §2) :
 * {@code b[from] -= I ; b[to] += I}.
 *
 * @param from nœud d'où le courant est prélevé
 * @param to   nœud où le courant est injecté
 * @param amps courant en ampères (fini ; peut être négatif)
 */
public record CurrentSource(Node from, Node to, double amps) implements Component {

    public CurrentSource {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (!Double.isFinite(amps)) {
            throw new IllegalArgumentException("Courant invalide (fini requis) : " + amps + " A");
        }
    }

    @Override
    public void stamp(MnaSystem system) {
        system.stampCurrentSource(from, to, amps);
    }

    @Override
    public Stress stress(Solution solution) {
        return Stress.NONE;
    }
}
