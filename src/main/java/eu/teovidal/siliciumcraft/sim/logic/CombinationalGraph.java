package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tri topologique des portes combinatoires (algorithme de Kahn) : range les portes
 * de façon que chacune arrive <b>après</b> toutes celles qui pilotent ses entrées.
 *
 * <p>Les éléments mémoire sont exclus : ils coupent les chemins. Si le graphe
 * contient une boucle, aucun rang n'est possible pour ses portes ; l'algorithme se
 * bloque dessus, et c'est ainsi qu'on la détecte.
 *
 * @param order positions (dans {@link Netlist#gates()}) des portes combinatoires triées,
 *              sans celles qui figurent dans {@code loops}
 * @param loops boucles combinatoires, chacune dans le sens de propagation du signal
 */
record CombinationalGraph(List<Integer> order, List<List<Gate>> loops) {

    /**
     * Analyse une netlist.
     *
     * <p>Étapes :
     * <ol>
     *   <li>compter pour chaque porte ses <b>prédécesseurs</b> combinatoires ;</li>
     *   <li>placer une porte qui n'en attend plus aucun, puis décompter ses
     *       successeurs ; recommencer tant qu'il y en a une ;</li>
     *   <li>s'il reste des portes, chacune attend une autre porte restante : en
     *       remontant de prédécesseur en prédécesseur, on tombe forcément sur une
     *       boucle. On la note, on retire ses portes, et on reprend en 2.</li>
     * </ol>
     *
     * <p>Les boucles notées n'ont aucune porte en commun. Si plusieurs boucles
     * s'entrecroisent, une seule est donc signalée, les autres apparaîtront une fois
     * celle-ci corrigée (les énumérer toutes peut prendre un temps exponentiel).
     */
    static CombinationalGraph of(Netlist netlist) {
        List<Gate> gates = netlist.gates();
        boolean[] done = new boolean[gates.size()];
        int[] waitingFor = new int[gates.size()];

        // (1) nombre de prédécesseurs de chaque porte
        for (int g = 0; g < gates.size(); g++) {
            if (gates.get(g).type().isMemory()) {
                done[g] = true;
                continue;
            }
            for (int successor : netlist.readers(gates.get(g).output())) {
                waitingFor[successor]++;
            }
        }
        Deque<Integer> ready = new ArrayDeque<>();
        for (int g = 0; g < gates.size(); g++) {
            if (!done[g] && waitingFor[g] == 0) {
                ready.addLast(g);
            }
        }

        List<Integer> order = new ArrayList<>();
        List<List<Gate>> loops = new ArrayList<>();
        int firstRemaining = 0;
        while (true) {
            // (2) placer tout ce qui peut l'être
            while (!ready.isEmpty()) {
                int g = ready.removeFirst();
                done[g] = true;
                order.add(g);
                releaseSuccessors(netlist, g, done, waitingFor, ready);
            }

            // (3) reste-t-il une porte bloquée ?
            while (firstRemaining < gates.size() && done[firstRemaining]) {
                firstRemaining++;
            }
            if (firstRemaining == gates.size()) {
                return new CombinationalGraph(order, loops);
            }
            List<Integer> loop = findLoop(netlist, firstRemaining, done);
            loops.add(loop.stream().map(gates::get).toList());
            for (int g : loop) {
                done[g] = true;
            }
            for (int g : loop) {
                releaseSuccessors(netlist, g, done, waitingFor, ready);
            }
        }
    }

    /** La porte g est traitée : ses successeurs attendent une porte de moins. */
    private static void releaseSuccessors(Netlist netlist, int g, boolean[] done,
                                          int[] waitingFor, Deque<Integer> ready) {
        for (int successor : netlist.readers(netlist.gates().get(g).output())) {
            waitingFor[successor]--;
            if (!done[successor] && waitingFor[successor] == 0) {
                ready.addLast(successor);
            }
        }
    }

    /** Remonte les prédécesseurs restants depuis {@code start} jusqu'à repasser sur une porte. */
    private static List<Integer> findLoop(Netlist netlist, int start, boolean[] done) {
        List<Integer> walk = new ArrayList<>();
        Map<Integer, Integer> rank = new HashMap<>(); // porte → position dans walk
        int current = start;
        while (!rank.containsKey(current)) {
            rank.put(current, walk.size());
            walk.add(current);
            current = remainingPredecessor(netlist, current, done);
        }
        // current est vue pour la 2e fois : la boucle va de sa première visite à la fin.
        List<Integer> loop = new ArrayList<>(walk.subList(rank.get(current), walk.size()));
        Collections.reverse(loop); // on a remonté le signal, on le remet dans le bon sens
        return loop;
    }

    private static int remainingPredecessor(Netlist netlist, int g, boolean[] done) {
        for (Wire input : netlist.gates().get(g).inputs()) {
            for (int driver : netlist.drivers(input)) {
                if (!done[driver]) {
                    return driver;
                }
            }
        }
        throw new IllegalStateException("Porte bloquée sans prédécesseur restant : "
                + netlist.gates().get(g).name());
    }
}
