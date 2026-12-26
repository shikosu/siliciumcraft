package eu.teovidal.siliciumcraft.sim.logic;

import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.LARGE_BUDGET;
import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.NS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Chemin critique et fréquence maximale. */
class TimingAnalyzerTest {

    /** Tolérance relative sur f_max, sans unité (0,1 %). */
    private static final double REL_TOLERANCE = 1.0e-3;

    private static List<String> names(List<Gate> gates) {
        return gates.stream().map(Gate::name).toList();
    }

    /*
     * Additionneur 32 bits à propagation de retenue, NAND 10 ns et XOR 15 ns.
     *
     * Bit 0 : a[0] traverse xor_p (15) pour préparer p, puis la retenue sort par
     *         nand_2 (10) et nand_c (10)                                 = 35 ns
     *         (l'autre voie, nand_1 → nand_c, ne fait que 20 ns)
     * Bits 1 à 30 : la retenue traverse nand_2 puis nand_c, 2 portes par bit
     *               30 × 20                                              = 600 ns
     * Bit 31 : la retenue traverse nand_2 et nand_c (20) vers cout ;
     *          la somme s[31] ne demande que xor_s (15)                  = 20 ns
     *                                                             total = 655 ns
     * Portes traversées : 1 + 32 × 2 = 65.
     * f_max = 1 / 655 ns = 1,5267 MHz (docs/06 annonce ~1,5 MHz avec 64 portes à 10 ns).
     */
    private static final int ADDER_BITS = 32;
    private static final long ADDER_CRITICAL_PS = 655 * NS;

    @Test
    @DisplayName("Additionneur 32 bits : 65 portes, 655 ns, 1,527 MHz")
    void rippleAdderCriticalPath() {
        TimingReport report = TimingAnalyzer.analyze(LogicTestCircuits.rippleAdder(ADDER_BITS));

        List<String> expectedPath = new ArrayList<>(List.of("fa0/xor_p"));
        for (int i = 0; i < ADDER_BITS; i++) {
            expectedPath.add("fa" + i + "/nand_2");
            expectedPath.add("fa" + i + "/nand_c");
        }
        assertEquals(expectedPath, names(report.criticalPath()));
        assertEquals(ADDER_CRITICAL_PS, report.criticalPs());
        assertEquals(Optional.empty(), report.launch(), "le chemin part d'une entrée");
        assertEquals(Optional.empty(), report.capture(), "et arrive sur une sortie");
        assertEquals(1.5267e6, report.maxFrequencyHz(), 1.5267e6 * REL_TOLERANCE);
    }

    @Test
    @DisplayName("La simulation du pire cas de l'additionneur dure exactement le chemin critique")
    void simulationMatchesAnalysis() {
        // Pire cas : b = 0, cin = 1, et a passe de FFFFFFFE à FFFFFFFF. La retenue bloquée
        // au bit 0 se propage alors jusqu'à cout, en partant de xor_p.
        EventSimulator sim = new EventSimulator(LogicTestCircuits.rippleAdder(ADDER_BITS));
        LogicTestCircuits.setBus(sim, "a", ADDER_BITS, 0xFFFF_FFFEL);
        LogicTestCircuits.setBus(sim, "b", ADDER_BITS, 0);
        sim.setInput("cin", Signal.HIGH);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(0xFFFF_FFFFL, LogicTestCircuits.readBus(sim, "s", ADDER_BITS));

        long startPs = sim.timePs();
        sim.setInput("a[0]", Signal.HIGH);
        RunResult result = sim.runUntilStable(LARGE_BUDGET);
        assertEquals(ADDER_CRITICAL_PS, result.timePs() - startPs);
        assertEquals(0, LogicTestCircuits.readBus(sim, "s", ADDER_BITS));
        assertEquals(Signal.HIGH, sim.output("cout"));
    }

    /** Ajoute « from → n inverseurs de 7 ns → bascule » et renvoie la sortie de la bascule. */
    private static Wire addStage(LogicCircuit c, String prefix, Wire from, int inverters,
                                 GateSpecs flipFlop, Wire clk) {
        Wire current = from;
        for (int i = 0; i < inverters; i++) {
            Wire next = c.addWire(prefix + "_w" + i);
            c.addGate(new Gate(prefix + "_inv" + i, GateType.NOT, LogicTestCircuits.NOT, next, current));
            current = next;
        }
        Wire q = c.addWire(prefix + "_q");
        c.addGate(new Gate(prefix + "_ff", GateType.D_FLIP_FLOP, flipFlop, q, current, clk));
        return q;
    }

    @Test
    @DisplayName("Entre bascules : chaque bascule compte avec ses propres t_clk→q et t_setup")
    void registerToRegister() {
        GateSpecs fast = LogicTestCircuits.FLIP_FLOP;                 // t_setup 5, t_clk→q 20
        GateSpecs slow = GateSpecs.clocked(9 * NS, 50 * NS, 0, 0, 10); // t_setup 9, t_clk→q 50
        LogicCircuit c = new LogicCircuit("pipeline");
        Wire clk = c.addInput("clk");
        Wire in = c.addInput("in");
        Wire q1 = addStage(c, "s1", in, 0, fast, clk); // in → s1_ff : 0 + 5            =  5 ns
        Wire q2 = addStage(c, "s2", q1, 5, slow, clk); // s1_ff → s2_ff : 20 + 35 + 9    = 64 ns
        Wire q3 = addStage(c, "s3", q2, 2, fast, clk); // s2_ff → s3_ff : 50 + 14 + 5    = 69 ns
        c.addOutput("out", q3);                        // s3_ff → out : 20              = 20 ns
        TimingReport report = TimingAnalyzer.analyze(NetlistCompiler.compile(c));

        // Le 3e étage gagne, alors que le 2e a plus de portes : c'est le total qui fixe f_max.
        assertEquals("s2_ff", report.launch().orElseThrow().name());
        assertEquals(List.of("s3_inv0", "s3_inv1"), names(report.criticalPath()));
        assertEquals("s3_ff", report.capture().orElseThrow().name());
        assertEquals(50 * NS, report.clockToOutputPs());
        assertEquals(14 * NS, report.criticalPs());
        assertEquals(5 * NS, report.setupPs());
        assertEquals(69 * NS, report.minPeriodPs());
        assertEquals(14.493e6, report.maxFrequencyHz(), 14.493e6 * REL_TOLERANCE); // 1 / 69 ns
    }

    @Test
    @DisplayName("Un grand t_setup peut rendre critique un chemin qui a moins de portes")
    void setupTimeDecides() {
        LogicCircuit c = new LogicCircuit("setup");
        Wire clk = c.addInput("clk");
        Wire q = addStage(c, "src", c.addInput("in"), 0, LogicTestCircuits.FLIP_FLOP, clk);
        // Voie a : 20 + 2 × 7 + 1 = 35 ns. Voie b : 20 + 7 + 12 = 39 ns.
        addStage(c, "a", q, 2, GateSpecs.clocked(1 * NS, 20 * NS, 0, 0, 10), clk);
        addStage(c, "b", q, 1, GateSpecs.clocked(12 * NS, 20 * NS, 0, 0, 10), clk);
        TimingReport report = TimingAnalyzer.analyze(NetlistCompiler.compile(c));
        assertEquals("b_ff", report.capture().orElseThrow().name());
        assertEquals(List.of("b_inv0"), names(report.criticalPath()));
        assertEquals(39 * NS, report.minPeriodPs());
    }

    @Test
    @DisplayName("Un chemin qui arrive sur S ou sur R d'un verrou SR est analysé")
    void srLatchDataInputs() {
        GateSpecs latch = new GateSpecs(10 * NS, 3 * NS, 0, 0, 0, 10);
        for (boolean onSet : new boolean[] {true, false}) {
            LogicCircuit c = new LogicCircuit("sr");
            Wire idle = c.addInput("idle");
            Wire n1 = c.addWire("n1");
            Wire n2 = c.addWire("n2");
            Wire q = c.addWire("q");
            c.addGate(new Gate("inv1", GateType.NOT, LogicTestCircuits.NOT, n1, c.addInput("in")));
            c.addGate(new Gate("inv2", GateType.NOT, LogicTestCircuits.NOT, n2, n1));
            c.addGate(new Gate("sr", GateType.SR_LATCH, latch, q, onSet ? n2 : idle, onSet ? idle : n2));
            TimingReport report = TimingAnalyzer.analyze(NetlistCompiler.compile(c));
            assertEquals(List.of("inv1", "inv2"), names(report.criticalPath()), "sur S : " + onSet);
            assertEquals("sr", report.capture().orElseThrow().name());
            assertEquals(17 * NS, report.minPeriodPs()); // 2 × 7 + 3
        }
    }

    @Test
    @DisplayName("Registre à décalage : aucun chemin combinatoire, seules les bascules limitent f_max")
    void shiftRegister() {
        LogicCircuit c = new LogicCircuit("shift");
        Wire clk = c.addInput("clk");
        Wire q1 = addStage(c, "s1", c.addInput("in"), 0, LogicTestCircuits.FLIP_FLOP, clk);
        addStage(c, "s2", q1, 0, LogicTestCircuits.FLIP_FLOP, clk);
        TimingReport report = TimingAnalyzer.analyze(NetlistCompiler.compile(c));
        assertEquals(List.of(), report.criticalPath());
        assertEquals(25 * NS, report.minPeriodPs()); // 20 + 0 + 5
        assertEquals(40.0e6, report.maxFrequencyHz(), 40.0e6 * REL_TOLERANCE);
    }
}
