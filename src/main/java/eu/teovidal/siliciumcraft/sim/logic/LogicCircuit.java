package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Description d'un circuit logique tel que le joueur le dessine : fils, ports,
 * portes, constantes et sous-circuits. Cette classe ne calcule rien ; elle est
 * transformée en {@link Netlist} par {@link NetlistCompiler}.
 *
 * <p>Exemple, un inverseur :
 * <pre>{@code
 *   LogicCircuit circuit = new LogicCircuit("inverseur");
 *   Wire a = circuit.addInput("a");
 *   Wire y = circuit.addWire("y");
 *   circuit.addGate(new Gate("not1", GateType.NOT, specs, y, a));
 *   circuit.addOutput("y", y);
 * }</pre>
 */
public final class LogicCircuit {

    /** Sépare les niveaux de hiérarchie dans les noms aplatis, par ex. {@code fa0/xor1}. */
    static final String HIERARCHY_SEPARATOR = "/";

    private final String name;
    private final List<Wire> wires = new ArrayList<>();
    private final List<Port> inputs = new ArrayList<>();
    private final List<Port> outputs = new ArrayList<>();
    private final List<Constant> constants = new ArrayList<>();
    private final List<Gate> gates = new ArrayList<>();
    private final List<Subcircuit> subcircuits = new ArrayList<>();

    // Noms déjà pris, pour refuser les doublons.
    private final Set<String> wireNames = new HashSet<>();
    private final Set<String> portNames = new HashSet<>();
    private final Set<String> elementNames = new HashSet<>(); // portes et sous-circuits

    /** @param name nom du circuit, par lequel un autre circuit peut l'instancier */
    public LogicCircuit(String name) {
        this.name = checkName("circuit", name);
    }

    /**
     * Crée un fil.
     *
     * @param wireName nom du fil, unique dans ce circuit
     * @return le fil créé
     */
    public Wire addWire(String wireName) {
        reserveName("fil", wireName, wireNames);
        Wire wire = new Wire(wires.size(), wireName);
        wires.add(wire);
        return wire;
    }

    /**
     * Crée un port d'entrée et le fil de même nom qu'il pilote.
     *
     * @param portName nom du port, unique parmi les entrées et les sorties
     * @return le fil relié au port
     */
    public Wire addInput(String portName) {
        reserveName("port", portName, portNames);
        Wire wire = addWire(portName);
        inputs.add(new Port(portName, wire));
        return wire;
    }

    /**
     * Expose un fil existant sur un port de sortie.
     *
     * @param portName nom du port, unique parmi les entrées et les sorties
     * @param wire     fil de ce circuit
     */
    public void addOutput(String portName, Wire wire) {
        requireOwnWire(wire, "le port « " + portName + " »");
        reserveName("port", portName, portNames);
        outputs.add(new Port(portName, wire));
    }

    /**
     * Crée un fil relié en permanence à 0 ou à 1.
     *
     * @param wireName nom du fil
     * @param value    {@link Signal#LOW} ou {@link Signal#HIGH}
     * @return le fil créé
     */
    public Wire addConstant(String wireName, Signal value) {
        Wire wire = addWire(wireName);
        constants.add(new Constant(wire, value));
        return wire;
    }

    /** @param gate porte à ajouter ; ses fils doivent appartenir à ce circuit */
    public void addGate(Gate gate) {
        requireOwnWire(gate.output(), "la porte « " + gate.name() + " »");
        for (Wire input : gate.inputs()) {
            requireOwnWire(input, "la porte « " + gate.name() + " »");
        }
        reserveName("élément", gate.name(), elementNames);
        gates.add(gate);
    }

    /** @param subcircuit sous-circuit à ajouter ; ses connexions doivent être des fils de ce circuit */
    public void addSubcircuit(Subcircuit subcircuit) {
        for (Wire wire : subcircuit.connections().values()) {
            requireOwnWire(wire, "le sous-circuit « " + subcircuit.name() + " »");
        }
        reserveName("élément", subcircuit.name(), elementNames);
        subcircuits.add(subcircuit);
    }

    /** @return nom du circuit */
    public String name() {
        return name;
    }

    /** @return les fils, dans l'ordre de leurs indices (vue non modifiable) */
    public List<Wire> wires() {
        return Collections.unmodifiableList(wires);
    }

    /** @return les ports d'entrée (vue non modifiable) */
    public List<Port> inputs() {
        return Collections.unmodifiableList(inputs);
    }

    /** @return les ports de sortie (vue non modifiable) */
    public List<Port> outputs() {
        return Collections.unmodifiableList(outputs);
    }

    /** @return les constantes (vue non modifiable) */
    public List<Constant> constants() {
        return Collections.unmodifiableList(constants);
    }

    /** @return les portes (vue non modifiable) */
    public List<Gate> gates() {
        return Collections.unmodifiableList(gates);
    }

    /** @return les sous-circuits (vue non modifiable) */
    public List<Subcircuit> subcircuits() {
        return Collections.unmodifiableList(subcircuits);
    }

    private void requireOwnWire(Wire wire, String user) {
        if (wire.index() >= wires.size() || !wires.get(wire.index()).equals(wire)) {
            throw new InvalidCircuitException("Dans « " + name + " », " + user
                    + " utilise un fil d'un autre circuit : « " + wire.name() + " »");
        }
    }

    private void reserveName(String kind, String candidate, Set<String> usedNames) {
        checkName(kind, candidate);
        if (!usedNames.add(candidate)) { // add() renvoie false si le nom y était déjà
            throw new InvalidCircuitException("Dans « " + name + " », nom de " + kind
                    + " déjà utilisé : « " + candidate + " »");
        }
    }

    private static String checkName(String kind, String candidate) {
        if (candidate.isBlank() || candidate.contains(HIERARCHY_SEPARATOR)) {
            throw new InvalidCircuitException("Nom de " + kind + " invalide (vide ou contenant « "
                    + HIERARCHY_SEPARATOR + " ») : « " + candidate + " »");
        }
        return candidate;
    }
}
