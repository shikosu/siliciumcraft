package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Regroupe les nœuds reliés entre eux (structure « union-find »). Chaque groupe est un arbre :
 * tout nœud pointe vers un parent, et la racine représente le groupe.
 *
 * <pre>
 *   join(1, 2), join(2, 0) :     0 ◄── 2 ◄── 1       3  (seul dans son groupe)
 * </pre>
 */
final class NodeGroups {

    private final int[] parent;

    NodeGroups(int nodeCount) {
        parent = new int[nodeCount];
        for (int i = 0; i < nodeCount; i++) {
            parent[i] = i; // au départ, chacun est sa propre racine
        }
    }

    /**
     * Relie deux nœuds.
     *
     * @return {@code false} s'ils étaient déjà dans le même groupe : ce lien ferme une boucle
     */
    boolean join(Node a, Node b) {
        int rootA = root(a.index());
        int rootB = root(b.index());
        parent[rootA] = rootB;
        return rootA != rootB;
    }

    boolean areJoined(Node a, Node b) {
        return root(a.index()) == root(b.index());
    }

    private int root(int node) {
        while (parent[node] != node) {
            parent[node] = parent[parent[node]]; // raccourcit le chemin pour les appels suivants
            node = parent[node];
        }
        return node;
    }
}
