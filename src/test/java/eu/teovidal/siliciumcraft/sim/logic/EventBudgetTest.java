package eu.teovidal.siliciumcraft.sim.logic;

import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.FLIP_FLOP;
import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.LARGE_BUDGET;
import static eu.teovidal.siliciumcraft.sim.logic.LogicTestCircuits.NS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le budget compte les évaluations : un front d'horloge n'est qu'un événement, mais il en coûte beaucoup. */
class EventBudgetTest {

    private static final int FLIP_FLOPS = 100;

    /** Registre à décalage : D de la première bascule sur l'entrée « d », puis Q vers D. */
    private static Netlist shiftRegister() {
        LogicCircuit circuit = new LogicCircuit("registre");
        Wire data = circuit.addInput("d");
        Wire clock = circuit.addInput("clk");
        for (int i = 0; i < FLIP_FLOPS; i++) {
            Wire q = circuit.addWire("q" + i);
            circuit.addGate(new Gate("ff" + i, GateType.D_FLIP_FLOP, FLIP_FLOP, q, data, clock));
            data = q;
        }
        circuit.addOutput("q", data);
        return NetlistCompiler.compile(circuit);
    }

    private static void edge(EventSimulator simulator, Signal clock, Signal data, int budget) {
        simulator.setInput("d", data);
        simulator.setInput("clk", clock);
        while (simulator.runUntil(simulator.timePs() + 100 * NS, budget).late()) {
            // la date est interrompue au milieu de ses évaluations : on reprend
        }
    }

    @Test
    @DisplayName("Un front sur 100 bascules coûte ces évaluations, pas seulement un événement")
    void chargesEvaluations() {
        EventSimulator simulator = new EventSimulator(shiftRegister());
        edge(simulator, Signal.LOW, Signal.LOW, LARGE_BUDGET);
        simulator.setInput("clk", Signal.HIGH);
        RunResult result = simulator.runUntil(simulator.timePs(), LARGE_BUDGET);
        assertTrue(result.processedEvents() > FLIP_FLOPS - 2 * EventSimulator.FREE_EVALUATIONS_PER_EVENT
                - EventSimulator.FREE_EVALUATIONS_PER_DATE, "consommé : " + result.processedEvents());
    }

    @Test
    @DisplayName("Interrompu par tranches, même sauvegardé au milieu d'une date : même état qu'en une fois")
    void resumesInTheMiddleOfADate() {
        Netlist netlist = shiftRegister();
        EventSimulator whole = new EventSimulator(netlist);
        EventSimulator sliced = new EventSimulator(netlist);
        for (int i = 0; i < 8; i++) {
            Signal clock = Signal.of(i % 2 == 1);
            Signal data = Signal.of(i % 4 < 2);
            edge(whole, clock, data, LARGE_BUDGET);
            sliced.setInput("d", data);
            sliced.setInput("clk", clock);
            long target = sliced.timePs() + 100 * NS;
            // Sauvegarde et reprise au milieu de la date, puis le reste par tranches.
            if (sliced.runUntil(target, 7).late()) {
                long remaining = target - sliced.timePs();
                sliced = new EventSimulator(netlist, sliced.save());
                while (sliced.runUntil(remaining, 7).late()) {
                    // chaque appel avance
                }
            }
            SimulatorState expected = whole.save();
            assertEquals(expected, sliced.save(), "front " + i);
            whole = new EventSimulator(netlist, expected);
            sliced = new EventSimulator(netlist, sliced.save());
        }
    }
}
