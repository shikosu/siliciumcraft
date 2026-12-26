package eu.teovidal.siliciumcraft.sim.analog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Netlist : les nœuds et les composants d'un circuit. Cette classe ne contient
 * aucune physique, elle ne fait que décrire la topologie ; le calcul est fait
 * par {@link MnaSolver}.
 *
 * <p>La masse (nœud 0) existe d'office. Les autres nœuds s'obtiennent par
 * {@link #addNode()}.
 */
public final class Circuit {

    private final List<Component> components = new ArrayList<>();

    /** Nombre de nœuds, masse comprise (la masse existe dès la création). */
    private int nodeCount = 1;

    /**
     * Crée un nouveau nœud.
     *
     * @return le nœud créé (indice 1, 2, 3…)
     */
    public Node addNode() {
        return new Node(nodeCount++);
    }

    /**
     * Ajoute un composant au circuit.
     *
     * <p>La méthode est générique : elle renvoie le composant <i>avec son type
     * précis</i>, ce qui permet d'écrire
     * {@code VoltageSource v = circuit.add(new VoltageSource(...))} sans
     * conversion, puis {@code solution.current(v)}. (Différence avec C# : en
     * Java les génériques sont « effacés » à la compilation, le type {@code C}
     * n'existe plus à l'exécution.)
     *
     * @param component composant à ajouter
     * @param <C>       type du composant
     * @return le même composant
     */
    public <C extends Component> C add(C component) {
        components.add(Objects.requireNonNull(component, "component"));
        return component;
    }

    /**
     * Remplace un composant, par exemple pour relier une de ses bornes ailleurs.
     *
     * @param index rang du composant, dans l'ordre d'ajout
     */
    public void replace(int index, Component component) {
        components.set(index, Objects.requireNonNull(component, "component"));
    }

    /** @return nombre de nœuds, masse comprise */
    public int nodeCount() {
        return nodeCount;
    }

    /** @return les composants, dans l'ordre d'ajout (vue non modifiable) */
    public List<Component> components() {
        return Collections.unmodifiableList(components);
    }

    /**
     * Sources de tension, dans l'ordre d'ajout. Cet ordre définit l'ordre des
     * inconnues de courant de branche dans x (voir {@link MnaSystem}), parce que
     * {@link MnaSolver} estampe les composants dans l'ordre de {@link #components()}.
     *
     * @return les sources de tension du circuit
     */
    public List<VoltageSource> voltageSources() {
        List<VoltageSource> sources = new ArrayList<>();
        for (Component component : components) {
            if (component instanceof VoltageSource source) { // filtrage de type + variable liée
                sources.add(source);
            }
        }
        return sources;
    }
}
