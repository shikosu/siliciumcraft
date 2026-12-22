package eu.teovidal.siliciumcraft.sim.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sauvegarde et reprise d'une simulation : rien ne doit trahir l'interruption. */
class SimulatorStateTest {

    private static final int INPUTS = 4;

    /** Circuit au hasard : toutes les sortes de portes, avec boucles, mémoires et bus partagés. */
    private static Netlist randomNetlist(Random random) {
        LogicCircuit c = new LogicCircuit("random");
        List<Wire> wires = new ArrayList<>();
        for (int i = 0; i < INPUTS; i++) {
            wires.add(c.addInput("i" + i));
        }
        wires.add(c.addConstant("one", Signal.HIGH));
        int gateCount = 5 + random.nextInt(25);
        List<Wire> outputs = new ArrayList<>();
        for (int g = 0; g < gateCount; g++) {
            // Une fois sur huit, la porte partage la sortie d'une autre : bus, conflits possibles.
            outputs.add(g > 0 && random.nextInt(8) == 0
                    ? outputs.get(random.nextInt(g)) : c.addWire("w" + g));
        }
        wires.addAll(outputs);
        for (int g = 0; g < gateCount; g++) {
            GateType type = GateType.values()[random.nextInt(GateType.values().length)];
            List<Wire> inputs = new ArrayList<>();
            for (int i = 0; i < type.minInputs(); i++) {
                inputs.add(wires.get(random.nextInt(wires.size())));
            }
            GateSpecs specs = switch (type) {
                case D_LATCH, D_FLIP_FLOP ->
                        GateSpecs.clocked(1, 1 + random.nextInt(9), 1.0e-12, 1.0e-7, 50);
                default -> GateSpecs.combinational(1 + random.nextInt(9), 1.0e-12, 1.0e-7, 50);
            };
            c.addGate(new Gate("g" + g, type, specs, outputs.get(g), inputs));
        }
        return NetlistCompiler.compile(c);
    }

    private static List<Signal> signals(Netlist netlist, EventSimulator sim) {
        return netlist.wires().stream().map(sim::signal).toList();
    }

    /*
     * Deux simulations reçoivent les mêmes entrées. La seconde avance par petits budgets, et elle est
     * sauvegardée puis reprise à chaque arrêt, donc souvent au milieu d'une date.
     */
    @Test
    @DisplayName("2 000 circuits au hasard : reprise identique à la simulation jamais arrêtée")
    void restoredSimulationIsIdentical() {
        Random random = new Random(42);
        int interruptions = 0;
        for (int circuit = 0; circuit < 2_000; circuit++) {
            Netlist netlist = randomNetlist(random);
            EventSimulator reference = new EventSimulator(netlist);
            EventSimulator restored = new EventSimulator(netlist);
            for (int step = 0; step < 30; step++) {
                String port = "i" + random.nextInt(INPUTS);
                Signal value = Signal.values()[random.nextInt(Signal.values().length)];
                long delayPs = random.nextInt(12);
                reference.scheduleInput(port, value, reference.timePs() + delayPs);
                restored.scheduleInput(port, value, restored.timePs() + delayPs);

                long remainingPs = random.nextInt(20);
                reference.runUntil(reference.timePs() + remainingPs, LogicTestCircuits.LARGE_BUDGET);
                boolean late;
                do {
                    late = restored.runUntil(remainingPs, 1 + random.nextInt(3)).late();
                    remainingPs -= restored.timePs();
                    interruptions += late ? 1 : 0;
                    restored = new EventSimulator(netlist, restored.save());
                } while (late);

                assertEquals(0, remainingPs);
                assertEquals(signals(netlist, reference), signals(netlist, restored),
                        "circuit " + circuit + ", pas " + step);
            }
        }
        assertTrue(interruptions > 10_000, "le budget doit s'épuiser souvent : " + interruptions);
    }

    @Test
    @DisplayName("État abîmé ou d'un autre circuit : refusé")
    void inconsistentStateIsRejected() {
        LogicCircuit c = new LogicCircuit("inverter");
        Wire a = c.addInput("a");
        Wire y = c.addWire("y");
        c.addGate(new Gate("inv", GateType.NOT, LogicTestCircuits.combinational(10), y, a));
        Netlist netlist = NetlistCompiler.compile(c);
        EventSimulator sim = new EventSimulator(netlist);
        sim.setInput("a", Signal.LOW);
        sim.runUntil(5, 100); // la sortie doit passer à 1 dans 5 ps
        SimulatorState good = sim.save();
        assertEquals(List.of(new SimulatorState.Change(5, 0, Signal.HIGH)), good.changes());

        List<SimulatorState> broken = List.of(
                new SimulatorState(List.of(Signal.X), good.targets(), good.previousClocks(), good.changes()),
                new SimulatorState(good.sources(), good.targets(), good.previousClocks(), List.of()),
                withChange(good, new SimulatorState.Change(-1, 0, Signal.HIGH)),
                withChange(good, new SimulatorState.Change(5, 2, Signal.HIGH)),
                withChange(good, new SimulatorState.Change(5, 0, Signal.LOW)),
                new SimulatorState(good.sources(), good.targets(), good.previousClocks(),
                        List.of(good.changes().getFirst(), good.changes().getFirst())));
        for (SimulatorState state : broken) {
            assertThrows(IllegalArgumentException.class, () -> new EventSimulator(netlist, state),
                    state::toString);
        }
    }

    private static SimulatorState withChange(SimulatorState state, SimulatorState.Change change) {
        return new SimulatorState(state.sources(), state.targets(), state.previousClocks(),
                List.of(change));
    }
}
