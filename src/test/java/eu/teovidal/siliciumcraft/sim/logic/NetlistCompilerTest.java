package eu.teovidal.siliciumcraft.sim.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    @DisplayName("Sous-circuit dont une entrée est reliée directement à une sortie : refusé")
    void feedThrough() {
        LogicCircuit wireOnly = new LogicCircuit("wire_only");
        wireOnly.addOutput("out", wireOnly.addInput("in"));
        assertInvalid(() -> NetlistCompiler.compile(chain("top", "wire_only", 1), List.of(wireOnly)),
                "wire_only", "BUFFER");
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
