package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;

/**
 * Levée quand le système {@code G·x = b} n'a pas de solution unique.
 *
 * <p>Exception <i>non vérifiée</i> ({@code RuntimeException}) : Java distingue les
 * exceptions vérifiées (à déclarer avec {@code throws}) des autres ; C# n'a que
 * le second modèle.
 */
public class SingularMatrixException extends RuntimeException {

    /** Cause du problème, pour afficher une aide précise dans l'éditeur. */
    public enum Kind {
        /** Un nœud ou un sous-réseau n'a aucun chemin conducteur vers la masse. */
        FLOATING_NODES,
        /** Des sources de tension forment une boucle : source en court-circuit ou en parallèle. */
        VOLTAGE_SOURCE_LOOP,
        /** Le câblage est correct, mais le calcul perd toute sa précision. */
        NUMERICAL
    }

    private final Kind kind;
    private final transient List<Node> nodes;

    /**
     * @param kind   cause
     * @param nodes  nœuds en cause (vide si le problème est purement numérique)
     * @param detail explication, ajoutée après « Matrice singulière : »
     */
    public SingularMatrixException(Kind kind, List<Node> nodes, String detail) {
        super("Matrice singulière : " + detail);
        this.kind = kind;
        this.nodes = List.copyOf(nodes);
    }

    public Kind kind() {
        return kind;
    }

    /** @return les nœuds en cause, à mettre en évidence sur le schéma */
    public List<Node> nodes() {
        return nodes;
    }
}
