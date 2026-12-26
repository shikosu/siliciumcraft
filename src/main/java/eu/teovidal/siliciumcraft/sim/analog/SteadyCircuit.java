package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Un circuit en régime continu, avec ses condensateurs, ses bobines et ses relais, que {@link MnaSolver#solveDc}
 * refuse. Chacun est remplacé par les résistances de {@link ReactiveComponent#steady}.
 *
 * <p>Il garde son dernier point de fonctionnement : une nouvelle résolution, après un petit changement, repart de là.
 * L'indice d'un composant est celui de la liste de départ ; la première résistance d'un composant remplacé prend sa
 * place, et les suivantes vont à la fin.
 */
final class SteadyCircuit {

    /** Passages permis par relais pour que toutes les armatures trouvent leur place ; au-delà, l'une vibre. */
    private static final int PASSES_PER_RELAY = 4;

    /** Conductance qui tient fermement un nœud, en siemens : bien plus que tout gain d'un composant. */
    private static final double HOLDING_S = 1.0e6;

    private final int nodeCount;
    private List<Component> components;
    /** Composants d'origine à mémoire, et la position de leurs résistances après la première. */
    private final Map<Integer, ReactiveComponent> reactive = new HashMap<>();
    private final Map<Integer, Integer> extras = new HashMap<>();
    private final int originalSize;

    SteadyCircuit(int nodeCount, List<Component> originals) {
        this.nodeCount = nodeCount;
        this.originalSize = originals.size();
        this.components = new ArrayList<>(originals);
        for (int i = 0; i < originalSize; i++) {
            if (originals.get(i) instanceof ReactiveComponent component) {
                List<Resistor> resistors = component.steady();
                reactive.put(i, component);
                extras.put(i, components.size());
                components.set(i, resistors.getFirst());
                components.addAll(resistors.subList(1, resistors.size()));
            }
        }
    }

    /** @return les composants tels que le solveur les voit, modifiables : les sources et résistances d'un balayage */
    List<Component> components() {
        return components;
    }

    /** @return une copie indépendante, au même point de fonctionnement */
    SteadyCircuit copy() {
        SteadyCircuit copy = new SteadyCircuit(nodeCount, List.of(), originalSize);
        copy.restore(this);
        return copy;
    }

    private SteadyCircuit(int nodeCount, List<Component> components, int originalSize) {
        this.nodeCount = nodeCount;
        this.components = components;
        this.originalSize = originalSize;
    }

    /** Reprend l'état d'une copie faite plus tôt. */
    void restore(SteadyCircuit saved) {
        components = new ArrayList<>(saved.components);
        reactive.clear();
        reactive.putAll(saved.reactive);
        extras.clear();
        extras.putAll(saved.extras);
    }

    /**
     * Résout le circuit. Le point de fonctionnement et les armatures ne changent que si le calcul aboutit.
     *
     * @param start tensions d'où part le repli par mise sous tension, ou {@code null} pour partir de 0 V
     * @throws NonConvergenceException si aucune des deux méthodes ne converge
     * @throws SingularMatrixException si le circuit n'a pas de solution unique
     * @throws RestPointException      si un relais se coupe lui-même sans fin
     */
    Solution solve(Solution start, Runnable beforeIteration) {
        return settleArmatures(start, beforeIteration, false);
    }

    /** Comme {@link #solve}, mais sans essayer Newton seul : la solution est celle où le circuit glisse depuis là. */
    Solution solveSliding(Solution start, Runnable beforeIteration) {
        return settleArmatures(start, beforeIteration, true);
    }

    private Solution settleArmatures(Solution start, Runnable beforeIteration, boolean sliding) {
        SteadyCircuit before = copy();
        try {
            Solution from = start;
            for (int pass = 0; pass <= PASSES_PER_RELAY * reactive.size(); pass++) {
                Solution solution = solveFrozen(from, beforeIteration, sliding);
                if (!moveArmatures(solution)) {
                    return solution;
                }
                from = solution;
            }
        } catch (RuntimeException failure) {
            restore(before);
            throw failure;
        }
        restore(before);
        throw new RestPointException(RestPointException.Kind.OSCILLATES, Double.NaN);
    }

    private Solution solveFrozen(Solution start, Runnable beforeIteration, boolean sliding) {
        List<VoltageSource> sources = sourcesOf(components);
        if (!sliding) {
            try {
                List<Component> attempt = new ArrayList<>(components);
                Solution solution = MnaSolver.solve(nodeCount, attempt, sources, MnaSolver.DC_TIME_STEP_S, 0.0,
                        beforeIteration);
                components = attempt;
                return solution;
            } catch (NonConvergenceException cycling) {
                // Repli ci-dessous.
            }
        }
        List<Component> attempt = new ArrayList<>(components);
        Solution solution = MnaSolver.solveByPowerUp(nodeCount, attempt, sources, MnaSolver.DC_TIME_STEP_S, 0.0,
                start == null ? MnaSolver.unpowered(nodeCount) : start, beforeIteration);
        components = attempt;
        return solution;
    }

    /** @return vrai si au moins une armature a changé de côté */
    private boolean moveArmatures(Solution solution) {
        boolean moved = false;
        for (Map.Entry<Integer, ReactiveComponent> entry : reactive.entrySet()) {
            if (entry.getValue() instanceof Relay relay) {
                Relay at = relay.settled(solution).armatureAtRest();
                if (at.contact() != relay.contact()) {
                    List<Resistor> resistors = at.steady();
                    components.set(entry.getKey(), resistors.getFirst());
                    for (int k = 1; k < resistors.size(); k++) {
                        components.set(extras.get(entry.getKey()) + k - 1, resistors.get(k));
                    }
                    moved = true;
                }
                entry.setValue(at);
            }
        }
        return moved;
    }

    static List<VoltageSource> sourcesOf(List<Component> components) {
        return components.stream().filter(VoltageSource.class::isInstance).map(VoltageSource.class::cast).toList();
    }

    /**
     * Le circuit peut-il rester à son dernier point de fonctionnement ? Entre les deux états d'une bascule, il existe
     * toujours un troisième équilibre, que rien ne tient : la moindre variation l'en éloigne.
     *
     * <p>Imaginons un condensateur sur chaque nœud, comme les capacités parasites d'un vrai montage. Le nombre de
     * modes qui s'éloignent sans osciller est impair exactement quand le déterminant de G change de signe entre le
     * circuit réel et le même circuit aux nœuds fermement tenus.
     *
     * @return faux si cet équilibre ne tient pas
     */
    boolean isHoldable() {
        if (components.stream().noneMatch(NonlinearComponent.class::isInstance)) {
            return true;
        }
        try {
            return determinantSign(0.0) == determinantSign(HOLDING_S);
        } catch (SingularMatrixException atTheEdge) {
            return false; // juste au bord du basculement
        }
    }

    private int determinantSign(double holdingS) {
        List<VoltageSource> sources = sourcesOf(components);
        MnaSystem system = new MnaSystem(nodeCount, sources, MnaSolver.DC_TIME_STEP_S, 0.0);
        for (Component component : components) {
            component.stamp(system);
        }
        if (holdingS > 0.0) {
            system.stampDamping(holdingS, MnaSolver.unpowered(nodeCount));
        }
        double[][] matrix = system.matrix();
        int[] rowOrder = MnaSolver.factor(matrix);
        boolean negative = false;
        for (int k = 0; k < rowOrder.length; k++) {
            negative ^= matrix[k][k] < 0.0;
            // Chaque échange de deux lignes change le signe ; on remet l'ordre en place pour les compter.
            while (rowOrder[k] != k) {
                int other = rowOrder[k];
                rowOrder[k] = rowOrder[other];
                rowOrder[other] = other;
                negative = !negative;
            }
        }
        return negative ? -1 : 1;
    }

    /** @return les composants de départ, dans leur ordre, linéarisés et à l'équilibre dans cette solution */
    List<Component> settled(Solution solution) {
        List<Component> rest = new ArrayList<>(components.subList(0, originalSize));
        reactive.forEach((index, component) -> rest.set(index, component.settled(solution)));
        return rest;
    }
}
