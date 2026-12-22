package eu.teovidal.siliciumcraft.sim.logic;

import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.LARGE_BUDGET;
import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.NS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Circuits complets : additionneur 4 bits et compteur 4 bits (jalon du MVP). */
class ArithmeticCircuitsTest {

    private static final int BITS = 4;

    @Test
    @DisplayName("Additionneur 4 bits : les 512 combinaisons contre l'addition de Java")
    void adderExhaustive() {
        EventSimulator sim = new EventSimulator(LogicTestCircuits.rippleAdder(BITS));
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                for (int carryIn = 0; carryIn <= 1; carryIn++) {
                    LogicTestCircuits.setBus(sim, "a", BITS, a);
                    LogicTestCircuits.setBus(sim, "b", BITS, b);
                    sim.setInput("cin", Signal.of(carryIn == 1));
                    assertFalse(sim.runUntilStable(LARGE_BUDGET).late());

                    int expected = a + b + carryIn;
                    String operation = a + " + " + b + " + " + carryIn;
                    assertEquals(expected % 16, LogicTestCircuits.readBus(sim, "s", BITS), operation);
                    assertEquals(Signal.of(expected >= 16), sim.output("cout"), "retenue de " + operation);
                }
            }
        }
    }

    /**
     * Compteur synchrone 4 bits à bascules D, remise à zéro synchrone active à 0 :
     * <pre>
     *   d0 = nrst · NON q0            d2 = nrst · (q2 ⊕ q0·q1)
     *   d1 = nrst · (q1 ⊕ q0)         d3 = nrst · (q3 ⊕ q0·q1·q2)
     * </pre>
     * Le reset est indispensable : une bascule démarre à X, et X ⊕ q reste X. Mais
     * 0 · X = 0, donc nrst = 0 donne des entrées D connues.
     */
    private static Netlist counter() {
        LogicCircuit c = new LogicCircuit("counter");
        Wire clk = c.addInput("clk");
        Wire nrst = c.addInput("nrst");
        Wire[] q = new Wire[BITS];
        for (int i = 0; i < BITS; i++) {
            q[i] = c.addWire("q[" + i + "]");
        }
        // carry[i] : tous les bits de rang inférieur à i valent 1, le bit i doit basculer.
        Wire carry2 = c.addWire("carry2");
        Wire carry3 = c.addWire("carry3");
        c.addGate(new Gate("and_c2", GateType.AND, LogicTestCircuits.AND, carry2, q[0], q[1]));
        c.addGate(new Gate("and_c3", GateType.AND, LogicTestCircuits.AND, carry3, q[0], q[1], q[2]));
        Wire[] carries = {null, q[0], carry2, carry3};

        for (int i = 0; i < BITS; i++) {
            Wire next = c.addWire("next" + i);
            Wire d = c.addWire("d" + i);
            c.addGate(i == 0
                    ? new Gate("inv0", GateType.NOT, LogicTestCircuits.NOT, next, q[0])
                    : new Gate("xor" + i, GateType.XOR, LogicTestCircuits.XOR, next, q[i], carries[i]));
            c.addGate(new Gate("rst" + i, GateType.AND, LogicTestCircuits.AND, d, next, nrst));
            c.addGate(new Gate("ff" + i, GateType.D_FLIP_FLOP, LogicTestCircuits.FLIP_FLOP, q[i], d, clk));
            c.addOutput("q[" + i + "]", q[i]);
        }
        return NetlistCompiler.compile(c);
    }

    /** Fait passer l'horloge à 1 puis à 0, une demi-période chacun. */
    private static void clockPulse(EventSimulator sim, long periodPs) {
        long startPs = sim.timePs();
        sim.setInput("clk", Signal.HIGH);
        sim.scheduleInput("clk", Signal.LOW, startPs + periodPs / 2);
        assertFalse(sim.runUntil(startPs + periodPs, LARGE_BUDGET).late());
    }

    private static void countEdges(long periodPs) {
        EventSimulator sim = new EventSimulator(counter());
        sim.setInput("clk", Signal.LOW);
        sim.setInput("nrst", Signal.LOW);
        sim.runUntil(1_000 * NS, LARGE_BUDGET);
        assertEquals(Signal.X, sim.output("q[0]"), "avant le premier front, l'état est inconnu");
        clockPulse(sim, periodPs);
        assertEquals(0, LogicTestCircuits.readBus(sim, "q", BITS), "reset synchrone");

        sim.setInput("nrst", Signal.HIGH);
        sim.runUntil(sim.timePs() + 1_000 * NS, LARGE_BUDGET);
        for (int edge = 1; edge <= 40; edge++) { // 40 fronts : plus de deux tours complets
            clockPulse(sim, periodPs);
            assertEquals(edge % 16, LogicTestCircuits.readBus(sim, "q", BITS), "front n° " + edge);
        }

        sim.setInput("nrst", Signal.LOW);
        sim.runUntil(sim.timePs() + 1_000 * NS, LARGE_BUDGET);
        clockPulse(sim, periodPs);
        assertEquals(0, LogicTestCircuits.readBus(sim, "q", BITS), "reset en cours de comptage (8 → 0)");
    }

    @Test
    @DisplayName("Jalon MVP : compteur 4 bits sur 40 fronts, horloge à 1 MHz")
    void counterSlowClock() {
        countEdges(1_000 * NS);
    }

    @Test
    @DisplayName("Le compteur fonctionne à la fréquence maximale annoncée par l'analyse temporelle")
    void counterAtMaxFrequency() {
        // Chemin critique : ff0 → and_c2 ou and_c3 → xor → rst → bascule
        // = 20 (t_clk→q) + 12 (AND) + 15 (XOR) + 12 (AND) + 5 (t_setup) = 64 ns, soit 15,6 MHz.
        TimingReport report = TimingAnalyzer.analyze(counter());
        assertEquals(64 * NS, report.minPeriodPs());
        assertEquals(List.of(), NetlistChecker.check(counter()));
        countEdges(64 * NS);
    }
}
