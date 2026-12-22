package eu.teovidal.siliciumcraft.sim.invention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Bjt;
import eu.teovidal.siliciumcraft.sim.analog.BjtModel;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.MosfetModel;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Accepted;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Reason;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport.Rejected;
import eu.teovidal.siliciumcraft.sim.logic.GateType;

/** Tests du banc d'invention (docs/05) sur des portes câblées transistor par transistor. */
class InventionBenchTest {

    private static final MosfetModel NMOS =
            new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
    private static final MosfetModel PMOS =
            new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);
    private static final BjtModel NPN = new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0);

    /** Schéma en cours de câblage : VCC et les entrées existent déjà. */
    private static final class Board {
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

    private static Accepted accepted(InventionReport report) {
        return assertInstanceOf(Accepted.class, report, () -> "refusé : " + report);
    }

    private static void assertRejected(Reason expected, InventionReport report) {
        assertEquals(expected, assertInstanceOf(Rejected.class, report).reason(), report.toString());
    }

    // ---- Reconnaissance ----------------------------------------------------

    @Test
    @DisplayName("CMOS : NAND et NOR de 2 à 4 entrées reconnues")
    void recognizesCmosNandAndNor() {
        for (int n = 2; n <= 4; n++) {
            Board nand = new Board(n);
            Accepted nandReport = accepted(nand.test(nand.nand(nand.inputs), LogicFamily.CMOS_5V));
            assertEquals(GateType.NAND, nandReport.type());
            assertEquals(n, nandReport.inputCount());

            Board nor = new Board(n);
            assertEquals(GateType.NOR,
                    accepted(nor.test(nor.nor(nor.inputs), LogicFamily.CMOS_5V)).type());
        }
    }

    @Test
    @DisplayName("CMOS : NOT, BUFFER, AND, OR, XOR et XNOR reconnues")
    void recognizesCompositeCmosGates() {
        Board not = new Board(1);
        assertEquals(GateType.NOT,
                accepted(not.test(not.not(not.inputs.get(0)), LogicFamily.CMOS_5V)).type());
        Board buffer = new Board(1);
        assertEquals(GateType.BUFFER, accepted(buffer.test(
                buffer.not(buffer.not(buffer.inputs.get(0))), LogicFamily.CMOS_5V)).type());
        Board and = new Board(2);
        assertEquals(GateType.AND,
                accepted(and.test(and.not(and.nand(and.inputs)), LogicFamily.CMOS_5V)).type());
        Board or = new Board(2);
        assertEquals(GateType.OR,
                accepted(or.test(or.not(or.nor(or.inputs)), LogicFamily.CMOS_5V)).type());
        Board xor = new Board(2);
        assertEquals(GateType.XOR, accepted(xor.test(
                xor.xor(xor.inputs.get(0), xor.inputs.get(1)), LogicFamily.CMOS_5V)).type());
        Board xnor = new Board(2);
        assertEquals(GateType.XNOR, accepted(xnor.test(
                xnor.not(xnor.xor(xnor.inputs.get(0), xnor.inputs.get(1))),
                LogicFamily.CMOS_5V)).type());
    }

    @Test
    @DisplayName("Tampon 3 états CMOS : la sortie déconnectée est vue comme Z")
    void recognizesTriStateBuffer() {
        Board board = new Board(2);
        Node data = board.inputs.get(0);
        Node enable = board.inputs.get(1);
        // Étage de sortie commandé séparément : PMOS par NAND(D, E), NMOS par NOR(D, /E).
        Node pullUpGate = board.nand(List.of(data, enable));
        Node pullDownGate = board.nor(List.of(data, board.not(enable)));
        Node out = board.circuit.addNode();
        board.circuit.add(new Mosfet(pullUpGate, out, board.vcc, PMOS));
        board.circuit.add(new Mosfet(pullDownGate, out, Node.GROUND, NMOS));

        assertEquals(GateType.TRI_STATE, accepted(board.test(out, LogicFamily.CMOS_5V)).type());
    }

    // ---- Mesures -----------------------------------------------------------

    /*
     * Inverseur CMOS : une grille N et une grille P sur l'entrée, donc charge C = 2 × 5 pF = 10 pF.
     * Pire cas : la montée, par le PMOS (K = 1 mA/V²). LTspice donne t_pLH = 30,22 ns pour 100 pF
     * (tr2-cmos-inverter-tpd.asc, avec un front de 1 ns). Le retard est proportionnel à C : ~3,0 ns.
     *
     * Calcul à la main, sans λ : de 0 à 1 V le PMOS est saturé (I = 0,5 mA × 4² = 8 mA), puis
     * ohmique jusqu'à 2,5 V.
     *     t1 = C × 1 V / 8 mA = 1,250 ns
     *     t2 = C/(K × V_ov) × ln((2·V_ov − u)/u), avec V_ov = 4 V et u = 5 − 2,5 = 2,5 V
     *        = 2,5 ns × ln(5,5 / 2,5) = 1,971 ns
     *     t_pLH = 3,22 ns ; λ = 0,02 augmente le courant de 5 à 10 %, d'où ~3,0 ns.
     *
     * Énergie : charger C prend C·VCC² = 250 pJ à l'alimentation, la décharger rien, soit
     * 125 pJ de moyenne par commutation.
     */
    @Test
    @DisplayName("Inverseur CMOS : t_pd, énergie, puissance, sortance et marges conformes au calcul")
    void measuresCmosInverter() {
        Board board = new Board(1);
        Accepted report = accepted(board.test(board.not(board.inputs.get(0)), LogicFamily.CMOS_5V));

        assertEquals(3_020, report.specs().propagationDelayPs(), 3_020 * 0.05, "t_pd en ps");
        assertEquals(125.0e-12, report.specs().switchingEnergyJ(), 125.0e-12 * 0.05, "énergie");
        assertTrue(report.specs().staticPowerW() < 1.0e-6, "puissance statique quasi nulle");
        assertEquals(InventionBench.MAX_FAN_OUT, report.specs().fanOut());
        assertTrue(report.noiseMarginLowV() > 1.0 && report.noiseMarginHighV() > 1.0,
                "marges : " + report);
    }

    @Test
    @DisplayName("Un condensateur ajouté par le joueur ralentit sa porte en proportion")
    void extraCapacitanceSlowsTheGateDown() {
        Board fast = new Board(1);
        long fastPs = accepted(fast.test(fast.not(fast.inputs.get(0)), LogicFamily.CMOS_5V))
                .specs().propagationDelayPs();
        Board slow = new Board(1);
        Node out = slow.not(slow.inputs.get(0));
        slow.circuit.add(new Capacitor(out, Node.GROUND, 990.0e-12)); // 10 pF → 1000 pF : ×100

        long slowPs = accepted(slow.test(out, LogicFamily.CMOS_5V)).specs().propagationDelayPs();

        assertEquals(100.0, (double) slowPs / fastPs, 5.0, fastPs + " ps → " + slowPs + " ps");
    }

    /*
     * NOR RTL : 1 kΩ au collecteur, 10 kΩ par base.
     *   Repos : I_CC = 0 si les deux entrées sont à 0, sinon ~(5 − 0,05) V / 1 kΩ = 4,95 mA.
     *   Moyenne sur 4 lignes : 3/4 × 4,95 mA × 5 V = 18,5 mW.
     *   Entrée à 1 : (5 − 0,70) V / 10 kΩ ≈ 0,43 mA. La sortie à 1 doit rester au-dessus de 3 V,
     *   donc fournir au plus 2 V / 1 kΩ = 2 mA : sortance = ⌊2 / 0,43⌋ = 4.
     */
    @Test
    @DisplayName("NOR RTL : consomme au repos et a une sortance de 4")
    void measuresRtlNor() {
        Board board = new Board(2);
        Node out = board.circuit.addNode();
        board.circuit.add(new Resistor(board.vcc, out, 1_000.0));
        for (Node input : board.inputs) {
            Node base = board.circuit.addNode();
            board.circuit.add(new Resistor(input, base, 10_000.0));
            board.circuit.add(new Bjt(base, out, Node.GROUND, NPN));
        }

        Accepted report = accepted(board.test(out, LogicFamily.RTL_5V));

        assertEquals(GateType.NOR, report.type());
        assertEquals(18.5e-3, report.specs().staticPowerW(), 18.5e-3 * 0.02, "puissance statique");
        assertEquals(4, report.specs().fanOut(), "sortance");
    }

    // ---- Refus -------------------------------------------------------------

    @Test
    @DisplayName("Refus : niveau invalide, fonction inconnue, sortie en l'air, source interdite")
    void rejectsWithTheRightReason() {
        // Diviseur de tension : la sortie vaut VCC/2 ou moins, ni 0 ni 1.
        Board divider = new Board(1);
        Node middle = divider.circuit.addNode();
        divider.circuit.add(new Resistor(divider.vcc, middle, 1_000.0));
        divider.circuit.add(new Resistor(middle, Node.GROUND, 1_000.0));
        assertRejected(Reason.INVALID_LEVEL, divider.test(middle, LogicFamily.CMOS_5V));

        // A ET (NON B) : niveaux corrects, mais ce n'est pas une porte du catalogue.
        Board inhibit = new Board(2);
        Node notA = inhibit.not(inhibit.inputs.get(0));
        assertRejected(Reason.UNKNOWN_FUNCTION, inhibit.test(
                inhibit.nor(List.of(notA, inhibit.inputs.get(1))), LogicFamily.CMOS_5V));

        // Broche reliée à rien : en Z partout, ce n'est pas une porte non plus.
        Board open = new Board(1);
        assertRejected(Reason.UNKNOWN_FUNCTION,
                open.test(open.circuit.addNode(), LogicFamily.CMOS_5V));

        // Grille interne en l'air : le circuit n'a pas de solution.
        Board floating = new Board(1);
        assertRejected(Reason.NO_SOLUTION,
                floating.test(floating.not(floating.circuit.addNode()), LogicFamily.CMOS_5V));

        Board powered = new Board(1);
        Node out = powered.not(powered.inputs.get(0));
        powered.circuit.add(new VoltageSource(powered.vcc, Node.GROUND, 5.0));
        assertRejected(Reason.UNSUPPORTED_COMPONENT, powered.test(out, LogicFamily.CMOS_5V));
    }

    @Test
    @DisplayName("Broches confondues ou trop nombreuses : IllegalArgumentException")
    void invalidPinsAreRejected() {
        Board board = new Board(1);
        Node input = board.inputs.get(0);

        assertThrows(IllegalArgumentException.class,
                () -> new GateUnderTest(board.circuit, List.of(input), input, board.vcc));
        assertThrows(IllegalArgumentException.class,
                () -> new GateUnderTest(board.circuit, List.of(input), Node.GROUND, board.vcc));
        assertThrows(IllegalArgumentException.class,
                () -> new GateUnderTest(board.circuit, List.of(), input, board.vcc));
    }
}
