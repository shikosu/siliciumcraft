package eu.teovidal.siliciumcraft.sim.invention;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.MosfetModel;
import eu.teovidal.siliciumcraft.sim.analog.Node;

/** Schéma CMOS en cours de câblage, partagé par les tests : VCC et les entrées existent déjà. */
final class Board {

    static final MosfetModel NMOS = new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
    static final MosfetModel PMOS = new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);

    final Circuit circuit = new Circuit();
    final Node vcc = circuit.addNode();
    final List<Node> inputs = new ArrayList<>();

    Board(int inputCount) {
        for (int i = 0; i < inputCount; i++) {
            inputs.add(circuit.addNode());
        }
    }

    Node not(Node in) {
        return nand(List.of(in));
    }

    /** NMOS en série vers la masse, PMOS en parallèle vers VCC. */
    Node nand(List<Node> in) {
        Node out = circuit.addNode();
        Node top = out;
        for (int i = 0; i < in.size(); i++) {
            Node bottom = i == in.size() - 1 ? Node.GROUND : circuit.addNode();
            circuit.add(new Mosfet(in.get(i), top, bottom, NMOS));
            circuit.add(new Mosfet(in.get(i), out, vcc, PMOS));
            top = bottom;
        }
        return out;
    }

    /** PMOS en série vers VCC, NMOS en parallèle vers la masse. */
    Node nor(List<Node> in) {
        Node out = circuit.addNode();
        Node top = vcc;
        for (int i = 0; i < in.size(); i++) {
            Node bottom = i == in.size() - 1 ? out : circuit.addNode();
            circuit.add(new Mosfet(in.get(i), bottom, top, PMOS));
            circuit.add(new Mosfet(in.get(i), out, Node.GROUND, NMOS));
            top = bottom;
        }
        return out;
    }

    /** XOR classique à 4 NAND. */
    Node xor(Node a, Node b) {
        Node middle = nand(List.of(a, b));
        return nand(List.of(nand(List.of(a, middle)), nand(List.of(b, middle))));
    }

    InventionReport test(Node output, LogicFamily family) {
        return InventionBench.test(new GateUnderTest(circuit, inputs, output, vcc), family);
    }
}
