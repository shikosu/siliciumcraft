package eu.teovidal.siliciumcraft.sim.logic;

import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.LARGE_BUDGET;
import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.NS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Retards, bus 3 états, budget et statistiques du simulateur événementiel. */
class EventSimulatorTest {

    /** Inverseur de 10 ns : entrée « a », sortie « y ». */
    private static EventSimulator inverter() {
        LogicCircuit c = new LogicCircuit("inverter");
        Wire a = c.addInput("a");
        Wire y = c.addWire("y");
        c.addGate(new Gate("inv", GateType.NOT, LogicTestCircuits.combinational(10 * NS), y, a));
        c.addOutput("y", y);
        return new EventSimulator(NetlistCompiler.compile(c));
    }

    // ---------------------------------------------------------------------
    // Retards
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("La sortie change exactement t_pd après l'entrée")
    void propagationDelay() {
        EventSimulator sim = inverter();
        assertEquals(Signal.X, sim.output("y"), "indéterminée au démarrage");

        sim.setInput("a", Signal.LOW);
        sim.runUntil(10 * NS - 1, LARGE_BUDGET);
        assertEquals(Signal.X, sim.output("y"), "1 ps avant l'échéance");
        sim.runUntil(10 * NS, LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("y"));
        assertEquals(10 * NS, sim.timePs());
    }

    @Test
    @DisplayName("Retard inertiel : une impulsion plus courte que t_pd disparaît")
    void inertialDelay() {
        EventSimulator sim = inverter();
        sim.setInput("a", Signal.HIGH);
        sim.runUntil(100 * NS, LARGE_BUDGET);
        assertEquals(Signal.LOW, sim.output("y"));

        // Impulsion de 4 ns < 10 ns : la sortie ne bouge pas, et reste juste ensuite.
        sim.scheduleInput("a", Signal.LOW, 100 * NS);
        sim.scheduleInput("a", Signal.HIGH, 104 * NS);
        sim.runUntil(200 * NS, LARGE_BUDGET);
        assertEquals(Signal.LOW, sim.output("y"));
        assertEquals(0, sim.toggleCount("inv"));

        // Impulsion de 12 ns > 10 ns : recopiée (inversée) avec 10 ns de retard, de 210 à 222 ns.
        sim.scheduleInput("a", Signal.LOW, 200 * NS);
        sim.scheduleInput("a", Signal.HIGH, 212 * NS);
        sim.runUntil(210 * NS, LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("y"));
        sim.runUntil(222 * NS - 1, LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("y"));
        sim.runUntil(222 * NS, LARGE_BUDGET);
        assertEquals(Signal.LOW, sim.output("y"));
        assertEquals(2, sim.toggleCount("inv"));
    }

    @Test
    @DisplayName("Entrées simultanées : une seule évaluation, sans parasite, quel que soit l'ordre")
    void simultaneousInputs() {
        // XOR de 1 ps : si a et b étaient traités l'un après l'autre, y pourrait basculer.
        LogicCircuit c = new LogicCircuit("xor");
        Wire a = c.addInput("a");
        Wire b = c.addInput("b");
        Wire y = c.addWire("y");
        c.addGate(new Gate("xor", GateType.XOR, LogicTestCircuits.combinational(1), y, a, b));
        c.addOutput("y", y);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));

        sim.setInput("a", Signal.LOW);
        sim.setInput("b", Signal.HIGH);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("y"));

        sim.setInput("a", Signal.HIGH);
        sim.setInput("b", Signal.LOW);
        RunResult result = sim.runUntilStable(LARGE_BUDGET);
        assertEquals(2, result.processedEvents(), "les deux entrées, rien d'autre");

        // Deux ordres pour la même entrée à la même date : le dernier l'emporte.
        sim.setInput("a", Signal.LOW);
        sim.setInput("a", Signal.HIGH);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(0, sim.toggleCount("xor"));
    }

    // ---------------------------------------------------------------------
    // Bus 3 états
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Bus 3 états : partage, haute impédance et conflit")
    void triStateBus() {
        LogicCircuit c = new LogicCircuit("bus");
        Wire d0 = c.addInput("d0");
        Wire e0 = c.addInput("e0");
        Wire d1 = c.addInput("d1");
        Wire e1 = c.addInput("e1");
        Wire bus = c.addWire("bus");
        GateSpecs specs = LogicTestCircuits.combinational(8 * NS);
        c.addGate(new Gate("t0", GateType.TRI_STATE, specs, bus, d0, e0));
        c.addGate(new Gate("t1", GateType.TRI_STATE, specs, bus, d1, e1));
        c.addOutput("bus", bus);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));

        sim.setInput("d0", Signal.LOW);
        sim.setInput("d1", Signal.HIGH);

        // e0 e1 | bus   avec d0 = 0 et d1 = 1
        assertEquals(Signal.Z, drive(sim, Signal.LOW, Signal.LOW), "personne ne pilote");
        assertEquals(Signal.LOW, drive(sim, Signal.HIGH, Signal.LOW), "t0 seul");
        // Passage de relais simultané : t0 se retire et t1 prend la main à la même date.
        assertEquals(Signal.HIGH, drive(sim, Signal.LOW, Signal.HIGH), "t1 seul");
        // Et dans l'autre sens : une date est traitée en bloc, donc l'ordre des portes ne joue pas.
        assertEquals(Signal.LOW, drive(sim, Signal.HIGH, Signal.LOW), "t0 seul");
        assertEquals(Set.of(), sim.conflicts(), "aucun conflit jusqu'ici, même fugitif");

        assertEquals(Signal.X, drive(sim, Signal.HIGH, Signal.HIGH), "court-circuit 0 contre 1");
        assertTrue(sim.isInConflict(bus));
        assertEquals(Set.of(bus), sim.conflicts());

        // Mêmes niveaux des deux côtés : les sorties sont d'accord, plus de conflit.
        sim.setInput("d0", Signal.HIGH);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("bus"));
        assertFalse(sim.isInConflict(bus));
        assertEquals(Set.of(bus), sim.conflicts(), "le conflit passé reste mémorisé");
        sim.resetStatistics();
        assertEquals(Set.of(), sim.conflicts());
    }

    private static Signal drive(EventSimulator sim, Signal enable0, Signal enable1) {
        sim.setInput("e0", enable0);
        sim.setInput("e1", enable1);
        sim.runUntilStable(LARGE_BUDGET);
        return sim.output("bus");
    }

    @Test
    @DisplayName("Constante 0 : une NAND donne 1 même si l'autre entrée n'est pas branchée")
    void constantInput() {
        LogicCircuit c = new LogicCircuit("constant");
        Wire a = c.addInput("a");
        Wire zero = c.addConstant("zero", Signal.LOW);
        Wire y = c.addWire("y");
        c.addGate(new Gate("g", GateType.NAND, LogicTestCircuits.NAND, y, a, zero));
        c.addOutput("y", y);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Signal.Z, sim.signal(a));
        assertEquals(Signal.HIGH, sim.output("y"));
    }

    // ---------------------------------------------------------------------
    // Mémoires
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Verrou SR câblé avec deux NAND : signalé comme boucle, mais simulé correctement")
    void latchFromGates() {
        // Q = NAND(nS, nQ), nQ = NAND(nR, Q) : entrées actives à 0.
        LogicCircuit c = new LogicCircuit("nand_latch");
        Wire nSet = c.addInput("nS");
        Wire nReset = c.addInput("nR");
        Wire q = c.addWire("q");
        Wire nq = c.addWire("nq");
        c.addGate(new Gate("g1", GateType.NAND, LogicTestCircuits.NAND, q, nSet, nq));
        c.addGate(new Gate("g2", GateType.NAND, LogicTestCircuits.NAND, nq, nReset, q));
        c.addOutput("q", q);
        Netlist netlist = NetlistCompiler.compile(c);
        assertEquals(1, NetlistChecker.check(netlist).size());

        EventSimulator sim = new EventSimulator(netlist);
        // Séquence du banc d'invention : set, maintien, reset, maintien.
        Signal[][] steps = { // nS, nR, Q attendu
                {Signal.LOW, Signal.HIGH, Signal.HIGH},
                {Signal.HIGH, Signal.HIGH, Signal.HIGH},
                {Signal.HIGH, Signal.LOW, Signal.LOW},
                {Signal.HIGH, Signal.HIGH, Signal.LOW},
        };
        for (Signal[] step : steps) {
            sim.setInput("nS", step[0]);
            sim.setInput("nR", step[1]);
            assertFalse(sim.runUntilStable(LARGE_BUDGET).late());
            assertEquals(step[2], sim.output("q"));
        }
    }

    /** Bascule D seule : entrées « d » et « clk », sortie « q ». */
    private static EventSimulator flipFlop() {
        LogicCircuit c = new LogicCircuit("ff");
        Wire d = c.addInput("d");
        Wire clk = c.addInput("clk");
        Wire q = c.addWire("q");
        c.addGate(new Gate("ff", GateType.D_FLIP_FLOP, LogicTestCircuits.FLIP_FLOP, q, d, clk));
        c.addOutput("q", q);
        return new EventSimulator(NetlistCompiler.compile(c));
    }

    @Test
    @DisplayName("Bascule D : D qui change entre le front et t_clk→q ne perturbe pas la sortie")
    void flipFlopKeepsCapturedValue() {
        EventSimulator sim = flipFlop();
        sim.setInput("clk", Signal.LOW);
        sim.setInput("d", Signal.HIGH);
        sim.scheduleInput("clk", Signal.HIGH, 100 * NS); // capture 1, visible à 120 ns
        sim.scheduleInput("d", Signal.LOW, 105 * NS);    // trop tard pour ce front
        sim.runUntil(120 * NS - 1, LARGE_BUDGET);
        assertEquals(Signal.X, sim.output("q"));
        sim.runUntil(300 * NS, LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("q"));
        sim.setInput("clk", Signal.LOW);
        sim.runUntil(400 * NS, LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("q"), "un front descendant ne capture rien");
    }

    @Test
    @DisplayName("Bascule D : D et CLK à la même date, la nouvelle valeur de D est capturée dans les deux ordres")
    void flipFlopSimultaneousDataAndClock() {
        for (boolean clockFirst : new boolean[] {true, false}) {
            EventSimulator sim = flipFlop();
            sim.setInput("clk", Signal.LOW);
            sim.setInput("d", Signal.LOW);
            sim.runUntil(100 * NS, LARGE_BUDGET);
            sim.setInput(clockFirst ? "clk" : "d", Signal.HIGH);
            sim.setInput(clockFirst ? "d" : "clk", Signal.HIGH);
            sim.runUntil(200 * NS, LARGE_BUDGET);
            assertEquals(Signal.HIGH, sim.output("q"), "horloge en premier : " + clockFirst);
        }
    }

    // ---------------------------------------------------------------------
    // Budget
    // ---------------------------------------------------------------------

    /** Anneau NAND (10 ns) → NOT (12 ns) → NOT (15 ns) → NAND, démarré par « en ». */
    private static EventSimulator ringOscillator() {
        LogicCircuit c = new LogicCircuit("ring");
        Wire en = c.addInput("en");
        Wire r1 = c.addWire("r1");
        Wire r2 = c.addWire("r2");
        Wire r3 = c.addWire("r3");
        c.addGate(new Gate("g1", GateType.NAND, LogicTestCircuits.combinational(10 * NS), r1, en, r3));
        c.addGate(new Gate("g2", GateType.NOT, LogicTestCircuits.combinational(12 * NS), r2, r1));
        c.addGate(new Gate("g3", GateType.NOT, LogicTestCircuits.combinational(15 * NS), r3, r2));
        c.addOutput("osc", r3);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));
        sim.setInput("en", Signal.LOW); // en = 0 force r1 = 1 : l'anneau quitte l'état X
        sim.runUntil(100 * NS, LARGE_BUDGET);
        sim.resetStatistics();
        return sim;
    }

    @Test
    @Timeout(10)
    @DisplayName("Oscillateur en anneau : le budget l'arrête, puis il reprend")
    void ringOscillatorExhaustsBudget() {
        EventSimulator sim = ringOscillator();
        sim.setInput("en", Signal.HIGH);

        // L'anneau tourne à vide : 1 événement d'entrée à 100 ns, puis 1 événement par porte.
        // Un tour = 10 + 12 + 15 = 37 ns et 3 événements.
        // Budget 1 + 300 : 100 tours, soit t = 100 + 3700 ns.
        RunResult first = sim.runUntilStable(301);
        assertEquals(new RunResult(3_800 * NS, 301, true), first);
        // Le même appel reprend : 300 événements de plus = 3700 ns de plus.
        RunResult second = sim.runUntilStable(300);
        assertEquals(new RunResult(7_500 * NS, 300, true), second);
    }

    @Test
    @DisplayName("Oscillateur en anneau : période = 2 × somme des retards")
    void ringOscillatorPeriod() {
        EventSimulator sim = ringOscillator();
        sim.setInput("en", Signal.HIGH);
        // g1 bascule à 100 + 10 + 37·k ns. Jusqu'à 100 + 7400 ns : k = 0 … 199, donc 200 fois,
        // soit 100 périodes de 74 ns = 2 × 37 ns.
        RunResult result = sim.runUntil(7_500 * NS, LARGE_BUDGET);
        assertFalse(result.late());
        assertEquals(7_500 * NS, result.timePs());
        assertEquals(200, sim.toggleCount("g1"));
    }

    @Test
    @DisplayName("Avancer événement par événement donne le même résultat que d'un seul coup")
    void resumeIsTransparent() {
        Netlist netlist = LogicTestCircuits.rippleAdder(8);
        EventSimulator oneShot = new EventSimulator(netlist);
        EventSimulator stepByStep = new EventSimulator(netlist);
        for (EventSimulator sim : new EventSimulator[] {oneShot, stepByStep}) {
            LogicTestCircuits.setBus(sim, "a", 8, 0b1010_1101);
            LogicTestCircuits.setBus(sim, "b", 8, 0b0101_0111);
            sim.setInput("cin", Signal.HIGH);
        }
        RunResult expected = oneShot.runUntilStable(LARGE_BUDGET);

        int calls = 0;
        RunResult last;
        do {
            last = stepByStep.runUntilStable(1);
            assertTrue(last.processedEvents() <= 1);
            calls++;
        } while (last.late());

        assertEquals(expected.timePs(), last.timePs());
        // Un appel par événement ; le dernier appel consomme le dernier événement.
        assertEquals(expected.processedEvents(), calls);
        for (Wire wire : netlist.wires()) {
            assertEquals(oneShot.signal(wire), stepByStep.signal(wire), wire.name());
        }
        for (Gate gate : netlist.gates()) {
            assertEquals(oneShot.toggleCount(gate.name()), stepByStep.toggleCount(gate.name()), gate.name());
        }
    }

    @Test
    @DisplayName("Un événement annulé reste dans la file, compte dans le budget et n'avance pas le temps")
    void cancelledEventCountsInBudget() {
        EventSimulator sim = inverter();
        sim.setInput("a", Signal.LOW);          // y ← 1 prévu à 10 ns…
        sim.runUntil(NS, LARGE_BUDGET);
        sim.setInput("a", Signal.HIGH);         // … annulé à 1 ns, remplacé par y ← 0 à 11 ns
        // Entrée, événement périmé de 10 ns, événement de 11 ns.
        assertEquals(new RunResult(NS, 1, true), sim.runUntilStable(1));
        assertEquals(new RunResult(NS, 1, true), sim.runUntilStable(1), "périmé : le temps n'avance pas");
        assertEquals(new RunResult(11 * NS, 1, false), sim.runUntilStable(1));
        assertEquals(Signal.LOW, sim.output("y"));
    }

    @Test
    @Timeout(10)
    @DisplayName("Porte lente attaquée par un signal rapide : la file reste bornée")
    void cancelledEventsDoNotPileUp() {
        LogicCircuit c = new LogicCircuit("ring_slow");
        Wire en = c.addInput("en");
        Wire r1 = c.addWire("r1");
        Wire r2 = c.addWire("r2");
        Wire r3 = c.addWire("r3");
        Wire y = c.addWire("y");
        c.addGate(new Gate("g1", GateType.NAND, LogicTestCircuits.combinational(10 * NS), r1, en, r3));
        c.addGate(new Gate("g2", GateType.NOT, LogicTestCircuits.combinational(12 * NS), r2, r1));
        c.addGate(new Gate("g3", GateType.NOT, LogicTestCircuits.combinational(15 * NS), r3, r2));
        c.addGate(new Gate("slow", GateType.NOT, LogicTestCircuits.combinational(100_000_000 * NS), y, r3));
        c.addOutput("y", y);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));
        sim.setInput("en", Signal.LOW);
        sim.runUntil(100 * NS, LARGE_BUDGET);
        sim.setInput("en", Signal.HIGH);

        assertFalse(sim.runUntil(1_000_000 * NS, LARGE_BUDGET).late()); // ~27 000 annulations
        assertTrue(sim.queuedEventCount() < 3_000, "file : " + sim.queuedEventCount());
    }

    // ---------------------------------------------------------------------
    // Conflits, verrou SR, budget de runUntil
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Un court-circuit permanent reste listé après resetStatistics()")
    void permanentConflictSurvivesReset() {
        LogicCircuit c = new LogicCircuit("short");
        Wire a = c.addInput("a");
        Wire b = c.addInput("b");
        Wire y = c.addWire("y");
        c.addGate(new Gate("g1", GateType.BUFFER, LogicTestCircuits.NOT, y, a));
        c.addGate(new Gate("g2", GateType.BUFFER, LogicTestCircuits.NOT, y, b));
        c.addOutput("y", y);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));
        sim.setInput("a", Signal.LOW);
        sim.setInput("b", Signal.HIGH);
        sim.runUntilStable(LARGE_BUDGET);
        sim.resetStatistics();
        sim.runUntilStable(LARGE_BUDGET);
        assertTrue(sim.isInConflict(y));
        assertEquals(Set.of(y), sim.conflicts());
    }

    @Test
    @DisplayName("Deux constantes opposées : conflit vu dès le démarrage")
    void constantConflictAtStartup() {
        LogicCircuit one = new LogicCircuit("one");
        one.addOutput("out", one.addConstant("k", Signal.HIGH));
        LogicCircuit c = new LogicCircuit("top");
        Wire zero = c.addConstant("zero", Signal.LOW);
        c.addSubcircuit(new Subcircuit("u0", "one", Map.of("out", zero)));
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c, List.of(one)));
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Set.of(zero), sim.conflicts());
    }

    /** Verrou SR de 10 ns : entrées « s » et « r », sortie « q », déjà remis à 0. */
    private static EventSimulator resetLatch() {
        LogicCircuit c = new LogicCircuit("sr");
        Wire s = c.addInput("s");
        Wire r = c.addInput("r");
        Wire q = c.addWire("q");
        c.addGate(new Gate("sr", GateType.SR_LATCH, LogicTestCircuits.combinational(10 * NS), q, s, r));
        c.addOutput("q", q);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(c));
        sim.setInput("s", Signal.LOW);
        sim.setInput("r", Signal.HIGH);
        sim.runUntil(50 * NS, LARGE_BUDGET);
        sim.setInput("r", Signal.LOW);
        sim.runUntil(100 * NS, LARGE_BUDGET);
        return sim;
    }

    @Test
    @DisplayName("Verrou SR : une impulsion plus courte que t_pd n'est pas mémorisée")
    void srLatchIgnoresShortPulse() {
        EventSimulator sim = resetLatch();
        sim.setInput("s", Signal.HIGH);
        sim.scheduleInput("s", Signal.LOW, 100 * NS + 1);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Signal.LOW, sim.output("q"));

        // Impulsion de t_pd exactement : mémorisée.
        long start = sim.timePs();
        sim.setInput("s", Signal.HIGH);
        sim.scheduleInput("s", Signal.LOW, start + 10 * NS);
        sim.runUntilStable(LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.output("q"));
    }

    @Test
    @DisplayName("runUntil à court de budget ne saute pas à la date demandée")
    void lateRunUntilStaysAtLastEvent() {
        EventSimulator sim = ringOscillator();
        sim.setInput("en", Signal.HIGH);
        assertEquals(new RunResult(3_800 * NS, 301, true), sim.runUntil(10_000 * NS, 301));
        assertEquals(3_800 * NS, sim.timePs());
    }

    // ---------------------------------------------------------------------
    // Puissance et erreurs d'utilisation
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Énergie = Σ énergie par commutation × nombre de commutations")
    void energy() {
        // Deux inverseurs en série, aux fiches différentes : 3 pJ et 5 pJ, 2 µW et 4 µW.
        LogicCircuit c = new LogicCircuit("chain");
        Wire a = c.addInput("a");
        Wire m = c.addWire("m");
        Wire y = c.addWire("y");
        c.addGate(new Gate("i1", GateType.NOT, GateSpecs.combinational(10 * NS, 3e-12, 2e-6, 10), m, a));
        c.addGate(new Gate("i2", GateType.NOT, GateSpecs.combinational(10 * NS, 5e-12, 4e-6, 10), y, m));
        c.addOutput("y", y);
        Netlist netlist = NetlistCompiler.compile(c);
        assertEquals(6e-6, netlist.staticPowerW(), 1e-12);

        EventSimulator sim = new EventSimulator(netlist);
        sim.setInput("a", Signal.LOW);
        sim.runUntil(1_000 * NS, LARGE_BUDGET);
        assertEquals(0.0, sim.switchingEnergyJ(), "sortir de X ne compte pas");

        for (int edge = 1; edge <= 7; edge++) {
            sim.setInput("a", Signal.of(edge % 2 == 1));
            sim.runUntil(sim.timePs() + 1_000 * NS, LARGE_BUDGET);
        }
        // 7 fronts sur a : 7 commutations par inverseur, 7 × (3 + 5) pJ = 56 pJ.
        assertEquals(7, sim.toggleCount("i1"));
        assertEquals(7, sim.toggleCount("i2"));
        assertEquals(56e-12, sim.switchingEnergyJ(), 1e-18);
        sim.resetStatistics();
        assertEquals(0.0, sim.switchingEnergyJ());
    }

    @Test
    @DisplayName("Port inconnu, date passée et budget nul refusés")
    void misuse() {
        EventSimulator sim = inverter();
        sim.runUntil(50 * NS, LARGE_BUDGET);
        assertThrows(IllegalArgumentException.class, () -> sim.setInput("inconnu", Signal.LOW));
        assertThrows(IllegalArgumentException.class, () -> sim.output("inconnu"));
        assertThrows(IllegalArgumentException.class, () -> sim.scheduleInput("a", Signal.LOW, 49 * NS));
        assertThrows(IllegalArgumentException.class, () -> sim.runUntil(49 * NS, LARGE_BUDGET));
        assertThrows(IllegalArgumentException.class, () -> sim.runUntil(60 * NS, 0));
    }
}
