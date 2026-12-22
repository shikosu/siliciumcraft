package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compile un {@link LogicCircuit} en {@link Netlist} : chaque sous-circuit est
 * remplacé par une copie de son contenu, jusqu'à n'avoir plus que des portes
 * (l'« élaboration » d'un synthétiseur VHDL).
 *
 * <p>Relier un port d'un sous-circuit à un fil du parent, c'est décider que les
 * deux ne font qu'<b>un seul fil</b>. L'aplatissement consiste donc à construire,
 * pour chaque copie, une table « fil local → fil aplati ».
 */
public final class NetlistCompiler {

    /** Profondeur maximale de la hiérarchie (docs/10, « Sécurité multijoueur »). */
    public static final int MAX_DEPTH = 32;

    /**
     * Nombre maximal d'éléments aplatis (fils, portes, sous-circuits). Sans ce plafond,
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
        compiler.expand(top, "", Map.of());
        return new Netlist(compiler.wires, top.inputs(), top.outputs(),
                compiler.constants, compiler.gates);
    }

    /** Compile un circuit qui ne contient aucun sous-circuit. */
    public static Netlist compile(LogicCircuit top) {
        return compile(top, List.of());
    }

    /**
     * Recopie un circuit dans la netlist, puis ses sous-circuits (appel récursif).
     *
     * @param circuit     circuit à recopier
     * @param prefix      chemin ajouté devant les noms, par ex. {@code "fa0/"}
     * @param connections nom de port → fil <b>aplati</b> du parent
     */
    private void expand(LogicCircuit circuit, String prefix, Map<String, Wire> connections) {
        checkHierarchy(circuit);
        openCircuits.addLast(circuit.name());

        Wire[] flatWires = mapWires(circuit, prefix, connections);

        for (Constant constant : circuit.constants()) {
            constants.add(new Constant(flatWires[constant.wire().index()], constant.value()));
        }
        for (Gate gate : circuit.gates()) {
            List<Wire> inputs = gate.inputs().stream().map(wire -> flatWires[wire.index()]).toList();
            gates.add(new Gate(prefix + gate.name(), gate.type(), gate.specs(),
                    flatWires[gate.output().index()], inputs));
        }
        for (Subcircuit subcircuit : circuit.subcircuits()) {
            LogicCircuit child = findChild(circuit, subcircuit);
            Map<String, Wire> childConnections = new HashMap<>();
            subcircuit.connections().forEach(
                    (portName, wire) -> childConnections.put(portName, flatWires[wire.index()]));
            expand(child, prefix + subcircuit.name() + LogicCircuit.HIERARCHY_SEPARATOR,
                    childConnections);
        }

        openCircuits.removeLast();
    }

    /** Refuse la récursion, une hiérarchie trop profonde et un design trop gros. */
    private void checkHierarchy(LogicCircuit circuit) {
        if (openCircuits.contains(circuit.name())) {
            throw new InvalidCircuitException("Récursion interdite, un circuit se contient lui-même : "
                    + String.join(" → ", openCircuits) + " → " + circuit.name());
        }
        if (openCircuits.size() >= MAX_DEPTH) {
            throw new InvalidCircuitException(
                    "Hiérarchie trop profonde (maximum : " + MAX_DEPTH + " niveaux)");
        }
        elementCount += circuit.wires().size() + circuit.gates().size() + circuit.subcircuits().size();
        if (elementCount > MAX_ELEMENTS) {
            throw new InvalidCircuitException(
                    "Circuit trop grand une fois aplati (maximum : " + MAX_ELEMENTS + " éléments)");
        }
    }

    /** Construit la table « indice du fil local → fil aplati » d'une copie de circuit. */
    private Wire[] mapWires(LogicCircuit circuit, String prefix, Map<String, Wire> connections) {
        Wire[] flatWires = new Wire[circuit.wires().size()];

        // 1. Les fils reliés à un port du parent deviennent le fil du parent.
        List<Port> ports = new ArrayList<>(circuit.inputs());
        ports.addAll(circuit.outputs());
        for (Port port : ports) {
            Wire parentWire = connections.get(port.name());
            if (parentWire == null) {
                continue; // circuit principal, ou sortie laissée en l'air
            }
            int local = port.wire().index();
            if (flatWires[local] != null && !flatWires[local].equals(parentWire)) {
                throw new InvalidCircuitException("Dans « " + circuit.name() + " », le fil « "
                        + port.wire().name() + " » relie directement deux ports : il mettrait en"
                        + " court-circuit les fils « " + flatWires[local].name() + " » et « "
                        + parentWire.name() + " » du parent. Insérer un BUFFER entre les deux ports.");
            }
            flatWires[local] = parentWire;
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

        List<String> inputNames = child.inputs().stream().map(Port::name).toList();
        List<String> outputNames = child.outputs().stream().map(Port::name).toList();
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
}
