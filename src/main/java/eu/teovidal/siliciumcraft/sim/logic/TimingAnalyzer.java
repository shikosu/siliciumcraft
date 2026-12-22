package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Analyse temporelle statique : cherche le chemin le plus lent entre deux éléments
 * mémoire, ou depuis une entrée, ou vers une sortie. « Statique » veut dire sans
 * simuler : seuls comptent les retards, pas les valeurs.
 *
 * <p>Principe : la <b>date d'arrivée</b> d'une porte est l'instant où sa sortie est
 * stable au plus tard. En parcourant les portes dans l'ordre topologique
 * ({@link CombinationalGraph}), les entrées sont toujours connues avant la sortie :
 * <pre>
 *   arrivée(porte)   = max(arrivée des entrées) + t_pd
 *   arrivée(bascule) = t_clk→q         arrivée(port d'entrée) = 0
 * </pre>
 *
 * <p>Simplifications : toutes les bascules reçoivent l'horloge au même instant
 * (le retard d'une horloge passant par des portes est ignoré), et un verrou coupe
 * le chemin comme une bascule, même s'il est transparent.
 */
public final class TimingAnalyzer {

    /** Marque un chemin qui ne vient d'aucune porte (port d'entrée ou constante). */
    private static final int NO_GATE = -1;

    private TimingAnalyzer() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param netlist netlist à analyser
     * @return le chemin critique, c'est-à-dire celui qui maximise
     *         {@code t_clk→q + t_critique + t_setup} et fixe donc f_max
     * @throws CombinationalLoopException si la netlist contient une boucle combinatoire
     */
    public static TimingReport analyze(Netlist netlist) {
        CombinationalGraph graph = CombinationalGraph.of(netlist);
        if (!graph.loops().isEmpty()) {
            throw new CombinationalLoopException(
                    new DesignWarning.CombinationalLoop(graph.loops().get(0)));
        }

        List<Gate> gates = netlist.gates();
        long[] arrivalPs = new long[gates.size()];
        int[] previous = new int[gates.size()]; // porte précédente sur le chemin le plus lent

        // (1) départs : la sortie d'un élément mémoire est stable t_clk→q après l'horloge
        for (int g = 0; g < gates.size(); g++) {
            previous[g] = NO_GATE;
            if (gates.get(g).type().isMemory()) {
                arrivalPs[g] = gates.get(g).delayPs();
            }
        }

        // (2) propagation dans l'ordre topologique
        for (int g : graph.order()) {
            int latest = latestDriver(netlist, gates.get(g).inputs(), arrivalPs);
            previous[g] = latest;
            arrivalPs[g] = arrivalPs(latest, arrivalPs) + gates.get(g).delayPs();
        }

        // (3) arrivées : on garde la plus tardive, t_setup compris
        long worstPs = 0;
        int worstEnd = NO_GATE;
        Optional<Gate> capture = Optional.empty();
        for (Port output : netlist.outputs()) {
            int latest = latestDriver(netlist, List.of(output.wire()), arrivalPs);
            if (arrivalPs(latest, arrivalPs) > worstPs) {
                worstPs = arrivalPs(latest, arrivalPs);
                worstEnd = latest;
            }
        }
        for (Gate gate : gates) {
            if (!gate.type().isMemory()) {
                continue;
            }
            int latest = latestDriver(netlist, dataInputs(gate), arrivalPs);
            long totalPs = arrivalPs(latest, arrivalPs) + gate.specs().setupTimePs();
            if (totalPs > worstPs) {
                worstPs = totalPs;
                worstEnd = latest;
                capture = Optional.of(gate);
            }
        }
        return tracePath(gates, previous, worstEnd, capture);
    }

    /** Remonte le chemin de la dernière porte jusqu'au départ, puis le remet à l'endroit. */
    private static TimingReport tracePath(List<Gate> gates, int[] previous, int end,
                                          Optional<Gate> capture) {
        List<Gate> path = new ArrayList<>();
        int current = end;
        while (current != NO_GATE && !gates.get(current).type().isMemory()) {
            path.add(gates.get(current));
            current = previous[current];
        }
        Collections.reverse(path);
        Optional<Gate> launch = current == NO_GATE ? Optional.empty() : Optional.of(gates.get(current));
        return new TimingReport(launch, path, capture);
    }

    /** @return la porte dont la sortie arrive le plus tard sur ces fils, ou {@link #NO_GATE} */
    private static int latestDriver(Netlist netlist, List<Wire> wires, long[] arrivalPs) {
        int latest = NO_GATE;
        for (Wire wire : wires) {
            for (int driver : netlist.drivers(wire)) {
                if (latest == NO_GATE || arrivalPs[driver] > arrivalPs[latest]) {
                    latest = driver;
                }
            }
        }
        return latest;
    }

    private static long arrivalPs(int gate, long[] arrivalPs) {
        return gate == NO_GATE ? 0 : arrivalPs[gate];
    }

    /** Entrées soumises à t_setup : D pour un verrou D ou une bascule (pas l'horloge), S et R. */
    private static List<Wire> dataInputs(Gate gate) {
        return switch (gate.type()) {
            case D_LATCH, D_FLIP_FLOP -> List.of(gate.inputs().get(0));
            case SR_LATCH -> gate.inputs();
            case BUFFER, NOT, NAND, NOR, AND, OR, XOR, XNOR, TRI_STATE -> List.of();
        };
    }
}
