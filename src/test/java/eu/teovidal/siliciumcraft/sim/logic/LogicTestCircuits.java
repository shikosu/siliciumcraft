package eu.teovidal.siliciumcraft.sim.logic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Circuits et valeurs partagés par les tests du moteur logique. Les retards sont
 * choisis tous différents, pour qu'une confusion entre deux portes se voie.
 */
final class LogicTestCircuits {

    static final long NS = 1_000L; // 1 ns = 1000 ps

    static final long T_PD_NAND_PS = 10 * NS;
    static final long T_PD_XOR_PS = 15 * NS;
    static final long T_PD_AND_PS = 12 * NS;
    static final long T_PD_NOT_PS = 7 * NS;
    static final long T_SETUP_PS = 5 * NS;
    static final long T_CLK_TO_Q_PS = 20 * NS;

    private static final double SWITCHING_ENERGY_J = 1.0e-12;
    private static final double STATIC_POWER_W = 1.0e-7;
    private static final int FAN_OUT = 10;

    static final GateSpecs NAND = combinational(T_PD_NAND_PS);
    static final GateSpecs XOR = combinational(T_PD_XOR_PS);
    static final GateSpecs AND = combinational(T_PD_AND_PS);
    static final GateSpecs NOT = combinational(T_PD_NOT_PS);
    static final GateSpecs FLIP_FLOP = GateSpecs.clocked(
            T_SETUP_PS, T_CLK_TO_Q_PS, SWITCHING_ENERGY_J, STATIC_POWER_W, FAN_OUT);

    /** Budget large pour les circuits qui se stabilisent. */
    static final int LARGE_BUDGET = 100_000;

    private LogicTestCircuits() {
    }

    static GateSpecs combinational(long delayPs) {
        return GateSpecs.combinational(delayPs, SWITCHING_ENERGY_J, STATIC_POWER_W, FAN_OUT);
    }

    /**
     * Additionneur complet 1 bit : 2 XOR et 3 NAND.
     * <pre>
     *   p = a ⊕ b                 s    = p ⊕ cin
     *   n1 = NAND(a, b)           n2   = NAND(p, cin)
     *   cout = NAND(n1, n2) = a·b + p·cin
     * </pre>
     */
    static LogicCircuit fullAdder() {
        LogicCircuit c = new LogicCircuit("full_adder");
        Wire a = c.addInput("a");
        Wire b = c.addInput("b");
        Wire cin = c.addInput("cin");
        Wire p = c.addWire("p");
        Wire n1 = c.addWire("n1");
        Wire n2 = c.addWire("n2");
        Wire s = c.addWire("s");
        Wire cout = c.addWire("cout");
        c.addGate(new Gate("xor_p", GateType.XOR, XOR, p, a, b));
        c.addGate(new Gate("xor_s", GateType.XOR, XOR, s, p, cin));
        c.addGate(new Gate("nand_1", GateType.NAND, NAND, n1, a, b));
        c.addGate(new Gate("nand_2", GateType.NAND, NAND, n2, p, cin));
        c.addGate(new Gate("nand_c", GateType.NAND, NAND, cout, n1, n2));
        c.addOutput("s", s);
        c.addOutput("cout", cout);
        return c;
    }

    /** Additionneur à propagation de retenue : ports a[i], b[i], cin, s[i], cout. */
    static Netlist rippleAdder(int bits) {
        LogicCircuit c = new LogicCircuit("ripple_adder");
        Wire carry = c.addInput("cin");
        for (int i = 0; i < bits; i++) {
            Wire a = c.addInput("a[" + i + "]");
            Wire b = c.addInput("b[" + i + "]");
            Wire s = c.addWire("s[" + i + "]");
            Wire nextCarry = c.addWire("c[" + (i + 1) + "]");
            Map<String, Wire> connections = new HashMap<>();
            connections.put("a", a);
            connections.put("b", b);
            connections.put("cin", carry);
            connections.put("s", s);
            connections.put("cout", nextCarry);
            c.addSubcircuit(new Subcircuit("fa" + i, "full_adder", connections));
            c.addOutput("s[" + i + "]", s);
            carry = nextCarry;
        }
        c.addOutput("cout", carry);
        return NetlistCompiler.compile(c, List.of(fullAdder()));
    }

    /** Écrit un entier sur les ports name[0] (poids faible) à name[bits-1]. */
    static void setBus(EventSimulator simulator, String name, int bits, long value) {
        for (int i = 0; i < bits; i++) {
            simulator.setInput(name + "[" + i + "]", Signal.of((value >> i & 1) == 1));
        }
    }

    /** Lit un entier sur les ports name[0] à name[bits-1] ; échoue si un bit n'est pas défini. */
    static long readBus(EventSimulator simulator, String name, int bits) {
        long value = 0;
        for (int i = 0; i < bits; i++) {
            Signal bit = simulator.output(name + "[" + i + "]");
            if (!bit.isDefined()) {
                throw new AssertionError(name + "[" + i + "] vaut " + bit);
            }
            if (bit == Signal.HIGH) {
                value |= 1L << i;
            }
        }
        return value;
    }
}
