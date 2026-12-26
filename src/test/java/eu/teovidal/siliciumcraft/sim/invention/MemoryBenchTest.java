package eu.teovidal.siliciumcraft.sim.invention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Accepted;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Reason;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Rejected;
import eu.teovidal.siliciumcraft.sim.invention.MemoryBench.Hypothesis;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.Signal;

/** Tests du banc des mémoires, sur des verrous et des bascules câblés en CMOS. */
class MemoryBenchTest {

    private static Accepted accepted(InventionReport report) {
        return assertInstanceOf(Accepted.class, report, () -> "refusé : " + report);
    }

    /**
     * Ferme une boucle : relie la sortie {@code from} au nœud {@code to}, créé plus tôt, par deux
     * inverseurs. La boucle garde ainsi le bon sens logique.
     */
    private static void feedBack(Board board, Node from, Node to) {
        Node inverted = board.not(from);
        board.circuit.add(new Mosfet(inverted, to, Node.GROUND, Board.NMOS));
        board.circuit.add(new Mosfet(inverted, to, board.vcc, Board.PMOS));
    }

    /** Verrou SR à deux NOR : Q = NOR(R, /Q), /Q = NOR(S, Q). */
    private static Node srLatch(Board board, Node set, Node reset) {
        Node notQ = board.circuit.addNode();
        Node q = board.nor(List.of(reset, notQ));
        feedBack(board, board.nor(List.of(set, q)), notQ);
        return q;
    }

    /** Verrou D : un verrou SR à NAND, commandé par D et E. */
    private static Node dLatch(Board board, Node data, Node enable) {
        Node setLow = board.nand(List.of(data, enable));
        Node resetLow = board.nand(List.of(board.not(data), enable));
        Node notQ = board.circuit.addNode();
        Node q = board.nand(List.of(setLow, notQ));
        feedBack(board, board.nand(List.of(resetLow, q)), notQ);
        return q;
    }

    /** Bascule D maître-esclave : le maître suit D quand CLK = 0, l'esclave le recopie à CLK = 1. */
    private static Node flipFlop(Board board, Node data, Node clock) {
        return dLatch(board, dLatch(board, data, board.not(clock)), clock);
    }

    @Test
    @DisplayName("La séquence passe par toutes les situations de chaque mémoire")
    void sequenceCoversEverySituation() {
        int[] rows = MemoryBench.rows();
        for (Hypothesis memory : Hypothesis.ALL) {
            // Situations possibles, en explorant tous les chemins à partir d'un état inconnu.
            Set<List<Object>> reachable = new HashSet<>();
            for (int row = 0; row < 4; row++) {
                explore(memory, row, memory.next(row, row, Signal.X), reachable, new HashSet<>());
            }

            Set<List<Object>> covered = new HashSet<>();
            Signal state = memory.next(rows[0], rows[0], Signal.X);
            for (int i = 1; i < rows.length; i++) {
                if (state != Signal.X) {
                    covered.add(List.of(rows[i - 1], state, rows[i]));
                }
                state = memory.next(rows[i - 1], rows[i], state);
            }
            assertEquals(reachable, covered, memory.toString());
        }
    }

    private static void explore(Hypothesis memory, int row, Signal state,
                                Set<List<Object>> reachable, Set<List<Object>> visited) {
        if (!visited.add(List.of(row, state))) {
            return;
        }
        for (int input = 0; input < 2; input++) {
            int next = row ^ 1 << input;
            if (state != Signal.X) {
                reachable.add(List.of(row, state, next));
            }
            explore(memory, next, memory.next(row, next, state), reachable, visited);
        }
    }

    @Test
    @DisplayName("Verrou SR à NOR : reconnu et mesuré")
    void recognizesSrLatch() {
        Board board = new Board(2);
        Node q = srLatch(board, board.inputs.get(0), board.inputs.get(1));

        Accepted report = accepted(board.test(q, LogicFamily.CMOS_5V));

        assertEquals(GateType.SR_LATCH, report.type());
        GateSpecs specs = report.specs();
        // Set traverse NOR, 2 inverseurs et NOR ; chaque étage prend de 1 à 7 ns.
        assertTrue(specs.propagationDelayPs() > 4_000 && specs.propagationDelayPs() < 40_000,
                specs.toString());
        assertEquals(0, specs.setupTimePs());
        assertEquals(InventionBench.MAX_FAN_OUT, specs.fanOut());
        assertTrue(specs.staticPowerW() < 1.0e-6, specs.toString());
    }

    @Test
    @DisplayName("Verrou D : pas confondu avec une ET ni avec un tampon 3 états")
    void recognizesDLatch() {
        Board board = new Board(2);
        Node q = dLatch(board, board.inputs.get(0), board.inputs.get(1));

        Accepted report = accepted(board.test(q, LogicFamily.CMOS_5V));

        assertEquals(GateType.D_LATCH, report.type());
        assertTrue(report.specs().clockToOutputPs() > 0 && report.specs().setupTimePs() > 0,
                report.toString());
    }

    @Test
    @DisplayName("Bascule D maître-esclave : reconnue, même avec les broches inversées")
    void recognizesFlipFlop() {
        Board board = new Board(2);
        Node q = flipFlop(board, board.inputs.get(1), board.inputs.get(0)); // CLK avant D

        Accepted report = accepted(board.test(q, LogicFamily.CMOS_5V));

        assertEquals(GateType.D_FLIP_FLOP, report.type());
        GateSpecs specs = report.specs();
        // Le maître doit être à jour avant le front : t_setup vaut quelques étages, comme t_clk→q.
        assertTrue(specs.setupTimePs() > 4_000 && specs.setupTimePs() < 60_000, specs.toString());
        assertTrue(specs.clockToOutputPs() > 4_000 && specs.clockToOutputPs() < 60_000,
                specs.toString());
    }

    @Test
    @DisplayName("Mémoires hors catalogue : verrou actif à 0 et bascule sur front descendant refusés")
    void rejectsOtherMemories() {
        Board activeLow = new Board(2);
        Node notQ = activeLow.circuit.addNode();
        Node q = activeLow.nand(List.of(activeLow.inputs.get(0), notQ));
        feedBack(activeLow, activeLow.nand(List.of(activeLow.inputs.get(1), q)), notQ);
        assertRejected(Reason.UNKNOWN_MEMORY, activeLow.test(q, LogicFamily.CMOS_5V));

        Board falling = new Board(2);
        Node output = flipFlop(falling, falling.inputs.get(0), falling.not(falling.inputs.get(1)));
        assertRejected(Reason.UNKNOWN_MEMORY, falling.test(output, LogicFamily.CMOS_5V));
    }

    /** Porte de transmission : relie x et y quand {@code on} = 1 et {@code off} = 0. */
    private static void transmissionGate(Board board, Node x, Node y, Node on, Node off) {
        board.circuit.add(new Mosfet(on, x, y, Board.NMOS));
        board.circuit.add(new Mosfet(off, x, y, Board.PMOS));
    }

    @Test
    @DisplayName("Verrou dynamique : refusé même avec un gros condensateur, car il finit par s'effacer")
    void rejectsDynamicLatch() {
        for (double farads : new double[] {1.0e-6, 100.0e-6}) {
            Board board = new Board(2);
            Node enable = board.inputs.get(1);
            Node stored = board.circuit.addNode();
            transmissionGate(board, board.inputs.get(0), stored, enable, board.not(enable));
            board.circuit.add(new Capacitor(stored, Node.GROUND, farads));

            assertRejected(Reason.FORGETFUL_MEMORY,
                    board.test(board.not(board.not(stored)), LogicFamily.CMOS_5V));
        }
    }

    @Test
    @DisplayName("Verrou à portes de transmission, rebouclé : accepté")
    void acceptsStaticTransmissionLatch() {
        Board board = new Board(2);
        Node enable = board.inputs.get(1);
        Node notEnable = board.not(enable);
        Node stored = board.circuit.addNode();
        transmissionGate(board, board.inputs.get(0), stored, enable, notEnable);
        Node q = board.not(board.not(stored));
        transmissionGate(board, q, stored, notEnable, enable);

        assertEquals(GateType.D_LATCH, accepted(board.test(q, LogicFamily.CMOS_5V)).type());
    }

    private static void assertRejected(Reason expected, InventionReport report) {
        assertEquals(expected, assertInstanceOf(Rejected.class, report,
                report::toString).reason(), report.toString());
    }
}
