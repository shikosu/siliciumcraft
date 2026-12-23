package eu.teovidal.siliciumcraft.sim.board;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.LogicCircuit;
import eu.teovidal.siliciumcraft.sim.logic.NetlistCompiler;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Wire;

/** La pire carte pour le budget : chaque front du quartz fait évaluer toutes ses bascules. */
class HeavyBoardTest {

    /** Budget par défaut du serveur, pour tout un tick. */
    private static final int BUDGET = 20_000;

    @Test
    @DisplayName("32 768 bascules sous un quartz de 200 MHz : chaque tick respecte son budget")
    void staysWithinItsBudget() {
        LogicCircuit circuit = new LogicCircuit("lourd");
        Wire clock = circuit.addInput("#Y");
        Wire zero = circuit.addConstant("zero", Signal.LOW);
        GateSpecs specs = GateSpecs.clocked(100, 100, 1.0e-13, 1.0e-9, Integer.MAX_VALUE);
        for (int i = 0; i < CompiledLogicBoard.MAX_GATES; i++) {
            circuit.addGate(new Gate("ff" + i, GateType.D_FLIP_FLOP, specs, circuit.addWire("q" + i), zero, clock));
        }
        LogicBoard board = new LogicBoard(new CompiledLogicBoard(NetlistCompiler.compile(circuit), List.of(),
                List.of(new CompiledLogicBoard.Quartz("#Y", 2_500))), Pinout.EMPTY);
        board.setVcc(5.0);

        long simulatedPs = 0;
        int ticks = 200;
        long start = System.nanoTime();
        for (int tick = 0; tick < ticks; tick++) {
            BoardStep step = board.tick(BUDGET);
            assertTrue(step.spent() <= BUDGET, "dépensé : " + step.spent());
            assertTrue(step.late() && step.changed() && step.failure() == null);
            simulatedPs += step.simulatedPs();
        }
        double msPerTick = (System.nanoTime() - start) / 1e6 / ticks;
        System.out.printf("32 768 bascules : %.2f ms par tick (%.0f ns par unité), %d ps simulées%n",
                msPerTick, msPerTick * 1e6 / BUDGET, simulatedPs);
        assertTrue(simulatedPs > 0, "la carte doit avancer");
        // Très large : sans compter les évaluations, un tick prenait plusieurs secondes.
        assertTrue(msPerTick < 25, msPerTick + " ms par tick");
    }
}
