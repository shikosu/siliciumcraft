package eu.teovidal.siliciumcraft.sim.invention;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;

/**
 * Invente une porte CMOS comme en jeu : on câble ses transistors (ceux du catalogue) et le banc d'invention
 * mesure ses caractéristiques. La nomenclature est celle du circuit essayé.
 */
public final class CmosGates {

    private CmosGates() {
    }

    public static GateModel invent(int id, GateType type) {
        Board board = new Board(type == GateType.NOT || type == GateType.BUFFER ? 1 : 2);
        List<Node> in = board.inputs;
        Node output = switch (type) {
            case NOT -> board.not(in.get(0));
            case BUFFER -> board.not(board.not(in.get(0)));
            case NAND -> board.nand(in);
            case AND -> board.not(board.nand(in));
            case OR -> board.not(board.nor(in));
            case XOR -> board.xor(in.get(0), in.get(1));
            case D_FLIP_FLOP -> dLatch(board, dLatch(board, in.get(0), board.not(in.get(1))), in.get(1));
            default -> throw new IllegalArgumentException("Pas de schéma : " + type);
        };
        if (!(board.test(output, LogicFamily.CMOS_5V) instanceof InventionReport.Accepted accepted)
                || accepted.type() != type) {
            throw new IllegalStateException("Invention refusée : " + type);
        }
        int pairs = board.circuit.components().size() / 2;
        return new GateModel(new UUID(1, id), type.name(), type, in.size(), accepted.specs(),
                new Bom(Map.of("nmos", pairs, "pmos", pairs)));
    }

    /** Verrou D : un verrou SR à NAND, commandé par D et E, bouclé par deux inverseurs. */
    private static Node dLatch(Board board, Node data, Node enable) {
        Node setLow = board.nand(List.of(data, enable));
        Node resetLow = board.nand(List.of(board.not(data), enable));
        Node notQ = board.circuit.addNode();
        Node q = board.nand(List.of(setLow, notQ));
        Node inverted = board.not(board.nand(List.of(resetLow, q)));
        board.circuit.add(new Mosfet(inverted, notQ, Node.GROUND, Board.NMOS));
        board.circuit.add(new Mosfet(inverted, notQ, board.vcc, Board.PMOS));
        return q;
    }
}
