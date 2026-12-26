package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/** Ce qu'un appareil de mesure lit dans un circuit : une tension entre deux nœuds, ou le courant d'une source. */
public sealed interface Probe {

    /** @return la grandeur dans cette solution, en volts ou en ampères */
    double read(Solution solution, List<Component> components);

    /**
     * Tension {@code V(plus) − V(minus)}.
     *
     * @param plus  pointe positive
     * @param minus pointe négative
     */
    record Voltage(Node plus, Node minus) implements Probe {

        public Voltage {
            Objects.requireNonNull(plus, "plus");
            Objects.requireNonNull(minus, "minus");
        }

        /** Tension d'un nœud par rapport à la masse. */
        public Voltage(Node node) {
            this(node, Node.GROUND);
        }

        @Override
        public double read(Solution solution, List<Component> components) {
            return solution.voltage(plus) - solution.voltage(minus);
        }
    }

    /**
     * Courant d'une source de tension, compté entrant par sa borne + : positif dans un ampèremètre (0 V) traversé de
     * + vers −, négatif dans une alimentation qui débite.
     *
     * <p>La source est désignée par sa place et non par sa valeur : un balayage change sa tension.
     *
     * @param sourceIndex indice de la {@link VoltageSource} dans la liste des composants
     */
    record Current(int sourceIndex) implements Probe {

        @Override
        public double read(Solution solution, List<Component> components) {
            return solution.current(source(components));
        }

        /** @throws IllegalArgumentException si le composant désigné n'est pas une source de tension */
        VoltageSource source(List<Component> components) {
            if (sourceIndex < 0 || sourceIndex >= components.size()
                    || !(components.get(sourceIndex) instanceof VoltageSource source)) {
                throw new IllegalArgumentException("Pas de source de tension à l'indice " + sourceIndex);
            }
            return source;
        }
    }
}
