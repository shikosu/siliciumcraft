package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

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
 * <p>{@link #arrivals} étend la même idée à un circuit entouré de mémoires à lecture
 * asynchrone, comme un processeur : la mémoire y est un retard de plus, entre son
 * adresse et sa donnée, que l'appelant ajoute selon la mémoire montée.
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

    /**
     * Mémoire à lecture asynchrone, placée hors du circuit : ses données suivent ses adresses.
     *
     * @param addressPorts ports de sortie du circuit qui donnent l'adresse
     * @param dataPorts    ports d'entrée du circuit qui reçoivent la donnée
     */
    public record AsyncMemory(List<String> addressPorts, List<String> dataPorts) {

        public AsyncMemory {
            addressPorts = List.copyOf(addressPorts);
            dataPorts = List.copyOf(dataPorts);
        }
    }

    /**
     * Dates d'arrivée au plus tard, rangées selon les mémoires traversées : le bit k du masque désigne la
     * mémoire k. Le temps d'accès des mémoires n'y est pas compté. {@link #NONE} : aucun chemin.
     */
    public static final class Arrivals {

        public static final long NONE = -1;

        private final Map<String, long[]> outputs;
        private final long[] flipFlops;
        private final long setupPs;

        private Arrivals(Map<String, long[]> outputs, long[] flipFlops, long setupPs) {
            this.outputs = outputs;
            this.flipFlops = flipFlops;
            this.setupPs = setupPs;
        }

        /** @return arrivée au plus tard sur ce port de sortie, en picosecondes */
        public long atOutput(String port, int mask) {
            return outputs.get(port)[mask];
        }

        /** @return arrivée au plus tard sur l'entrée D d'une bascule, sans son t_setup, en picosecondes */
        public long atFlipFlops(int mask) {
            return flipFlops[mask];
        }

        /** @return le plus grand t_setup des bascules, en picosecondes */
        public long setupPs() {
            return setupPs;
        }
    }

    /**
     * Arrivées d'un circuit synchrone entouré de mémoires. Les chemins partent des bascules D (t_clk→q) et
     * des entrées {@code launched}, qui changent au front d'horloge ; les autres entrées et les constantes
     * sont fixes. Les verrous ne sont pas pris en compte : l'appelant les refuse.
     *
     * @return vide si un chemin se referme sur lui-même sans bascule, mémoires comprises
     */
    public static Optional<Arrivals> arrivals(Netlist netlist, List<AsyncMemory> memories,
                                              List<String> launched) {
        List<Gate> gates = netlist.gates();
        int gateCount = gates.size();
        int masks = 1 << memories.size();
        Map<String, Wire> inputs = netlist.inputs().stream()
                .collect(Collectors.toMap(Port::name, Port::wire));
        Map<String, Wire> outputs = netlist.outputs().stream()
                .collect(Collectors.toMap(Port::name, Port::wire));

        // Nœuds du graphe : les portes, puis une « porte » par mémoire.
        int[] memoryOfWire = new int[netlist.wires().size()];
        Arrays.fill(memoryOfWire, NO_GATE);
        List<List<Wire>> reads = new ArrayList<>(gateCount + memories.size());
        for (Gate gate : gates) {
            reads.add(gate.type().isMemory() ? List.of() : gate.inputs());
        }
        for (int m = 0; m < memories.size(); m++) {
            for (String port : memories.get(m).dataPorts()) {
                memoryOfWire[inputs.get(port).index()] = gateCount + m;
            }
            reads.add(memories.get(m).addressPorts().stream().map(outputs::get).toList());
        }

        // Tri topologique (Kahn), arêtes mémoire comprises.
        int nodes = reads.size();
        int[] waitingFor = new int[nodes];
        List<List<Integer>> successors = new ArrayList<>(nodes);
        for (int n = 0; n < nodes; n++) {
            successors.add(new ArrayList<>());
        }
        for (int n = 0; n < nodes; n++) {
            for (Wire wire : reads.get(n)) {
                for (int driver : netlist.drivers(wire)) {
                    if (!gates.get(driver).type().isMemory()) {
                        successors.get(driver).add(n);
                        waitingFor[n]++;
                    }
                }
                if (memoryOfWire[wire.index()] != NO_GATE) {
                    successors.get(memoryOfWire[wire.index()]).add(n);
                    waitingFor[n]++;
                }
            }
        }

        long[][] arrival = new long[nodes][masks];
        for (long[] perMask : arrival) {
            Arrays.fill(perMask, Arrivals.NONE);
        }
        for (int g = 0; g < gateCount; g++) {
            if (gates.get(g).type() == GateType.D_FLIP_FLOP) {
                arrival[g][0] = gates.get(g).delayPs();
            }
        }
        long[] start = new long[netlist.wires().size()]; // arrivée propre aux entrées lancées
        Arrays.fill(start, Arrivals.NONE);
        launched.forEach(port -> start[inputs.get(port).index()] = 0);

        Deque<Integer> ready = new ArrayDeque<>();
        for (int n = 0; n < nodes; n++) {
            if (waitingFor[n] == 0) {
                ready.add(n);
            }
        }
        int sorted = 0;
        while (!ready.isEmpty()) {
            int n = ready.remove();
            sorted++;
            boolean memoryElement = n < gateCount && gates.get(n).type().isMemory();
            if (!memoryElement) {
                long[] latest = latest(netlist, reads.get(n), arrival, start, memoryOfWire, masks);
                for (int mask = 0; mask < masks; mask++) {
                    if (latest[mask] == Arrivals.NONE) {
                        continue;
                    }
                    if (n < gateCount) {
                        arrival[n][mask] = latest[mask] + gates.get(n).delayPs();
                    } else {
                        int through = mask | 1 << n - gateCount;
                        arrival[n][through] = Math.max(arrival[n][through], latest[mask]);
                    }
                }
            }
            for (int successor : successors.get(n)) {
                if (--waitingFor[successor] == 0) {
                    ready.add(successor);
                }
            }
        }
        if (sorted < nodes) {
            return Optional.empty();
        }

        long setupPs = 0;
        List<Wire> data = new ArrayList<>();
        for (Gate gate : gates) {
            if (gate.type() == GateType.D_FLIP_FLOP) {
                setupPs = Math.max(setupPs, gate.specs().setupTimePs());
                data.add(gate.inputs().get(0));
            }
        }
        Map<String, long[]> atOutputs = new HashMap<>();
        outputs.forEach((name, wire) -> atOutputs.put(name,
                latest(netlist, List.of(wire), arrival, start, memoryOfWire, masks)));
        return Optional.of(new Arrivals(atOutputs,
                latest(netlist, data, arrival, start, memoryOfWire, masks), setupPs));
    }

    /** @return pour chaque masque, l'arrivée la plus tardive sur ces fils */
    private static long[] latest(Netlist netlist, List<Wire> wires, long[][] arrival, long[] start,
                                 int[] memoryOfWire, int masks) {
        long[] latest = new long[masks];
        Arrays.fill(latest, Arrivals.NONE);
        for (Wire wire : wires) {
            latest[0] = Math.max(latest[0], start[wire.index()]);
            int memory = memoryOfWire[wire.index()];
            for (int mask = 0; mask < masks; mask++) {
                if (memory != NO_GATE) {
                    latest[mask] = Math.max(latest[mask], arrival[memory][mask]);
                }
                for (int driver : netlist.drivers(wire)) {
                    latest[mask] = Math.max(latest[mask], arrival[driver][mask]);
                }
            }
        }
        return latest;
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
