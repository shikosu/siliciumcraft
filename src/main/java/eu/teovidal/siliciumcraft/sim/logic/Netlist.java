package eu.teovidal.siliciumcraft.sim.logic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Circuit logique <b>compilé</b> : la hiérarchie est aplatie, il ne reste que des
 * portes reliées par des fils. Immuable et validée : c'est la seule forme que
 * lisent {@link EventSimulator}, {@link TimingAnalyzer} et {@link NetlistChecker}.
 *
 * <p>Elle s'obtient par {@link NetlistCompiler#compile}. Une porte d'un sous-circuit
 * porte le chemin complet dans son nom, par ex. {@code fa0/xor1}.
 *
 * <p>Plusieurs fils peuvent ne former qu'un seul <b>nœud</b> électrique (un
 * sous-circuit qui expose un signal sur deux ports les relie). Ils restent tous dans
 * {@link #wires()}, mais les portes, ports et constantes ne désignent que l'un
 * d'eux, celui de plus petit indice.
 */
public final class Netlist {

    private final List<Wire> wires;
    private final List<Port> inputs;
    private final List<Port> outputs;
    private final List<Constant> constants;
    private final List<Gate> gates;

    // Tables calculées une fois pour toutes. L'indice d'une liste est celui du fil.
    private final Map<String, Integer> gateIndexes = new HashMap<>();
    private final List<List<Integer>> readers;
    private final List<List<Integer>> drivers;
    /** Pour chaque fil, le fil qui représente son nœud. */
    private final List<Wire> nodes;
    private final Map<Wire, List<Wire>> nodeWires;

    /**
     * Réservé à {@link NetlistCompiler}, qui garantit des noms uniques et des
     * indices de fils continus.
     *
     * @param nodes pour chaque fil, le représentant de son nœud ; les portes, ports
     *              et constantes ne doivent utiliser que des représentants
     *
     * @throws InvalidCircuitException si un fil lu n'a aucune source
     */
    Netlist(List<Wire> wires, List<Port> inputs, List<Port> outputs,
            List<Constant> constants, List<Gate> gates, List<Wire> nodes) {
        this.nodes = List.copyOf(nodes);
        this.nodeWires = wires.stream().collect(Collectors.groupingBy(wire -> nodes.get(wire.index())));
        this.wires = List.copyOf(wires);
        this.inputs = List.copyOf(inputs);
        this.outputs = List.copyOf(outputs);
        this.constants = List.copyOf(constants);
        this.gates = List.copyOf(gates);
        this.readers = emptyLists(wires.size());
        this.drivers = emptyLists(wires.size());

        for (int g = 0; g < gates.size(); g++) {
            Gate gate = gates.get(g);
            gateIndexes.put(gate.name(), g);
            drivers.get(gate.output().index()).add(g);
            // distinct() : une NAND montée en inverseur lit deux fois le même fil,
            // mais il ne faut la réévaluer qu'une fois.
            for (Wire input : gate.inputs().stream().distinct().toList()) {
                readers.get(input.index()).add(g);
            }
        }
        requireDrivenWires();
    }

    /** @return les fils, dans l'ordre de leurs indices */
    public List<Wire> wires() {
        return wires;
    }

    /** @return les ports d'entrée du circuit principal */
    public List<Port> inputs() {
        return inputs;
    }

    /** @return les ports de sortie du circuit principal */
    public List<Port> outputs() {
        return outputs;
    }

    /** @return les constantes */
    public List<Constant> constants() {
        return constants;
    }

    /** @return toutes les portes, hiérarchie aplatie */
    public List<Gate> gates() {
        return gates;
    }

    /**
     * @param name nom complet d'une porte, par ex. {@code fa0/xor1}
     * @return la porte
     */
    public Gate gate(String name) {
        return gates.get(gateIndex(name));
    }

    /** @return somme des puissances statiques des portes, en watts */
    public double staticPowerW() {
        double totalW = 0.0;
        for (Gate gate : gates) {
            totalW += gate.specs().staticPowerW();
        }
        return totalW;
    }

    /** @return le fil qui représente le nœud de ce fil */
    Wire node(Wire wire) {
        return nodes.get(wire.index());
    }

    /** @return tous les fils du même nœud que celui-ci, lui compris */
    List<Wire> wiresOfNode(Wire wire) {
        return nodeWires.get(node(wire));
    }

    /** @return position de la porte dans {@link #gates()} */
    int gateIndex(String name) {
        Integer index = gateIndexes.get(name);
        if (index == null) {
            throw new IllegalArgumentException("Porte absente de la netlist : « " + name + " »");
        }
        return index;
    }

    /** @return positions des portes qui lisent ce fil, chacune citée une seule fois */
    List<Integer> readers(Wire wire) {
        return readers.get(wire.index());
    }

    /** @return positions des portes dont la sortie est reliée à ce fil */
    List<Integer> drivers(Wire wire) {
        return drivers.get(wire.index());
    }

    /** Vérifie que tout fil lu par une porte ou un port de sortie a au moins une source. */
    private void requireDrivenWires() {
        boolean[] driven = new boolean[wires.size()];
        for (Port input : inputs) {
            driven[input.wire().index()] = true;
        }
        for (Constant constant : constants) {
            driven[constant.wire().index()] = true;
        }
        for (Gate gate : gates) {
            driven[gate.output().index()] = true;
        }

        List<Wire> readWires = new ArrayList<>();
        String culprit = "";
        for (Gate gate : gates) {
            readWires.addAll(gate.inputs());
            if (culprit.isEmpty() && gate.inputs().stream().anyMatch(wire -> !driven[wire.index()])) {
                culprit = gate.name();
            }
        }
        for (Port output : outputs) {
            readWires.add(output.wire());
            if (culprit.isEmpty() && !driven[output.wire().index()]) {
                culprit = output.name();
            }
        }

        String undriven = readWires.stream()
                .filter(wire -> !driven[wire.index()])
                .distinct()
                .map(wire -> "« " + wire.name() + " »")
                .collect(Collectors.joining(", "));
        if (!undriven.isEmpty()) {
            throw new InvalidCircuitException(
                    "Fil(s) lu(s) mais reliés à aucune sortie, entrée ou constante : " + undriven,
                    InvalidCircuitException.Fault.UNDRIVEN, culprit);
        }
    }

    private static List<List<Integer>> emptyLists(int count) {
        List<List<Integer>> lists = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            lists.add(new ArrayList<>());
        }
        return lists;
    }
}
