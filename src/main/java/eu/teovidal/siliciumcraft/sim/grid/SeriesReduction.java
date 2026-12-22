package eu.teovidal.siliciumcraft.sim.grid;

import java.util.ArrayList;
import java.util.List;

/**
 * Réduction d'un réseau avant résolution : ne garde comme inconnues que les
 * <b>jonctions</b> (nœuds où est branchée une source ou une charge, et embranchements).
 *
 * <p>Deux simplifications, exactes toutes les deux :
 * <ol>
 *   <li><b>Bras morts</b> : un bout de câble qui ne mène à rien n'est parcouru par aucun
 *       courant. On l'enlève ; tout le bras est au potentiel de son point d'attache.</li>
 *   <li><b>Câbles en série</b> : les tronçons d'une ligne sans embranchement portent le
 *       même courant, donc R = R1 + R2 + … Une ligne droite de 50 câbles devient
 *       <b>une seule</b> résistance ({@code docs/03-ENERGIE.md}).</li>
 * </ol>
 *
 * <p>L'intérêt est le coût : la LU est en O(n³), donc passer de 50 nœuds à 2 divise le
 * calcul par plus de 10 000. {@link #expand} refait ensuite le chemin inverse pour
 * donner la tension et le courant de chaque câble.
 */
final class SeriesReduction {

    /**
     * Ligne de câbles entre deux jonctions.
     *
     * @param start jonction de départ
     * @param links tronçons, dans l'ordre du parcours
     * @param nodes nœud atteint après chaque tronçon ; le dernier est la jonction d'arrivée
     * @param ohms  résistance totale
     */
    record Chain(int start, List<Integer> links, List<Integer> nodes, double ohms) {

        int end() {
            return nodes.getLast();
        }

        /** @return vrai si la ligne revient à son point de départ : aucun courant n'y circule */
        boolean isLoop() {
            return start == end();
        }
    }

    private final GridNetlist netlist;
    /** Pour chaque nœud, les tronçons qui le touchent. */
    private final List<List<Integer>> linksOf = new ArrayList<>();
    /** Vrai si une source ou une charge est branchée sur le nœud. */
    private final boolean[] anchored;
    /** Nombre de tronçons encore présents autour de chaque nœud. */
    private final int[] degree;
    /** Tronçons à ignorer : bras mort retiré, ou déjà rangé dans une ligne. */
    private final boolean[] linkDone;
    /** Nœuds retirés, dans l'ordre ; {@code prunedInto} donne le voisin auquel chacun tenait. */
    private final List<Integer> pruned = new ArrayList<>();
    private final int[] prunedInto;

    private final List<Integer> junctions = new ArrayList<>();
    private final List<Chain> chains = new ArrayList<>();

    SeriesReduction(GridNetlist netlist) {
        this.netlist = netlist;
        int nodeCount = netlist.nodeCount();
        this.anchored = new boolean[nodeCount];
        this.degree = new int[nodeCount];
        this.prunedInto = new int[nodeCount];
        this.linkDone = new boolean[netlist.links().size()];

        netlist.sources().forEach(source -> anchored[source.node()] = true);
        netlist.loads().forEach(load -> anchored[load.node()] = true);
        for (int node = 0; node < nodeCount; node++) {
            linksOf.add(new ArrayList<>());
        }
        for (int i = 0; i < netlist.links().size(); i++) {
            GridNetlist.Link link = netlist.links().get(i);
            linksOf.get(link.nodeA()).add(i);
            linksOf.get(link.nodeB()).add(i);
            degree[link.nodeA()]++;
            degree[link.nodeB()]++;
        }

        pruneDeadEnds();
        mergeChains();
    }

    /** @return les nœuds conservés comme inconnues */
    List<Integer> junctions() {
        return junctions;
    }

    /** @return les lignes fusionnées entre jonctions */
    List<Chain> chains() {
        return chains;
    }

    /** Étape 1 : retire les extrémités libres, de proche en proche. */
    private void pruneDeadEnds() {
        for (int node = 0; node < netlist.nodeCount(); node++) {
            int current = node;
            // Retirer une extrémité peut en créer une nouvelle juste derrière : on remonte le bras.
            while (!anchored[current] && degree[current] == 1) {
                int link = nextLink(current);
                int neighbour = otherEnd(link, current);
                linkDone[link] = true;
                degree[current]--;
                degree[neighbour]--;
                prunedInto[current] = neighbour;
                pruned.add(current);
                current = neighbour;
            }
        }
    }

    /** Étape 2 : depuis chaque jonction, suit chaque ligne jusqu'à la jonction suivante. */
    private void mergeChains() {
        for (int node = 0; node < netlist.nodeCount(); node++) {
            if (isJunction(node)) {
                junctions.add(node);
                for (int link : linksOf.get(node)) {
                    if (!linkDone[link]) {
                        chains.add(followChain(node, link));
                    }
                }
            }
        }
    }

    /** Un nœud de passage (2 tronçons, rien de branché) n'est pas une jonction : il est fusionné. */
    private boolean isJunction(int node) {
        return anchored[node] || degree[node] >= 3;
    }

    /** Se termine toujours : chaque tour consomme un tronçon ({@code linkDone}). */
    private Chain followChain(int start, int firstLink) {
        List<Integer> links = new ArrayList<>();
        List<Integer> nodes = new ArrayList<>();
        double ohms = 0.0;
        int node = start;
        int link = firstLink;
        while (true) {
            linkDone[link] = true;
            node = otherEnd(link, node);
            links.add(link);
            nodes.add(node);
            ohms += netlist.links().get(link).ohms();
            if (isJunction(node)) {
                return new Chain(start, links, nodes, ohms);
            }
            link = nextLink(node);
        }
    }

    private int nextLink(int node) {
        for (int link : linksOf.get(node)) {
            if (!linkDone[link]) {
                return link;
            }
        }
        throw new IllegalStateException("Aucun tronçon libre au nœud " + node);
    }

    private int otherEnd(int linkIndex, int node) {
        GridNetlist.Link link = netlist.links().get(linkIndex);
        return link.nodeA() == node ? link.nodeB() : link.nodeA();
    }

    /**
     * Chemin inverse : à partir des tensions des jonctions, calcule la tension de tous les
     * nœuds et le courant de tous les tronçons.
     *
     * @param voltagesV     tension par nœud ; seules les jonctions sont remplies à l'appel
     * @param linkCurrentsA courant par tronçon (à 0 à l'appel)
     */
    void expand(double[] voltagesV, double[] linkCurrentsA) {
        for (Chain chain : chains) {
            // Loi d'Ohm sur toute la ligne (0 A pour une boucle : les deux bouts sont confondus).
            double currentA = (voltagesV[chain.start()] - voltagesV[chain.end()]) / chain.ohms();
            int from = chain.start();
            for (int i = 0; i < chain.links().size(); i++) {
                int linkIndex = chain.links().get(i);
                int to = chain.nodes().get(i);
                GridNetlist.Link link = netlist.links().get(linkIndex);
                linkCurrentsA[linkIndex] = link.nodeA() == from ? currentA : -currentA;
                if (to != chain.end()) {
                    voltagesV[to] = voltagesV[from] - currentA * link.ohms(); // chute R·I du tronçon
                }
                from = to;
            }
        }
        // Bras morts, en commençant par le dernier retiré (le plus proche du réseau).
        for (int node : pruned.reversed()) {
            voltagesV[node] = voltagesV[prunedInto[node]];
        }
    }
}
