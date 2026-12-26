package eu.teovidal.siliciumcraft.sim;

/**
 * Regroupe des éléments reliés entre eux (structure « union-find »), numérotés de 0 à n−1. Chaque
 * groupe est un arbre : tout élément pointe vers un parent, et la racine représente le groupe.
 *
 * <pre>
 *   join(1, 2), join(2, 0) :     0 ◄── 2 ◄── 1       3  (seul dans son groupe)
 * </pre>
 *
 * Sert au solveur (nœuds reliés à la masse) et à l'éditeur (fils qui se touchent).
 */
public final class UnionFind {

    private final int[] parent;

    public UnionFind(int size) {
        parent = new int[size];
        for (int i = 0; i < size; i++) {
            parent[i] = i; // au départ, chacun est sa propre racine
        }
    }

    /**
     * Relie deux éléments.
     *
     * @return {@code false} s'ils étaient déjà dans le même groupe : ce lien ferme une boucle
     */
    public boolean join(int a, int b) {
        int rootA = root(a);
        int rootB = root(b);
        parent[rootA] = rootB;
        return rootA != rootB;
    }

    public boolean areJoined(int a, int b) {
        return root(a) == root(b);
    }

    /** @return l'élément qui représente le groupe de {@code element} */
    public int root(int element) {
        while (parent[element] != element) {
            parent[element] = parent[parent[element]]; // raccourcit le chemin pour la suite
            element = parent[element];
        }
        return element;
    }
}
