package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compile un {@link LogicCircuit} en {@link Netlist} : chaque sous-circuit est
 * remplacé par une copie de son contenu, jusqu'à n'avoir plus que des portes
 * (l'« élaboration » d'un synthétiseur VHDL).
 *
 * <p>Relier un port d'un sous-circuit à un fil du parent, c'est décider que les
 * deux ne font qu'<b>un seul fil</b>. L'aplatissement consiste donc à construire,
 * pour chaque copie, une table « fil local → fil aplati ».
 *
 * <p>Si un sous-circuit expose un même signal interne sur deux ports reliés à deux
 * fils du parent, ces deux fils sont <b>fusionnés</b> en un nœud (simple dérivation) ;
 * de même s'il relie directement une entrée à une sortie (du pur câblage). Deux sources
 * réunies ainsi sont un court-circuit, refusé.
 *
 * <p>Les portes d'une puce de silicium prennent les caractéristiques de la gravure, sauf celles qui
 * pilotent une broche : hors de la puce, elles chargent une piste de circuit imprimé, dont la capacité est
 * celle d'un montage discret.
 */
public final class NetlistCompiler {

    /** Profondeur maximale de la hiérarchie (docs/10, « Sécurité multijoueur »). */
    public static final int MAX_DEPTH = 32;

    /**
     * Nombre maximal d'éléments aplatis (fils, ports, portes, sous-circuits). Sans ce plafond,
     * 30 niveaux contenant chacun deux copies du suivant donneraient 2^30 copies à
     * partir d'un design minuscule, et le serveur manquerait de mémoire.
     */
    public static final int MAX_ELEMENTS = 500_000;

    /** Circuits instanciables, rangés par nom. */
    private final Map<String, LogicCircuit> library = new HashMap<>();

    /** Circuits en cours d'expansion, du circuit principal au plus imbriqué. */
    private final Deque<String> openCircuits = new ArrayDeque<>();

    private final List<Wire> wires = new ArrayList<>();
    private final List<Constant> constants = new ArrayList<>();
    private final List<Gate> gates = new ArrayList<>();
    private int elementCount;

    /**
     * Puce de silicium rencontrée.
     *
     * @param pins indices aplatis des fils reliés à ses broches
     */
    private record Die(GateScale scale, Set<Integer> pins) {
    }

    private final List<Die> dies = new ArrayList<>();
    /** Pour chaque porte, l'indice de sa puce dans {@link #dies}, ou {@link #DISCRETE}. */
    private final List<Integer> dieOfGate = new ArrayList<>();
    private static final int DISCRETE = -1;

    /** Fusions de fils : indice d'un fil aplati → indice plus petit du même nœud. */
    private final Map<Integer, Integer> mergedInto = new HashMap<>();

    /** Fusions nées d'un passage direct d'une entrée à une sortie : fil fusionné → chemin de la copie. */
    private final Map<Wire, String> passThroughs = new LinkedHashMap<>();

    private NetlistCompiler(Collection<LogicCircuit> circuits) {
        for (LogicCircuit circuit : circuits) {
            if (library.put(circuit.name(), circuit) != null) { // put() renvoie l'ancienne valeur
                throw new InvalidCircuitException(
                        "Deux circuits de la bibliothèque portent le même nom : « " + circuit.name() + " »");
            }
        }
    }

    /**
     * Aplatit et valide un circuit.
     *
     * <p>Les fils du circuit principal gardent leur nom et leur indice : un
     * {@link Wire} obtenu de {@code top} peut servir tel quel avec la netlist.
     *
     * @param top     circuit principal
     * @param library circuits disponibles comme sous-circuits, de noms tous différents
     * @return la netlist
     * @throws InvalidCircuitException si le circuit est mal construit (message explicite)
     */
    public static Netlist compile(LogicCircuit top, Collection<LogicCircuit> library) {
        NetlistCompiler compiler = new NetlistCompiler(library);
        // Le circuit principal n'a pas de parent : aucun de ses ports n'est relié.
        compiler.expand(top, "", Map.of(), DISCRETE);
        return compiler.buildNetlist(top);
    }

    /** Compile un circuit qui est lui-même une puce de silicium, ou l'intérieur d'une puce. */
    public static Netlist compile(LogicCircuit top, Collection<LogicCircuit> library, GateScale scale) {
        if (scale.equals(GateScale.NONE)) {
            return compile(top, library);
        }
        NetlistCompiler compiler = new NetlistCompiler(library);
        // Le circuit principal est recopié en premier : ses fils gardent leur indice.
        compiler.dies.add(new Die(scale, Stream.concat(top.inputs().stream(), top.outputs().stream())
                .map(port -> port.wire().index()).collect(Collectors.toSet())));
        compiler.expand(top, "", Map.of(), 0);
        return compiler.buildNetlist(top);
    }

    /** Compile un circuit qui ne contient aucun sous-circuit. */
    public static Netlist compile(LogicCircuit top) {
        return compile(top, List.of());
    }

    /**
     * Construit la netlist. Les fusions ne sont connues qu'à la fin de l'expansion :
     * c'est donc ici qu'on remplace chaque fil par le représentant de son nœud.
     */
    private Netlist buildNetlist(LogicCircuit top) {
        List<Wire> nodes = wires.stream().map(this::node).toList();
        rejectShorts(top);
        List<Set<Integer>> pinNodes = dies.stream().map(die -> die.pins().stream()
                .map(pin -> nodes.get(pin).index()).collect(Collectors.toSet())).toList();
        List<Gate> nodeGates = new ArrayList<>(gates.size());
        for (int g = 0; g < gates.size(); g++) {
            Gate gate = gates.get(g);
            Wire output = node(gate.output());
            int die = dieOfGate.get(g);
            GateSpecs specs = die == DISCRETE || pinNodes.get(die).contains(output.index())
                    ? gate.specs() : dies.get(die).scale().apply(gate.specs());
            nodeGates.add(new Gate(gate.name(), gate.type(), specs, output,
                    gate.inputs().stream().map(this::node).toList()));
        }
        return new Netlist(wires, onNodes(top.inputs()), onNodes(top.outputs()),
                constants.stream().map(c -> new Constant(node(c.wire()), c.value())).toList(),
                nodeGates, nodes);
    }

    /**
     * Un sous-circuit qui relie une entrée à une sortie soude deux fils du parent : s'ils avaient chacun
     * leur source (entrée du circuit ou constante), c'est le court-circuit que l'on refuse aussi quand il
     * est dessiné sur une seule feuille. Deux portes en conflit, elles, se voient à la simulation.
     */
    private void rejectShorts(LogicCircuit top) {
        if (passThroughs.isEmpty()) {
            return;
        }
        Map<Wire, String> welded = new HashMap<>();
        passThroughs.forEach((wire, path) -> welded.put(node(wire), path));
        Set<Wire> sourced = new HashSet<>();
        Stream.concat(top.inputs().stream().map(Port::wire), constants.stream().map(Constant::wire))
                .map(this::node).forEach(wire -> {
                    if (!sourced.add(wire) && welded.containsKey(wire)) {
                        String path = welded.get(wire);
                        throw new InvalidCircuitException("Court-circuit à travers « " + path + " »",
                                InvalidCircuitException.Fault.SHORT, path);
                    }
                });
    }

    private List<Port> onNodes(List<Port> ports) {
        return ports.stream().map(port -> new Port(port.name(), node(port.wire()))).toList();
    }

    /** @return le représentant du nœud d'un fil aplati (structure « union-find ») */
    private Wire node(Wire wire) {
        int index = wire.index();
        while (mergedInto.containsKey(index)) {
            int next = mergedInto.get(index);
            Integer afterNext = mergedInto.get(next);
            if (afterNext != null) {
                mergedInto.put(index, afterNext); // raccourcit le chemin pour les appels suivants
            }
            index = next;
        }
        return wires.get(index);
    }

    /** Relie deux fils aplatis. Le plus petit indice gagne : le circuit principal est prioritaire. */
    private void merge(Wire first, Wire second) {
        int a = node(first).index();
        int b = node(second).index();
        if (a != b) {
            mergedInto.put(Math.max(a, b), Math.min(a, b));
        }
    }

    /**
     * Recopie un circuit dans la netlist, puis ses sous-circuits (appel récursif).
     *
     * @param circuit     circuit à recopier
     * @param prefix      chemin ajouté devant les noms, par ex. {@code "fa0/"}
     * @param connections nom de port → fil <b>aplati</b> du parent
     * @param die         puce de silicium qui contient ce circuit, ou {@link #DISCRETE}
     */
    private void expand(LogicCircuit circuit, String prefix, Map<String, Wire> connections, int die) {
        checkHierarchy(circuit, prefix.isEmpty() ? "" : prefix.substring(0, prefix.length() - 1));
        openCircuits.addLast(circuit.name());

        Wire[] flatWires = mapWires(circuit, prefix, connections);

        for (Constant constant : circuit.constants()) {
            constants.add(new Constant(flatWires[constant.wire().index()], constant.value()));
        }
        for (Gate gate : circuit.gates()) {
            List<Wire> inputs = gate.inputs().stream().map(wire -> flatWires[wire.index()]).toList();
            gates.add(new Gate(prefix + gate.name(), gate.type(), gate.specs(),
                    flatWires[gate.output().index()], inputs));
            dieOfGate.add(die);
        }
        for (Subcircuit subcircuit : circuit.subcircuits()) {
            LogicCircuit child = findChild(circuit, subcircuit);
            Map<String, Wire> childConnections = new HashMap<>();
            subcircuit.connections().forEach(
                    (portName, wire) -> childConnections.put(portName, flatWires[wire.index()]));
            int childDie = die;
            if (die == DISCRETE && !subcircuit.scale().equals(GateScale.NONE)) {
                childDie = dies.size();
                dies.add(new Die(subcircuit.scale(), childConnections.values().stream()
                        .map(Wire::index).collect(Collectors.toSet())));
            }
            expand(child, prefix + subcircuit.name() + LogicCircuit.HIERARCHY_SEPARATOR,
                    childConnections, childDie);
        }

        openCircuits.removeLast();
    }

    /** Refuse la récursion, une hiérarchie trop profonde et un design trop gros. */
    private void checkHierarchy(LogicCircuit circuit, String path) {
        if (openCircuits.contains(circuit.name())) {
            throw new InvalidCircuitException("Récursion interdite, un circuit se contient lui-même : "
                    + String.join(" → ", openCircuits) + " → " + circuit.name(),
                    InvalidCircuitException.Fault.HIERARCHY, path);
        }
        if (openCircuits.size() >= MAX_DEPTH) {
            throw new InvalidCircuitException(
                    "Hiérarchie trop profonde (maximum : " + MAX_DEPTH + " niveaux)",
                    InvalidCircuitException.Fault.HIERARCHY, path);
        }
        elementCount += circuit.wires().size() + circuit.inputs().size() + circuit.outputs().size()
                + circuit.gates().size() + circuit.subcircuits().size();
        if (elementCount > MAX_ELEMENTS) {
            throw new InvalidCircuitException(
                    "Circuit trop grand une fois aplati (maximum : " + MAX_ELEMENTS + " éléments)",
                    InvalidCircuitException.Fault.HIERARCHY, path);
        }
    }

    /** Construit la table « indice du fil local → fil aplati » d'une copie de circuit. */
    private Wire[] mapWires(LogicCircuit circuit, String prefix, Map<String, Wire> connections) {
        Wire[] flatWires = new Wire[circuit.wires().size()];

        // 1. Les fils reliés à un port du parent deviennent le fil du parent.
        Set<Integer> inputWires = circuit.inputs().stream()
                .map(port -> port.wire().index()).collect(Collectors.toSet());
        List<Port> ports = new ArrayList<>(circuit.inputs());
        ports.addAll(circuit.outputs());
        for (Port port : ports) {
            Wire parentWire = connections.get(port.name());
            if (parentWire == null) {
                continue; // circuit principal, ou sortie laissée en l'air
            }
            int local = port.wire().index();
            if (flatWires[local] == null || flatWires[local].equals(parentWire)) {
                flatWires[local] = parentWire;
            } else {
                merge(flatWires[local], parentWire); // un même fil sur deux ports
                if (inputWires.contains(local)) {
                    passThroughs.put(parentWire, prefix.substring(0, prefix.length() - 1));
                }
            }
        }

        // 2. Les autres sont internes : on crée un nouveau fil.
        for (Wire wire : circuit.wires()) {
            if (flatWires[wire.index()] == null) {
                Wire flatWire = new Wire(wires.size(), prefix + wire.name());
                wires.add(flatWire);
                flatWires[wire.index()] = flatWire;
            }
        }
        return flatWires;
    }

    /** Retrouve le circuit désigné par un sous-circuit et vérifie son « port map ». */
    private LogicCircuit findChild(LogicCircuit parent, Subcircuit subcircuit) {
        String where = "Dans « " + parent.name() + " », le sous-circuit « " + subcircuit.name() + " » ";
        LogicCircuit child = library.get(subcircuit.circuitName());
        if (child == null) {
            throw new InvalidCircuitException(
                    where + "désigne un circuit inconnu : « " + subcircuit.circuitName() + " »");
        }

        // Des ensembles : contains() sur une liste rendrait la vérification quadratique.
        Set<String> inputNames = portNames(child.inputs());
        Set<String> outputNames = portNames(child.outputs());
        for (String portName : subcircuit.connections().keySet()) {
            if (!inputNames.contains(portName) && !outputNames.contains(portName)) {
                throw new InvalidCircuitException(where + "n'a pas de port « " + portName + " »");
            }
        }
        for (String portName : inputNames) {
            if (!subcircuit.connections().containsKey(portName)) {
                throw new InvalidCircuitException(
                        where + "a une entrée non reliée : « " + portName + " »");
            }
        }
        return child;
    }

    /** @return les noms des ports, dans leur ordre de déclaration */
    private static Set<String> portNames(List<Port> ports) {
        return ports.stream().map(Port::name).collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
