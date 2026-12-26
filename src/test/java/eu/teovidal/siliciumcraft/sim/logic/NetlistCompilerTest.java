package eu.teovidal.siliciumcraft.sim.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Aplatissement de la hiérarchie et refus des circuits mal construits. */
class NetlistCompilerTest {

    /** Vérifie que l'action échoue et que le message contient chacun des extraits. */
    private static void assertInvalid(Runnable action, String... excerpts) {
        InvalidCircuitException e = assertThrows(InvalidCircuitException.class, action::run);
        for (String excerpt : excerpts) {
            assertTrue(e.getMessage().contains(excerpt),
                    "« " + excerpt + " » absent du message : " + e.getMessage());
        }
    }

    /** Circuit à une entrée et une sortie qui ne contient que des copies en série d'un autre. */
    private static LogicCircuit chain(String name, String childName, int copies) {
        LogicCircuit circuit = new LogicCircuit(name);
        Wire previous = circuit.addInput("in");
        for (int i = 0; i < copies; i++) {
            Wire next = circuit.addWire("w" + i);
            circuit.addSubcircuit(new Subcircuit("u" + i, childName, Map.of("in", previous, "out", next)));
            previous = next;
        }
        circuit.addOutput("out", previous);
        return circuit;
    }

    private static LogicCircuit inverter() {
        LogicCircuit circuit = new LogicCircuit("inverter");
        Wire in = circuit.addInput("in");
        Wire out = circuit.addWire("out");
        circuit.addGate(new Gate("not", GateType.NOT, LogicTestCircuits.NOT, out, in));
        circuit.addOutput("out", out);
        return circuit;
    }

    @Test
    @DisplayName("Deux niveaux de hiérarchie : noms complets, fils fusionnés, indices du parent conservés")
    void flattening() {
        // top contient 3 « pair », chacun contient 2 « inverter » : 3 × 2 = 6 portes.
        LogicCircuit pair = chain("pair", "inverter", 2);
        LogicCircuit top = chain("top", "pair", 3);
        Netlist netlist = NetlistCompiler.compile(top, List.of(pair, inverter()));

        assertEquals(List.of("u0/u0/not", "u0/u1/not", "u1/u0/not", "u1/u1/not", "u2/u0/not", "u2/u1/not"),
                netlist.gates().stream().map(Gate::name).toList());
        // Fils : in, w0, w1, w2 du parent, plus un fil interne (w0) par « pair » = 7.
        assertEquals(7, netlist.wires().size());
        assertEquals(top.wires(), netlist.wires().subList(0, top.wires().size()));
        // La sortie du 1er « pair » et l'entrée du 2e sont le même fil w0 du parent.
        assertEquals(netlist.gate("u0/u1/not").output(), netlist.gate("u1/u0/not").inputs().get(0));
        assertEquals("w0", netlist.gate("u0/u1/not").output().name());
        assertEquals("u0/w0", netlist.gate("u0/u0/not").output().name());
    }

    @Test
    @DisplayName("Récursion directe et indirecte détectée, avec le chemin fautif")
    void recursion() {
        assertInvalid(() -> NetlistCompiler.compile(chain("a", "a", 1), List.of(chain("a", "a", 1))),
                "Récursion", "a → a");

        LogicCircuit cpu = chain("cpu", "alu", 1);
        LogicCircuit alu = chain("alu", "shifter", 1);
        LogicCircuit shifter = chain("shifter", "cpu", 1);
        assertInvalid(() -> NetlistCompiler.compile(cpu, List.of(cpu, alu, shifter)),
                "Récursion", "cpu → alu → shifter → cpu");
    }

    @Test
    @Timeout(10)
    @DisplayName("Hiérarchie trop profonde ou explosive refusée rapidement")
    void sizeLimits() {
        // Chaîne de circuits level0 → level1 → … → inverter, sans récursion.
        List<LogicCircuit> deep = new ArrayList<>(List.of(inverter()));
        List<LogicCircuit> bomb = new ArrayList<>(List.of(inverter()));
        String child = "inverter";
        for (int level = NetlistCompiler.MAX_DEPTH; level >= 0; level--) {
            deep.add(chain("level" + level, child, 1));
            child = "level" + level;
        }
        assertInvalid(() -> NetlistCompiler.compile(deep.get(deep.size() - 1), deep), "trop profonde");

        // 25 niveaux de 2 copies : 2^25 = 33 millions d'inverseurs une fois aplati.
        child = "inverter";
        for (int level = 24; level >= 0; level--) {
            bomb.add(chain("bomb" + level, child, 2));
            child = "bomb" + level;
        }
        assertInvalid(() -> NetlistCompiler.compile(bomb.get(bomb.size() - 1), bomb), "trop grand");
    }

    @Test
    @DisplayName("Fil lu sans aucune source")
    void undrivenWire() {
        LogicCircuit circuit = new LogicCircuit("top");
        Wire a = circuit.addInput("a");
        Wire floating = circuit.addWire("oublie");
        Wire y = circuit.addWire("y");
        circuit.addGate(new Gate("g", GateType.NAND, LogicTestCircuits.NAND, y, a, floating));
        assertInvalid(() -> NetlistCompiler.compile(circuit), "oublie");
    }

    @Test
    @DisplayName("Mauvais branchement d'un sous-circuit")
    void badConnections() {
        LogicCircuit unknown = chain("top", "absent", 1);
        assertInvalid(() -> NetlistCompiler.compile(unknown), "u0", "inconnu", "absent");

        LogicCircuit missingInput = new LogicCircuit("top");
        Wire w = missingInput.addWire("w");
        missingInput.addSubcircuit(new Subcircuit("u0", "inverter", Map.of("out", w)));
        assertInvalid(() -> NetlistCompiler.compile(missingInput, List.of(inverter())), "non reliée", "in");

        LogicCircuit wrongPort = new LogicCircuit("top");
        Wire a = wrongPort.addInput("a");
        wrongPort.addSubcircuit(new Subcircuit("u0", "inverter", Map.of("in", a, "sortie", a)));
        assertInvalid(() -> NetlistCompiler.compile(wrongPort, List.of(inverter())), "sortie");
    }

    @Test
    @DisplayName("Sous-circuit qui relie une entrée à une sortie : les deux fils du parent n'en font qu'un")
    void feedThrough() {
        LogicCircuit wireOnly = new LogicCircuit("wire_only");
        wireOnly.addOutput("out", wireOnly.addInput("in"));
        Netlist netlist = NetlistCompiler.compile(chain("top", "wire_only", 3), List.of(wireOnly));
        EventSimulator sim = new EventSimulator(netlist);
        sim.setInput("in", Signal.HIGH);
        sim.runUntilStable(100);
        assertEquals(Signal.HIGH, sim.output("out"));
    }

    @Test
    @DisplayName("Sortie interne exposée sur deux ports : les deux fils du parent sont fusionnés")
    void sharedOutputMergesParentWires() {
        LogicCircuit fork = new LogicCircuit("fork");
        Wire in = fork.addInput("in");
        Wire out = fork.addWire("out");
        fork.addGate(new Gate("not", GateType.NOT, LogicTestCircuits.NOT, out, in));
        fork.addOutput("x", out);
        fork.addOutput("y", out);

        LogicCircuit top = new LogicCircuit("top");
        Wire a = top.addInput("a");
        Wire x = top.addWire("x");
        Wire y = top.addWire("y");
        Wire z = top.addWire("z");
        top.addGate(new Gate("g", GateType.NOT, LogicTestCircuits.NOT, z, y)); // lit avant la fusion
        top.addSubcircuit(new Subcircuit("u0", "fork", Map.of("in", a, "x", x, "y", y)));
        top.addOutput("y", y);
        top.addOutput("z", z);
        Netlist netlist = NetlistCompiler.compile(top, List.of(fork));
        assertEquals(top.wires(), netlist.wires());

        EventSimulator sim = new EventSimulator(netlist);
        sim.setInput("a", Signal.LOW);
        sim.runUntilStable(LogicTestCircuits.LARGE_BUDGET);
        assertEquals(Signal.HIGH, sim.signal(x));
        assertEquals(Signal.HIGH, sim.signal(y));
        assertEquals(Signal.HIGH, sim.output("y"));
        assertEquals(Signal.LOW, sim.output("z"));
        assertEquals(List.of(), NetlistChecker.check(netlist));
    }

    @Test
    @DisplayName("Fils fusionnés pilotés en 0 et en 1 : court-circuit signalé sur les deux")
    void mergedWiresShort() {
        LogicCircuit fork = new LogicCircuit("fork");
        Wire k = fork.addWire("k");
        fork.addOutput("x", k);
        fork.addOutput("y", k);
        LogicCircuit top = new LogicCircuit("top");
        Wire zero = top.addConstant("zero", Signal.LOW);
        Wire one = top.addConstant("one", Signal.HIGH);
        top.addSubcircuit(new Subcircuit("u0", "fork", Map.of("x", zero, "y", one)));
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(top, List.of(fork)));
        sim.runUntilStable(LogicTestCircuits.LARGE_BUDGET);
        assertTrue(sim.isInConflict(zero));
        assertTrue(sim.isInConflict(one));
        assertEquals(Set.of(zero, one), sim.conflicts());
        sim.resetStatistics();
        assertEquals(Set.of(zero, one), sim.conflicts());
    }

    @Test
    @Timeout(10)
    @DisplayName("Les ports comptent dans le plafond, et leur vérification reste rapide")
    void portLimits() {
        LogicCircuit manyOutputs = new LogicCircuit("many_outputs");
        Wire k = manyOutputs.addConstant("k", Signal.LOW);
        for (int i = 0; i < 1_000; i++) {
            manyOutputs.addOutput("o" + i, k);
        }
        LogicCircuit top = new LogicCircuit("top");
        for (int i = 0; i < 600; i++) {
            top.addSubcircuit(new Subcircuit("u" + i, "many_outputs", Map.of()));
        }
        assertInvalid(() -> NetlistCompiler.compile(top, List.of(manyOutputs)), "trop grand");

        LogicCircuit manyInputs = new LogicCircuit("many_inputs");
        LogicCircuit parent = new LogicCircuit("parent");
        Wire a = parent.addInput("a");
        Map<String, Wire> connections = new HashMap<>();
        for (int i = 0; i < 100_000; i++) {
            manyInputs.addInput("i" + i);
            connections.put("i" + i, a);
        }
        parent.addSubcircuit(new Subcircuit("u0", "many_inputs", connections));
        NetlistCompiler.compile(parent, List.of(manyInputs));
    }

    @Test
    @DisplayName("Les fils seuls comptent dans le plafond")
    void wireLimit() {
        LogicCircuit circuit = new LogicCircuit("wires");
        for (int i = 0; i <= NetlistCompiler.MAX_ELEMENTS; i++) {
            circuit.addWire("w" + i);
        }
        assertInvalid(() -> NetlistCompiler.compile(circuit), "trop grand");
    }

    @Test
    @DisplayName("Constante d'un sous-circuit conservée, sortie non reliée acceptée")
    void subcircuitConstantAndFloatingOutput() {
        LogicCircuit child = new LogicCircuit("child");
        Wire k = child.addConstant("k", Signal.HIGH);
        Wire nk = child.addWire("nk");
        child.addGate(new Gate("not", GateType.NOT, LogicTestCircuits.NOT, nk, k));
        child.addOutput("used", nk);
        child.addOutput("unused", k);
        LogicCircuit top = new LogicCircuit("top");
        Wire y = top.addWire("y");
        top.addSubcircuit(new Subcircuit("u0", "child", Map.of("used", y)));
        top.addOutput("y", y);
        EventSimulator sim = new EventSimulator(NetlistCompiler.compile(top, List.of(child)));
        sim.runUntilStable(LogicTestCircuits.LARGE_BUDGET);
        assertEquals(Signal.LOW, sim.output("y"));
    }

    @Test
    @DisplayName("Noms en double, noms invalides et fils étrangers refusés")
    void badNamesAndWires() {
        LogicCircuit circuit = new LogicCircuit("top");
        Wire a = circuit.addInput("a");
        Wire y = circuit.addWire("y");
        circuit.addGate(new Gate("g", GateType.NOT, LogicTestCircuits.NOT, y, a));

        assertInvalid(() -> circuit.addWire("y"), "déjà utilisé");
        assertInvalid(() -> circuit.addOutput("a", y), "déjà utilisé");
        assertInvalid(() -> circuit.addGate(new Gate("g", GateType.NOT, LogicTestCircuits.NOT, y, a)),
                "déjà utilisé");
        assertInvalid(() -> circuit.addWire("x/y"), "invalide");
        assertInvalid(() -> circuit.addOutput("s", new Wire(0, "ailleurs")), "autre circuit");
        assertInvalid(() -> NetlistCompiler.compile(circuit, List.of(inverter(), inverter())), "même nom");
    }

    @Test
    @DisplayName("Porte : nombre d'entrées et retard vérifiés")
    void gateValidation() {
        Wire a = new Wire(0, "a");
        Wire y = new Wire(1, "y");
        assertThrows(IllegalArgumentException.class,
                () -> new Gate("g", GateType.NAND, LogicTestCircuits.NAND, y, a));
        assertThrows(IllegalArgumentException.class,
                () -> new Gate("g", GateType.NOT, LogicTestCircuits.combinational(0), y, a));
        // Une bascule doit avoir un t_clk→q : une fiche de porte simple ne convient pas.
        assertThrows(IllegalArgumentException.class,
                () -> new Gate("g", GateType.D_FLIP_FLOP, LogicTestCircuits.NAND, y, a, a));
    }
}
